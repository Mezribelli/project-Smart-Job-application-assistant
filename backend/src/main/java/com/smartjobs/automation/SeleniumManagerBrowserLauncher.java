package com.smartjobs.automation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Starts Chrome, Edge or Firefox through Selenium Manager, which finds the installed browser and
 * the matching driver itself (downloading the driver on first use), so no paths are hard-coded.
 */
@Component
public class SeleniumManagerBrowserLauncher implements BrowserLauncher {

    private final String browser;
    private final boolean headless;

    public SeleniumManagerBrowserLauncher(
            @Value("${smartjobs.selenium.browser:auto}") String browser,
            @Value("${smartjobs.selenium.headless:true}") boolean headless) {
        this.browser = browser.trim().toLowerCase(Locale.ROOT);
        this.headless = headless;
    }

    @Override
    public WebDriver launch() {
        List<String> candidates = browser.equals("auto") ? List.of("chrome", "edge", "firefox") : List.of(browser);
        List<String> reasons = new ArrayList<>();
        for (String candidate : candidates) {
            try {
                return start(candidate);
            } catch (RuntimeException e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse("");
                reasons.add(candidate + ": " + message);
            }
        }
        throw new BrowserUnavailableException("No browser could be started (" + String.join("; ", reasons) + ")");
    }

    private WebDriver start(String name) {
        return switch (name) {
            case "chrome" -> {
                ChromeOptions options = new ChromeOptions();
                if (headless) options.addArguments("--headless=new");
                options.addArguments("--disable-gpu", "--no-sandbox", "--disable-dev-shm-usage");
                yield new ChromeDriver(options);
            }
            case "edge" -> {
                EdgeOptions options = new EdgeOptions();
                if (headless) options.addArguments("--headless=new");
                options.addArguments("--disable-gpu", "--no-sandbox", "--disable-dev-shm-usage");
                yield new EdgeDriver(options);
            }
            case "firefox" -> {
                FirefoxOptions options = new FirefoxOptions();
                if (headless) options.addArguments("-headless");
                yield new FirefoxDriver(options);
            }
            default -> throw new IllegalArgumentException("unsupported browser '" + name + "' (use chrome, edge, firefox or auto)");
        };
    }
}
