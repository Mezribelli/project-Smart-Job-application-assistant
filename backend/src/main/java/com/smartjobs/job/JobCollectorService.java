package com.smartjobs.job;

import com.smartjobs.job.source.CollectedJob;
import com.smartjobs.job.source.JobQuery;
import com.smartjobs.job.source.JobSource;
import com.smartjobs.matching.MatchingService;
import com.smartjobs.matching.SkillNormalizer;
import com.smartjobs.profile.Profile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Collects real postings from the enabled job sources and stores the new ones. */
@Service
public class JobCollectorService {

    private static final Logger log = LoggerFactory.getLogger(JobCollectorService.class);
    private static final int MAX_SKILLS_PER_JOB = 15;

    private final JobOfferRepository jobRepository;
    private final List<JobSource> sources;
    private final MatchingService matching;
    private final int minMatchScore;

    public JobCollectorService(JobOfferRepository jobRepository, List<JobSource> sources, MatchingService matching,
                               @Value("${smartjobs.collection.min-match-score:40}") int minMatchScore) {
        this.jobRepository = jobRepository;
        this.sources = List.copyOf(sources);
        this.matching = matching;
        this.minMatchScore = minMatchScore;
    }

    /**
     * @param totalFound     distinct postings returned by the sources that answered
     * @param newlyAdded     postings stored by this run
     * @param alreadyStored  postings skipped because their URL is already stored
     * @param belowThreshold postings skipped because they fit the profile below the minimum match score
     * @param failedSources  sources that could not be searched, with the reason
     */
    public record JobCollectionResult(
            int totalFound,
            int newlyAdded,
            int alreadyStored,
            int belowThreshold,
            List<String> failedSources,
            List<JobOffer> jobs
    ) {}

    @Transactional
    public JobCollectionResult collectMatchingJobsForProfile(Profile profile) {
        return collect(JobQuery.fromProfile(profile), profile);
    }

    @Transactional
    public JobCollectionResult collectJobs(String query, String location) {
        return collect(new JobQuery(query, List.of(), location, null), null);
    }

    /** @param profile when given, only postings scoring at least the minimum match score are kept */
    private JobCollectionResult collect(JobQuery query, Profile profile) {
        if (sources.isEmpty()) {
            throw new JobCollectionException("No job sources are enabled.");
        }

        List<CollectedJob> found = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (JobSource source : sources) {
            try {
                found.addAll(source.search(query));
            } catch (RuntimeException e) {
                log.warn("Job source {} failed: {}", source.name(), e.getMessage());
                failed.add(source.name() + ": " + describe(e));
            }
        }
        if (failed.size() == sources.size()) {
            throw new JobCollectionException("Couldn't search any job source. " + String.join("; ", failed));
        }

        Map<String, CollectedJob> unique = new LinkedHashMap<>();
        for (CollectedJob job : found) {
            if (job.url() != null && !job.url().isBlank()) {
                unique.putIfAbsent(job.url(), job);
            }
        }
        Set<String> existing = unique.isEmpty() ? Set.of() : jobRepository.findExistingUrls(unique.keySet());

        List<JobOffer> toSave = new ArrayList<>();
        int belowThreshold = 0;
        for (CollectedJob job : unique.values()) {
            if (existing.contains(job.url())) {
                continue;
            }
            JobOffer offer = toOffer(job, query);
            if (profile != null && matching.match(profile, offer).score() < minMatchScore) {
                belowThreshold++;
                continue;
            }
            toSave.add(offer);
        }
        List<JobOffer> saved = jobRepository.saveAll(toSave);
        return new JobCollectionResult(unique.size(), saved.size(), existing.size(), belowThreshold, failed, saved);
    }

    private JobOffer toOffer(CollectedJob job, JobQuery query) {
        String text = job.title() + "\n" + String.join(", ", job.tags()) + "\n" + job.description();
        List<String> skills = SkillNormalizer.detect(text, query.skills());
        JobOffer offer = new JobOffer(
                job.title(),
                job.company(),
                job.location(),
                job.employmentType(),
                job.url(),
                job.description(),
                null,
                skills.size() > MAX_SKILLS_PER_JOB ? skills.subList(0, MAX_SKILLS_PER_JOB) : skills);
        offer.markDiscovered(job.source());
        return offer;
    }

    private static String describe(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }
}
