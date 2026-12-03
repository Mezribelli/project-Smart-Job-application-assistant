package com.smartjobs.automation;

import com.smartjobs.application.ApplicationRepository;
import com.smartjobs.application.JobApplication;
import com.smartjobs.automation.BrowserLauncher.BrowserUnavailableException;
import com.smartjobs.document.ApplicationDocument;
import com.smartjobs.document.DocumentRepository;
import com.smartjobs.document.DocumentStatus;
import com.smartjobs.document.DocumentType;
import com.smartjobs.profile.Profile;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.openqa.selenium.By;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens an application form in a real browser, fills it from the profile and the job's approved
 * documents, and submits it only when asked. It reports exactly what happened: nothing is ever
 * marked as submitted unless the browser submitted the form and the page moved on.
 */
@Service
public class SeleniumAutomationService {

    private static final Logger log = LoggerFactory.getLogger(SeleniumAutomationService.class);

    public static final String BROWSER_UNAVAILABLE = "BROWSER_UNAVAILABLE";
    public static final String PREVIEW_FILLED = "PREVIEW_FILLED";
    public static final String SUBMIT_NOT_FOUND = "SUBMIT_NOT_FOUND";
    public static final String SUBMIT_UNCONFIRMED = "SUBMIT_UNCONFIRMED";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String FAILED = "FAILED";

    /**
     * @param status        one of the constants above
     * @param submitted     true only when the form was submitted and the page moved on
     * @param documentsSent ids of the approved documents that went into the form
     */
    public record AutomationExecutionResult(
            String url,
            String status,
            List<String> fieldsFilled,
            List<String> executionLogs,
            boolean submitted,
            Long applicationId,
            List<Long> documentsSent
    ) {}

    private final BrowserLauncher launcher;
    private final DocumentRepository documents;
    private final ApplicationRepository applications;
    private final Duration pageTimeout;

    public SeleniumAutomationService(BrowserLauncher launcher, DocumentRepository documents, ApplicationRepository applications,
                                     @Value("${smartjobs.selenium.page-timeout:15s}") Duration pageTimeout) {
        this.launcher = launcher;
        this.documents = documents;
        this.applications = applications;
        this.pageTimeout = pageTimeout;
    }

    @Transactional
    public AutomationExecutionResult fillAndSubmit(String targetUrl, JobApplication application, boolean submit) {
        requireWebUrl(targetUrl);
        Profile profile = application.getProfile();
        Optional<ApplicationDocument> coverLetter = approved(application, DocumentType.COVER_LETTER);
        Optional<ApplicationDocument> cv = approved(application, DocumentType.CV);
        if (submit && coverLetter.isEmpty() && cv.isEmpty()) {
            throw new IllegalStateException(
                    "Approve a CV or cover letter for " + application.getJob().getTitle() + " before submitting.");
        }

        List<String> filled = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        List<ApplicationDocument> used = new ArrayList<>();

        WebDriver driver;
        try {
            driver = launcher.launch();
        } catch (BrowserUnavailableException e) {
            logs.add(e.getMessage());
            logs.add("Nothing was filled or submitted.");
            return result(targetUrl, BROWSER_UNAVAILABLE, filled, logs, false, application, used);
        }

        Path uploadDir = null;
        try {
            driver.manage().timeouts().pageLoadTimeout(pageTimeout);
            logs.add("Opened " + targetUrl);
            driver.get(targetUrl);

            fill(driver, "full_name", profile.getFullName(), filled, logs, "full_name", "fullname", "candidate_name", "your_name", "name");
            fill(driver, "email", profile.getEmail(), filled, logs, "email", "e-mail");
            fill(driver, "phone", profile.getPhone(), filled, logs, "phone", "tel", "mobile");

            if (coverLetter.isPresent()) {
                if (fill(driver, "cover_letter", coverLetter.get().getContent(), filled, logs, "cover", "letter", "motivation", "message")) {
                    used.add(coverLetter.get());
                }
            } else {
                logs.add("No approved cover letter for this job, so the cover letter field was left empty.");
            }

            if (cv.isPresent()) {
                Optional<WebElement> upload = driver.findElements(By.cssSelector("input[type='file']")).stream()
                        .filter(WebElement::isEnabled).findFirst();
                if (upload.isPresent()) {
                    uploadDir = Files.createTempDirectory("smartjobs-cv-");
                    Path file = uploadDir.resolve("CV - " + safeFileName(profile.getFullName()) + ".txt");
                    Files.writeString(file, cv.get().getContent(), StandardCharsets.UTF_8);
                    upload.get().sendKeys(file.toAbsolutePath().toString());
                    filled.add("cv_upload");
                    logs.add("Attached the approved CV.");
                    used.add(cv.get());
                } else {
                    logs.add("The form has no file upload, so the CV wasn't attached.");
                }
            } else {
                logs.add("No approved CV for this job, so no CV was attached.");
            }

            if (!submit) {
                logs.add("Filled in without submitting.");
                return result(targetUrl, PREVIEW_FILLED, filled, logs, false, application, used);
            }

            Optional<WebElement> trigger = submitTrigger(driver);
            if (trigger.isEmpty()) {
                logs.add("Couldn't find a submit button or form. Nothing was submitted.");
                return result(targetUrl, SUBMIT_NOT_FOUND, filled, logs, false, application, used);
            }
            WebElement element = trigger.get();
            if ("form".equalsIgnoreCase(element.getTagName())) {
                element.submit();
            } else {
                element.click();
            }
            logs.add("Submitted the form.");

            if (!pageMovedOn(driver, element)) {
                logs.add("The page didn't change after submitting. Check the site to see whether the application went through.");
                return result(targetUrl, SUBMIT_UNCONFIRMED, filled, logs, false, application, used);
            }

            application.markApplied(used);
            applications.save(application);
            logs.add("The site accepted the form. Application marked as applied.");
            return result(targetUrl, SUBMITTED, filled, logs, true, application, used);
        } catch (WebDriverException | IOException e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse("");
            log.warn("Form automation failed for {}: {}", targetUrl, reason);
            logs.add("The browser stopped: " + reason);
            logs.add("Nothing was submitted.");
            return result(targetUrl, FAILED, filled, logs, false, application, List.of());
        } finally {
            try {
                driver.quit();
            } catch (RuntimeException ignored) {
                // the browser may already be gone
            }
            deleteQuietly(uploadDir);
        }
    }

