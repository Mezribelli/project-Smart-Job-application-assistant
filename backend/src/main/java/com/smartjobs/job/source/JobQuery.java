package com.smartjobs.job.source;

import com.smartjobs.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What to look for, built from the candidate's profile and preferences. */
public record JobQuery(String role, List<String> skills, String location, String employmentType) {

    private static final Set<String> NOISE = Set.of(
            "senior", "junior", "lead", "principal", "staff", "the", "and", "for", "with", "mid", "level");

    public JobQuery {
        skills = skills == null ? List.of() : List.copyOf(skills);
    }

    public static JobQuery fromProfile(Profile profile) {
        return new JobQuery(
                blankToNull(profile.getProfessionalTitle()),
                profile.getSkills(),
                blankToNull(profile.getPreferredLocation()),
                blankToNull(profile.getDesiredEmploymentType()));
    }

    /** The single search phrase sent to boards that support full-text search. */
    public String searchTerm() {
        if (role != null) {
            return role;
        }
        return skills.isEmpty() ? "software engineer" : skills.get(0);
    }

    /** Lower-case words and skills used to decide whether a posting is relevant at all. */
    public List<String> relevanceTerms() {
        List<String> terms = new ArrayList<>();
        if (role != null) {
            for (String word : role.toLowerCase(Locale.ROOT).split("[^a-z0-9+#.-]+")) {
                if (word.length() >= 3 && !NOISE.contains(word)) {
                    terms.add(word);
                }
            }
        }
        skills.stream().map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isBlank()).forEach(terms::add);
        if (terms.isEmpty()) {
            terms.add("software");
        }
        return terms;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
