package com.smartjobs.matching;

import com.smartjobs.job.JobOffer;
import com.smartjobs.matching.MatchResponse.MatchFactor;
import com.smartjobs.profile.Profile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Scores how well a job fits a profile on skills, experience, location and employment type.
 * A factor is only counted when both the profile and the job give the information it needs.
 */
@Service
public class MatchingService {

    static final int SKILLS_WEIGHT = 60;
    static final int EXPERIENCE_WEIGHT = 15;
    static final int LOCATION_WEIGHT = 15;
    static final int EMPLOYMENT_WEIGHT = 10;

    private static final Set<String> REMOTE_WORDS = Set.of("remote", "anywhere", "worldwide", "work from home");

    public MatchResponse match(Profile profile, JobOffer job) {
        List<String> matching = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        MatchFactor skills = skills(profile, job, matching, missing);
        MatchFactor experience = experience(profile, job);
        MatchFactor location = location(profile, job);
        MatchFactor employment = employmentType(profile, job);
        List<MatchFactor> factors = List.of(skills, experience, location, employment);

        int weightSum = 0;
        double weighted = 0;
        for (MatchFactor factor : factors) {
            if (factor.score() != null) {
                weightSum += factor.weight();
                weighted += factor.weight() * factor.score();
            }
        }
        int score = weightSum == 0 ? 100 : (int) Math.round(weighted / weightSum);
        return new MatchResponse(score, matching, missing, recommendation(score, factors, missing), factors);
    }

    private MatchFactor skills(Profile profile, JobOffer job, List<String> matching, List<String> missing) {
        Set<String> have = profile.getSkills().stream()
                .map(SkillNormalizer::key)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
        Map<String, String> required = new LinkedHashMap<>();
        for (String skill : job.getSkills()) {
            String key = SkillNormalizer.key(skill);
            if (!key.isBlank()) {
                required.putIfAbsent(key, skill.trim());
            }
        }
        if (required.isEmpty()) {
            return new MatchFactor("skills", null, SKILLS_WEIGHT, "The job doesn't list required skills.");
        }
        required.forEach((key, display) -> (have.contains(key) ? matching : missing).add(display));
        int score = (int) Math.round(100.0 * matching.size() / required.size());
        return new MatchFactor("skills", score, SKILLS_WEIGHT,
                "You have " + matching.size() + " of the " + required.size() + " skills the job asks for.");
    }

    private MatchFactor experience(Profile profile, JobOffer job) {
        Integer years = profile.getYearsOfExperience();
        Integer required = job.getMinimumExperienceYears();
        if (years == null || required == null) {
            return new MatchFactor("experience", null, EXPERIENCE_WEIGHT,
                    required == null ? "The job doesn't state the experience it needs." : "Add your years of experience to your profile.");
        }
        if (years >= required) {
            return new MatchFactor("experience", 100, EXPERIENCE_WEIGHT,
                    "You have " + years + " years; the job asks for " + required + ".");
        }
        int gap = required - years;
        return new MatchFactor("experience", Math.max(0, 100 - gap * 25), EXPERIENCE_WEIGHT,
                "The job asks for " + required + " years; you have " + years + ".");
    }

    private MatchFactor location(Profile profile, JobOffer job) {
        String wanted = lower(profile.getPreferredLocation());
        String offered = lower(job.getLocation());
        if (wanted == null || offered == null) {
            return new MatchFactor("location", null, LOCATION_WEIGHT,
                    offered == null ? "The job doesn't give a location." : "Add a preferred location to your profile.");
        }
        if (isRemote(offered)) {
            return new MatchFactor("location", 100, LOCATION_WEIGHT, "The job is remote.");
        }
        boolean placeMatches = Arrays.stream(wanted.split("[,/;]|\\bor\\b"))
                .map(String::trim)
                .filter(place -> place.length() >= 2 && !isRemote(place))
                .anyMatch(offered::contains);
        if (placeMatches) {
            return new MatchFactor("location", 100, LOCATION_WEIGHT, "The job is in a place you prefer.");
        }
        return new MatchFactor("location", 0, LOCATION_WEIGHT,
                "The job is in " + job.getLocation().trim() + ", outside your preferred location.");
    }

    private MatchFactor employmentType(Profile profile, JobOffer job) {
        String wanted = employmentKind(profile.getDesiredEmploymentType());
        String offered = employmentKind(job.getEmploymentType());
        if (wanted == null || offered == null) {
            return new MatchFactor("employmentType", null, EMPLOYMENT_WEIGHT,
                    offered == null ? "The job doesn't state its employment type." : "Add the employment type you want to your profile.");
        }
        boolean same = wanted.equals(offered);
        return new MatchFactor("employmentType", same ? 100 : 0, EMPLOYMENT_WEIGHT,
                same ? "The employment type matches what you want."
                        : "The job is " + job.getEmploymentType().trim().toLowerCase(Locale.ROOT) + ", not what you're looking for.");
    }

    private String recommendation(int score, List<MatchFactor> factors, List<String> missing) {
        if (factors.stream().allMatch(f -> f.score() == null)) {
            return "There isn't enough information to compare this job with your profile.";
        }
        List<String> gaps = new ArrayList<>();
        if (!missing.isEmpty()) {
            gaps.add("missing " + String.join(", ", missing.subList(0, Math.min(3, missing.size())))
                    + (missing.size() > 3 ? " and " + (missing.size() - 3) + " more" : ""));
        }
        for (MatchFactor factor : factors) {
            if (factor.score() != null && factor.score() < 100 && !factor.name().equals("skills")) {
                gaps.add(switch (factor.name()) {
                    case "experience" -> "less experience than asked";
                    case "location" -> "location outside your preference";
                    default -> "a different employment type";
                });
            }
        }
        String label = score >= 70 ? "Strong match" : score >= 40 ? "Partial match" : "Weak match";
        if (gaps.isEmpty()) {
            return score >= 70 ? "Strong match. Worth applying." : label + ".";
        }
        return label + (score >= 70 ? ", though: " : ": ") + String.join("; ", gaps) + ".";
    }

    private static boolean isRemote(String value) {
        return REMOTE_WORDS.stream().anyMatch(value::contains);
    }

    private static String employmentKind(String raw) {
        String value = lower(raw);
        if (value == null) return null;
        value = value.replace('_', ' ').replace('-', ' ');
        if (value.contains("full")) return "full";
        if (value.contains("part")) return "part";
        if (value.contains("intern")) return "internship";
        if (value.contains("contract") || value.contains("freelance")) return "contract";
        return null;
    }

    private static String lower(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }
}
