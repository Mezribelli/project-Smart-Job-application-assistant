package com.smartjobs.application;

import com.smartjobs.document.ApplicationDocument;
import com.smartjobs.job.JobNotFoundException;
import com.smartjobs.job.JobOffer;
import com.smartjobs.job.JobOfferRepository;
import com.smartjobs.profile.Profile;
import com.smartjobs.profile.ProfileNotFoundException;
import com.smartjobs.profile.ProfileRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/applications")
@CrossOrigin(origins = "http://localhost:5173")
public class ApplicationController {
    private final ApplicationRepository applications;
    private final ProfileRepository profiles;
    private final JobOfferRepository jobs;

    public ApplicationController(ApplicationRepository applications, ProfileRepository profiles, JobOfferRepository jobs) {
        this.applications = applications; this.profiles = profiles; this.jobs = jobs;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobApplication create(@RequestParam Long profileId, @RequestParam Long jobId,
                                 @RequestParam(required = false, defaultValue = "") String notes) {
        Profile profile = profiles.findById(profileId).orElseThrow(() -> new ProfileNotFoundException(profileId));
        JobOffer job = jobs.findById(jobId).orElseThrow(() -> new JobNotFoundException(jobId));
        return applications.save(new JobApplication(profile, job, notes));
    }

    /** The documents that were sent with this application's submission. */
    @GetMapping("/{id}/documents")
    @Transactional(readOnly = true)
    public List<ApplicationDocument> sentDocuments(@PathVariable Long id) {
        return applications.findById(id).orElseThrow(() -> new ApplicationNotFoundException(id)).getSentDocuments();
    }

    @GetMapping
    public List<JobApplication> list(@RequestParam Long profileId) {
        return applications.findByProfileId(profileId);
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(@RequestParam Long profileId) {
        List<JobApplication> items = list(profileId);
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, items.stream().filter(item -> item.getStatus() == status).count());
        }
        return new DashboardResponse(items.size(), counts);
    }

    @PatchMapping("/{id}")
    public JobApplication update(@PathVariable Long id, @RequestBody ApplicationRequest request) {
        JobApplication application = applications.findById(id)
                .orElseThrow(() -> new ApplicationNotFoundException(id));
        application.update(request.status(), request.notes());
        return applications.save(application);
    }
}
