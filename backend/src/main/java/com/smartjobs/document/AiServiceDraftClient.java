package com.smartjobs.document;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Calls POST /api/documents/draft on the AI service. */
@Component
public class AiServiceDraftClient implements DocumentDraftClient {

    private final RestClient client;

    public AiServiceDraftClient(
            @Value("${smartjobs.ai-service.url:${AI_SERVICE_URL:http://localhost:8000}}") String baseUrl,
            @Value("${smartjobs.ai-service.connect-timeout:2s}") Duration connectTimeout,
            @Value("${smartjobs.ai-service.read-timeout:60s}") Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) connectTimeout.toMillis());
        factory.setReadTimeout((int) readTimeout.toMillis());
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public DraftResult draft(DraftRequest request) {
        DraftResult result = client.post()
                .uri("/api/documents/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(DraftResult.class);
        if (result == null || result.content() == null || result.content().isBlank()) {
            throw new IllegalStateException("AI service returned an empty draft");
        }
        return result;
    }
}
