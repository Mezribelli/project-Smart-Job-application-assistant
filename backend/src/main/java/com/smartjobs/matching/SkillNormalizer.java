package com.smartjobs.matching;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Canonical names for common technical skills, so "postgres" matches "PostgreSQL" and "k8s"
 * matches "Kubernetes". Also finds known skills mentioned in free text such as a job description.
 */
public final class SkillNormalizer {

    /** Display name, then aliases. Aliases marked with a leading '~' are too ambiguous to detect in prose. */
    private static final String[][] SKILLS = {
            {"Java", "java"},
            {"Spring Boot", "spring boot", "springboot", "spring-boot", "spring"},
            {"Hibernate", "hibernate", "jpa"},
            {"Python", "python", "~py"},
            {"JavaScript", "javascript", "~js", "ecmascript"},
            {"TypeScript", "typescript", "~ts"},
            {"React", "react", "reactjs", "react.js"},
            {"Angular", "angular", "angularjs"},
            {"Vue", "vue", "vuejs", "vue.js"},
            {"Node.js", "node.js", "nodejs", "~node"},
            {"HTML", "html", "html5"},
            {"CSS", "css", "css3"},
            {"PostgreSQL", "postgresql", "postgres", "psql"},
            {"MySQL", "mysql"},
            {"MongoDB", "mongodb", "~mongo"},
            {"Redis", "redis"},
            {"SQL", "sql"},
            {"Docker", "docker"},
            {"Kubernetes", "kubernetes", "k8s"},
            {"AWS", "aws", "amazon web services"},
            {"Azure", "azure"},
            {"GCP", "gcp", "google cloud"},
            {"Terraform", "terraform"},
            {"Linux", "linux"},
            {"Git", "git"},
            {"CI/CD", "ci/cd", "cicd", "ci cd"},
            {"Kafka", "kafka"},
            {"GraphQL", "graphql"},
            {"REST API", "rest api", "rest apis", "restful", "~rest"},
            {"Go", "golang", "~go"},
            {"C#", "c#", "csharp"},
            {".NET", ".net", "dotnet"},
            {"C++", "c++", "cpp"},
            {"PHP", "php"},
            {"Ruby", "ruby"},
            {"Ruby on Rails", "ruby on rails", "rails"},
            {"Django", "django"},
            {"Flask", "flask"},
            {"FastAPI", "fastapi"},
            {"Kotlin", "kotlin"},
            {"Swift", "swift"},
            {"Selenium", "selenium"},
            {"Spark", "apache spark", "spark", "pyspark"},
            {"Airflow", "airflow"},
            {"Machine Learning", "machine learning", "~ml"},
    };

    private static final Map<String, String> CANONICAL = new LinkedHashMap<>();
    private static final Map<String, List<Pattern>> DETECTORS = new LinkedHashMap<>();

    static {
        for (String[] entry : SKILLS) {
            String display = entry[0];
            String key = clean(display);
            CANONICAL.put(key, display);
            List<Pattern> patterns = new ArrayList<>();
            for (int i = 1; i < entry.length; i++) {
                boolean detectable = !entry[i].startsWith("~");
                String alias = detectable ? entry[i] : entry[i].substring(1);
                CANONICAL.put(clean(alias), display);
                if (detectable) {
                    patterns.add(wordPattern(alias));
                }
            }
            DETECTORS.put(display, patterns);
        }
    }

    private SkillNormalizer() {
    }

    /** Comparison key: the canonical skill if known, otherwise the cleaned input. */
    public static String key(String skill) {
        String cleaned = clean(skill);
        String display = CANONICAL.get(cleaned);
        return display == null ? cleaned : clean(display);
    }

    /** Known skills, plus any of the extra skills, mentioned in the text. Keeps first-mention order. */
    public static List<String> detect(String text, List<String> extraSkills) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String haystack = text.toLowerCase(Locale.ROOT);
        Set<String> keys = new LinkedHashSet<>();
        List<String> found = new ArrayList<>();
        for (Map.Entry<String, List<Pattern>> entry : DETECTORS.entrySet()) {
            if (entry.getValue().stream().anyMatch(p -> p.matcher(haystack).find()) && keys.add(key(entry.getKey()))) {
                found.add(entry.getKey());
            }
        }
        if (extraSkills != null) {
            for (String skill : extraSkills) {
                if (skill != null && !skill.isBlank() && !keys.contains(key(skill))
                        && wordPattern(skill.trim().toLowerCase(Locale.ROOT)).matcher(haystack).find()) {
                    keys.add(key(skill));
                    found.add(skill.trim());
                }
            }
        }
        return found;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static Pattern wordPattern(String phrase) {
        return Pattern.compile("(?<![a-z0-9+#])" + Pattern.quote(phrase) + "(?![a-z0-9+#])");
    }
}
