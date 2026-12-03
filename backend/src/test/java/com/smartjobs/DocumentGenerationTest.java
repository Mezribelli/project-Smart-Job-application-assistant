package com.smartjobs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartjobs.document.DocumentDraftClient.DraftResult;
import com.smartjobs.document.DocumentType;
import com.smartjobs.job.JobOfferRequest;
import com.smartjobs.profile.ProfileRequest;
import com.smartjobs.support.FakeDraftClient;
import com.smartjobs.support.TestDoubles;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestDoubles.class)
class DocumentGenerationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private FakeDraftClient aiService;

    private long profileId;
    private long jobId;

    @BeforeEach
    void setUp() throws Exception {
        aiService.reset();
        ProfileRequest profile = new ProfileRequest("Sami Haddad", "sami@example.test", "+216 20 000 000",
                "Backend engineer", "Software engineering degree", "Tunis", "FULL_TIME", 3,
                List.of("Java", "postgres", "Docker"));
        profileId = idOf(post("/api/profiles"), profile);
        JobOfferRequest job = new JobOfferRequest("Payments engineer", "Ledgerline", "Remote", "Full-time", null,
                "Java services that move money.", 2, List.of("Java", "PostgreSQL", "Kafka"));
        jobId = idOf(post("/api/jobs"), job);
    }

    @AfterEach
    void resetFake() {
        aiService.reset();
    }

    private long idOf(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, Object body) throws Exception {
        String response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    @Test
    void storesTheAiDraftAndWhoWroteItAsADraft() throws Exception {
        aiService.willReply(new DraftResult("Dear Ledgerline hiring team, ...\n", "bedrock", "claude-test", false, List.of()));

        mockMvc.perform(post("/api/documents/generate")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("type", "COVER_LETTER"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("DRAFT")))
                .andExpect(jsonPath("$.content", is("Dear Ledgerline hiring team, ...\n")))
                .andExpect(jsonPath("$.generatedBy", is("bedrock (claude-test)")));

        assertThat(aiService.requests()).singleElement().satisfies(request -> {
            assertThat(request.type()).isEqualTo(DocumentType.COVER_LETTER);
            assertThat(request.profile().fullName()).isEqualTo("Sami Haddad");
            assertThat(request.job().description()).isEqualTo("Java services that move money.");
            assertThat(request.matchingSkills()).containsExactly("Java", "PostgreSQL");
            assertThat(request.missingSkills()).containsExactly("Kafka");
        });
    }

    @Test
    void usesTheLocalTemplateWhenTheAiServiceIsUnreachable() throws Exception {
        mockMvc.perform(post("/api/documents/generate")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("type", "CV"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("DRAFT")))
                .andExpect(jsonPath("$.generatedBy", is("backend-template")))
                .andExpect(jsonPath("$.content", startsWith("Sami Haddad\nBackend engineer\n")))
                .andExpect(jsonPath("$.content", containsString("Key skills for this role\nJava, PostgreSQL")))
                .andExpect(jsonPath("$.content", containsString("Other skills\nDocker")))
                .andExpect(jsonPath("$.content", not(containsString("Kafka"))));

        mockMvc.perform(post("/api/documents/generate")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("type", "COVER_LETTER"))
                .andExpect(jsonPath("$.content", startsWith("Dear Ledgerline hiring team,")))
                .andExpect(jsonPath("$.content", containsString("Java and PostgreSQL, which I use in my work")))
                .andExpect(jsonPath("$.content", not(containsString("Kafka"))));
    }
}
