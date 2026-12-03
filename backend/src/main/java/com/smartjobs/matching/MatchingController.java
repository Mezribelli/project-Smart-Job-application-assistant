package com.smartjobs.matching;

import com.smartjobs.job.JobNotFoundException;
import com.smartjobs.job.JobOffer;
import com.smartjobs.job.JobOfferRepository;
import com.smartjobs.profile.Profile;
import com.smartjobs.profile.ProfileNotFoundException;
import com.smartjobs.profile.ProfileRepository;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matching")
@CrossOrigin(origins = "http://localhost:5173")
public class MatchingController {

    private final ProfileRepository profiles;
    private final JobOfferRepository jobs;
    private final MatchingService matching;

    public MatchingController(ProfileRepository profiles, JobOfferRepository jobs, MatchingService matching) {
        this.profiles = profiles;
        this.jobs = jobs;
        this.matching = matching;
    }

    @GetMapping("/profiles/{profileId}/jobs/{jobId}")
    public MatchResponse match(@PathVariable Long profileId, @PathVariable Long jobId) {
        Profile profile = profiles.findById(profileId).orElseThrow(() -> new ProfileNotFoundException(profileId));
        JobOffer job = jobs.findById(jobId).orElseThrow(() -> new JobNotFoundException(jobId));
        return matching.match(profile, job);
    }
}