    private Optional<ApplicationDocument> approved(JobApplication application, DocumentType type) {
        return documents.findFirstByProfileIdAndJobIdAndTypeAndStatusOrderByCreatedAtDesc(
                application.getProfile().getId(), application.getJob().getId(), type, DocumentStatus.APPROVED);
    }

    /** Fills the first visible, enabled field whose name, id, placeholder or label hint matches a keyword. */
    private boolean fill(WebDriver driver, String field, String value, List<String> filled, List<String> logs, String... keywords) {
        if (value == null || value.isBlank()) {
            return false;
        }
        for (String keyword : keywords) {
            String match = "contains(translate(@%1$s,'ABCDEFGHIJKLMNOPQRSTUVWXYZ','abcdefghijklmnopqrstuvwxyz'),'" + keyword + "')";
            String attributes = String.join(" or ", List.of("name", "id", "placeholder", "aria-label").stream()
                    .map(match::formatted).toList());
            String xpath = "//textarea[" + attributes + "] | //input[(not(@type) or @type='text' or @type='email' or @type='tel') and ("
                    + attributes + ")]";
            for (WebElement element : driver.findElements(By.xpath(xpath))) {
                if (element.isDisplayed() && element.isEnabled()) {
                    element.clear();
                    element.sendKeys(value);
                    filled.add(field);
                    logs.add("Filled " + field.replace('_', ' ') + ".");
                    return true;
                }
            }
        }
        logs.add("No " + field.replace('_', ' ') + " field found.");
        return false;
    }

    private Optional<WebElement> submitTrigger(WebDriver driver) {
        for (WebElement button : driver.findElements(By.cssSelector("button[type='submit'], input[type='submit'], form button:not([type])"))) {
            if (button.isDisplayed() && button.isEnabled()) {
                return Optional.of(button);
            }
        }
        return driver.findElements(By.tagName("form")).stream().findFirst();
    }

    /** True when the submitted element is gone, i.e. the browser navigated to the response page. */
    private boolean pageMovedOn(WebDriver driver, WebElement submitted) {
        try {
            new WebDriverWait(driver, pageTimeout).until(ExpectedConditions.stalenessOf(submitted));
            return true;
        } catch (TimeoutException e) {
            return false;
        }
    }

    private static AutomationExecutionResult result(String url, String status, List<String> filled, List<String> logs,
                                                    boolean submitted, JobApplication application, List<ApplicationDocument> used) {
        return new AutomationExecutionResult(url, status, List.copyOf(filled), List.copyOf(logs), submitted,
                application.getId(), used.stream().map(ApplicationDocument::getId).toList());
    }

    private static void requireWebUrl(String url) {
        try {
            String scheme = URI.create(url.trim()).getScheme();
            if (scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // falls through to the error below
        }
        throw new IllegalArgumentException("The form address must start with http:// or https://");
    }

    private static String safeFileName(String name) {
        String cleaned = name == null ? "" : name.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        return cleaned.isEmpty() ? "candidate" : cleaned;
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (var files = Files.list(dir)) {
            for (Path file : files.toList()) {
                Files.deleteIfExists(file);
            }
            Files.deleteIfExists(dir);
        } catch (IOException e) {
            log.debug("Couldn't delete {}: {}", dir, e.getMessage());
        }
    }
}
