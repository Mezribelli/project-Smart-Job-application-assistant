package com.smartjobs.job.source;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Remote jobs from Remotive's public API (no key). Their terms ask callers to link back to the
 * posting, credit Remotive and fetch at most a few times a day, so results are cached per search
 * term and every offer keeps the Remotive URL and source name.
 */
@Component
@ConditionalOnProperty(name = "smartjobs.sources.remotive.enabled", havingValue = "true", matchIfMissing = true)
public class RemotiveJobSource implements JobSource {

    private static final Duration CACHE_FOR = Duration.ofHours(6);

    private final RestClient client;
    private final Map<String, CachedResult> cache = new ConcurrentHashMap<>();

    public RemotiveJobSource(
            @Value("${smartjobs.sources.remotive.base-url:https://remotive.com}") String baseUrl,
            @Value("${smartjobs.sources.timeout:10s}") Duration timeout) {
        this.client = JobSourceSupport.restClient(baseUrl, timeout);
    }

    @Override
    public String name() {
        return "Remotive";
    }

    @Override
    public List<CollectedJob> search(JobQuery query) {
        String term = query.searchTerm();
        String key = term.toLowerCase(Locale.ROOT);
        CachedResult cached = cache.get(key);
        if (cached != null && cached.fetchedAt().plus(CACHE_FOR).isAfter(Instant.now())) {
            return cached.jobs();
        }

        JsonNode body = client.get()
                .uri(uri -> uri.path("/api/remote-jobs").queryParam("search", term).queryParam("limit", 50).build())
                .retrieve()
                .body(JsonNode.class);
        if (body == null || !body.has("jobs") || !body.get("jobs").isArray()) {
            throw new IllegalStateException("unexpected response format");
        }

        List<CollectedJob> jobs = new ArrayList<>();
        for (JsonNode node : body.get("jobs")) {
            String url = JobSourceSupport.text(node, "url");
            String title = JobSourceSupport.text(node, "title");
            String company = JobSourceSupport.text(node, "company_name");
            if (url == null || title == null || company == null) {
                continue;
            }
            List<String> tags = new ArrayList<>();
            node.path("tags").forEach(tag -> tags.add(tag.asText()));
            String region = JobSourceSupport.text(node, "candidate_required_location");
            jobs.add(new CollectedJob(
                    name(),
                    title.trim(),
                    company.trim(),
                    region == null || region.isBlank() ? "Remote" : "Remote (" + region.trim() + ")",
                    JobSourceSupport.employmentType(JobSourceSupport.text(node, "job_type")),
                    url,
                    JobSourceSupport.htmlToText(JobSourceSupport.text(node, "description")),
                    tags));
        }
        List<CollectedJob> result = List.copyOf(jobs);
        cache.put(key, new CachedResult(Instant.now(), result));
        return result;
    }

    private record CachedResult(Instant fetchedAt, List<CollectedJob> jobs) {
    }
}
