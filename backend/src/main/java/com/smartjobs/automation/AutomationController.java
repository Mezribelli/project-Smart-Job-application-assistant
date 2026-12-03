package com.smartjobs.automation;

import com.smartjobs.application.ApplicationNotFoundException;
import com.smartjobs.application.ApplicationRepository;
import com.smartjobs.application.JobApplication;
import com.smartjobs.job.JobNotFoundException;
import com.smartjobs.job.JobOffer;
import com.smartjobs.job.JobOfferRepository;
import com.smartjobs.profile.Profile;
import com.smartjobs.profile.ProfileNotFoundException;
import com.smartjobs.profile.ProfileRepository;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/automation")
@CrossOrigin(origins = "http://localhost:5173")
public class AutomationController {
    private final ProfileRepository profiles;
    private final JobOfferRepository jobs;
    private final ApplicationRepository applications;
    private final SeleniumAutomationService seleniumService;

    public AutomationController(ProfileRepository profiles, JobOfferRepository jobs, ApplicationRepository applications,
                                SeleniumAutomationService seleniumService) {
        this.profiles = profiles;
        this.jobs = jobs;
        this.applications = applications;
        this.seleniumService = seleniumService;
    }

    @PostMapping("/preview")
    public AutomationPreview preview(@RequestParam Long profileId, @RequestParam String url) {
        Profile profile = profiles.findById(profileId).orElseThrow(() -> new ProfileNotFoundException(profileId));
        boolean hasPhone = profile.getPhone() != null && !profile.getPhone().isBlank();
        return new AutomationPreview(url, List.of(
                new AutomationField("full_name", profile.getFullName(), true),
                new AutomationField("email", profile.getEmail(), true),
                new AutomationField("phone", profile.getPhone(), hasPhone),
                new AutomationField("resume_upload", "Profile document required", false)
        ), false);
    }

    @PostMapping("/submit")
    public AutomationPreview submit(@RequestBody AutomationPreview preview) {
        if (!preview.submissionConfirmed()) {
            throw new IllegalStateException("Submission requires explicit user confirmation");
        }
        return preview;
    }

    /**
     * Fills the form at {@code url} in a real browser for one application, and submits it when
     * {@code confirm} is true. Identify the application by {@code applicationId}, or by
     * {@code profileId} and {@code jobId} (a draft application is created if there is none yet).
     */
    @PostMapping("/selenium-apply")
    public SeleniumAutomationService.AutomationExecutionResult seleniumApply(
            @RequestParam String url,
            @RequestParam(required = false) Long applicationId,
            @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false, defaultValue = "false") boolean confirm
    ) {
        return seleniumService.fillAndSubmit(url, resolveApplication(applicationId, profileId, jobId), confirm);
    }

    private JobApplication resolveApplication(Long applicationId, Long profileId, Long jobId) {
        if (applicationId != null) {
            return applications.findById(applicationId).orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        }
        if (profileId == null || jobId == null) {
            throw new IllegalArgumentException("Give an applicationId, or both a profileId and a jobId.");
        }
        return applications.findFirstByProfileIdAndJobIdOrderByCreatedAtDesc(profileId, jobId).orElseGet(() -> {
            Profile profile = profiles.findById(profileId).orElseThrow(() -> new ProfileNotFoundException(profileId));
            JobOffer job = jobs.findById(jobId).orElseThrow(() -> new JobNotFoundException(jobId));
            return applications.save(new JobApplication(profile, job, ""));
        });
    }
}
