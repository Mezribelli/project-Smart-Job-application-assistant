package com.smartjobs.matching;

import java.util.List;

/**
 * @param score   overall fit, 0–100, weighted over the factors that could be assessed
 * @param factors each factor's own score; a factor with a null score was not assessed and
 *                didn't count towards the overall score
 */
public record MatchResponse(
        int score,
        List<String> matchingSkills,
        List<String> missingSkills,
        String recommendation,
        List<MatchFactor> factors
) {

    /**
     * @param name   skills, experience, location or employmentType
     * @param score  0–100, or null when the profile or the job doesn't say
     * @param weight relative weight in the overall score
     * @param detail one plain sentence explaining the score
     */
    public record MatchFactor(String name, Integer score, int weight, String detail) {
    }
}
