package com.smartjobs.matching;

import com.smartjobs.job.JobOffer;
import com.smartjobs.matching.MatchResponse.MatchFactor;
import com.smartjobs.profile.Profile;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MatchingServiceTest {

    private final MatchingService service = new MatchingService();

    private static Profile profile(String location, String type, Integer years, String... skills) {
        return new Profile("Sami", "sami@example.com", null, "Engineer", null, location, type, years, List.of(skills));
    }

    private static JobOffer job(String location, String type, Integer years, String... skills) {
        return new JobOffer("Engineer", "Acme", location, type, null, null, years, List.of(skills));
    }

    private static MatchFactor factor(MatchResponse response, String name) {
        return response.factors().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void treatsSkillAliasesAsTheSameSkill() {
        MatchResponse result = service.match(
                profile(null, null, null, "postgres", "js", "Spring", "k8s"),
                job(null, null, null, "PostgreSQL", "JavaScript", "Spring Boot", "Kubernetes"));

        assertThat(result.score()).isEqualTo(100);
        assertThat(result.matchingSkills()).containsExactly("PostgreSQL", "JavaScript", "Spring Boot", "Kubernetes");
        assertThat(result.missingSkills()).isEmpty();
    }

    @Test
    void onlyCountsFactorsBothSidesDescribe() {
        MatchResponse result = service.match(profile(null, null, null, "Java"), job("Remote", "Full-time", 2, "Java", "AWS"));

        assertThat(result.score()).isEqualTo(50);
        assertThat(factor(result, "skills").score()).isEqualTo(50);
        assertThat(factor(result, "experience").score()).isNull();
        assertThat(factor(result, "location").score()).isNull();
        assertThat(factor(result, "employmentType").score()).isNull();
    }

    @Test
    void weighsExperienceLocationAndEmploymentType() {
        MatchResponse result = service.match(
                profile("Tunis", "FULL_TIME", 1, "Java"),
                job("Paris", "Part-time", 3, "Java"));

        assertThat(factor(result, "skills").score()).isEqualTo(100);
        assertThat(factor(result, "experience").score()).isEqualTo(50);
        assertThat(factor(result, "location").score()).isZero();
        assertThat(factor(result, "employmentType").score()).isZero();
        // (60*100 + 15*50 + 15*0 + 10*0) / 100
        assertThat(result.score()).isEqualTo(68);
        assertThat(result.recommendation())
                .contains("less experience than asked", "location outside your preference", "a different employment type");
    }

    @Test
    void remoteJobsFitAnyPreferredLocationAndListedCitiesMatch() {
        assertThat(factor(service.match(profile("Tunis", null, null), job("Remote (Worldwide)", null, null)), "location").score())
                .isEqualTo(100);
        assertThat(factor(service.match(profile("Tunis or remote", null, null), job("Tunis, Lac 2", null, null)), "location").score())
                .isEqualTo(100);
    }

    @Test
    void meetsExperienceWhenProfileHasEnoughYears() {
        MatchResponse result = service.match(profile(null, null, 5), job(null, null, 3));

        assertThat(factor(result, "experience").score()).isEqualTo(100);
        assertThat(result.score()).isEqualTo(100);
    }

    @Test
    void namesMissingSkillsInTheRecommendation() {
        MatchResponse result = service.match(profile(null, null, null, "Java"), job(null, null, null, "Java", "Kafka", "Go", "Rust"));

        assertThat(result.score()).isEqualTo(25);
        assertThat(result.recommendation()).isEqualTo("Weak match: missing Kafka, Go, Rust.");
    }

    @Test
    void detectsKnownSkillsInFreeText() {
        assertThat(SkillNormalizer.detect("We run Node.js and Postgres on k8s. C++ is a plus. Let's go!", List.of("Selenium")))
                .containsExactly("Node.js", "PostgreSQL", "Kubernetes", "C++");
    }
}
