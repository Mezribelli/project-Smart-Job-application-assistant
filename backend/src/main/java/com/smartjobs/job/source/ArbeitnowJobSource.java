package com.smartjobs.job.source;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Jobs from Arbeitnow's public job-board API (no key). The API has no search parameter, so the
 * latest page is fetched and filtered locally to postings that mention the role or a profile skill.
 */
@Component
@ConditionalOnProperty(name = "smartjobs.sources.arbeitnow.enabled", havingValue = "true", matchIfMissing = true)
public class ArbeitnowJobSource implements JobSource {

    private final RestClient client;

    public ArbeitnowJobSource(
            @Value("${smartjobs.sources.arbeitnow.base-url:https://www.arbeitnow.com}") String baseUrl,
            @Value("${smartjobs.sources.timeout:10s}") Duration timeout) {
        this.client = JobSourceSupport.restClient(baseUrl, timeout);
    }

    @Override
    public String name() {
        return "Arbeitnow";
    }

    @Override
    public List<CollectedJob> search(JobQuery query) {
        JsonNode body = client.get()
                .uri("/api/job-board-api")
                .retrieve()
                .body(JsonNode.class);
        if (body == null || !body.has("data") || !body.get("data").isArray()) {
            throw new IllegalStateException("unexpected response format");
        }

        List<String> terms = query.relevanceTerms();
        List<CollectedJob> jobs = new ArrayList<>();
        for (JsonNode node : body.get("data")) {
            String url = JobSourceSupport.text(node, "url");
            String title = JobSourceSupport.text(node, "title");
            String company = JobSourceSupport.text(node, "company_name");
            if (url == null || title == null || company == null) {
                continue;
            }
            List<String> tags = new ArrayList<>();
            node.path("tags").forEach(tag -> tags.add(tag.asText()));
            String description = JobSourceSupport.htmlToText(JobSourceSupport.text(node, "description"));

            String haystack = (title + " " + String.join(" ", tags) + " " + description).toLowerCase(Locale.ROOT);
            if (terms.stream().noneMatch(haystack::contains)) {
                continue;
            }

            String employmentType = null;
            for (JsonNode type : node.path("job_types")) {
                employmentType = JobSourceSupport.employmentType(type.asText());
                if (employmentType != null) {
                    break;
                }
            }
            String location = JobSourceSupport.text(node, "location");
            boolean remote = node.path("remote").asBoolean(false);
            if (remote) {
                location = location == null || location.isBlank() ? "Remote" : location.trim() + " (remote)";
            }

            jobs.add(new CollectedJob(name(), title.trim(), company.trim(), location, employmentType, url, description, tags));
        }
        return jobs;
    }
}
