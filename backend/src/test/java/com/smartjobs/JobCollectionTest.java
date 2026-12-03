package com.smartjobs;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartjobs.job.JobOfferRepository;
import com.smartjobs.job.source.CollectedJob;
import com.smartjobs.profile.ProfileRequest;
import com.smartjobs.support.FakeJobSource;
import com.smartjobs.support.TestDoubles;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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
class JobCollectionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JobOfferRepository jobs;
    @Autowired @Qualifier("boardA") private FakeJobSource boardA;
    @Autowired @Qualifier("boardB") private FakeJobSource boardB;

    @BeforeEach
    void resetBoards() {
        boardA.reset();
        boardB.reset();
    }

    private long createProfile() throws Exception {
        ProfileRequest request = new ProfileRequest(
                "Edward", "edward@example.com", "+1-555-0199", "Backend Engineer",
                "BSc Software Engineering", "Remote", "FULL_TIME", 3, List.of("Java", "Spring Boot", "PostgreSQL"));
        String body = mockMvc.perform(post("/api/profiles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private static CollectedJob posting(String source, String title, String url, String description) {
        return new CollectedJob(source, title, "Acme", "Remote (Worldwide)", "Full-time", url, description, List.of("backend"));
    }

    @Test
    void storesRealPostingsAsDiscoveredWithSourceAndUrl() throws Exception {
        long profileId = createProfile();
        boardA.willReturn(posting("Board A", "Java Backend Engineer", "https://a.test/jobs/1",
                "We use Java, Spring Boot and Postgres on AWS."));
        boardB.willReturn(posting("Board B", "Platform Engineer", "https://b.test/jobs/9", "Kubernetes and Go."));

        // Board B's posting only asks for Kubernetes, which the profile lacks: it fits below 40 and is skipped.
        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalFound", is(2)))
                .andExpect(jsonPath("$.newlyAdded", is(1)))
                .andExpect(jsonPath("$.belowThreshold", is(1)))
                .andExpect(jsonPath("$.failedSources", empty()))
                .andExpect(jsonPath("$.jobs", hasSize(1)))
                .andExpect(jsonPath("$.jobs[0].status", is("DISCOVERED")))
                .andExpect(jsonPath("$.jobs[0].source", is("Board A")))
                .andExpect(jsonPath("$.jobs[0].url", is("https://a.test/jobs/1")))
                .andExpect(jsonPath("$.jobs[0].skills", hasItems("Java", "Spring Boot", "PostgreSQL", "AWS")));

        assertThat(boardA.queries()).singleElement().satisfies(query -> {
            assertThat(query.role()).isEqualTo("Backend Engineer");
            assertThat(query.skills()).containsExactly("Java", "Spring Boot", "PostgreSQL");
            assertThat(query.location()).isEqualTo("Remote");
            assertThat(query.employmentType()).isEqualTo("FULL_TIME");
        });
    }

    @Test
    void skipsPostingsWhoseUrlIsAlreadyStored() throws Exception {
        long profileId = createProfile();
        CollectedJob job = posting("Board A", "Java Engineer", "https://a.test/jobs/2", "Java and Spring Boot.");
        boardA.willReturn(job, job);

        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(jsonPath("$.totalFound", is(1)))
                .andExpect(jsonPath("$.newlyAdded", is(1)));
        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyAdded", is(0)))
                .andExpect(jsonPath("$.alreadyStored", is(1)));
    }

    @Test
    void reportsAFailingSourceAndKeepsResultsFromTheOthers() throws Exception {
        long profileId = createProfile();
        boardA.willFail("connect timed out");
        boardB.willReturn(posting("Board B", "Java Engineer", "https://b.test/jobs/3", "Java."));

        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyAdded", is(1)))
                .andExpect(jsonPath("$.failedSources", contains("Board A: connect timed out")));
    }

    @Test
    void neverInventsJobsWhenEverySourceFails() throws Exception {
        long profileId = createProfile();
        long before = jobs.count();
        boardA.willFail("connect timed out");
        boardB.willFail("HTTP 503");

        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error", containsString("Board A: connect timed out")))
                .andExpect(jsonPath("$.error", containsString("Board B: HTTP 503")));

        assertThat(jobs.count()).isEqualTo(before);
    }

    @Test
    void storesNothingWhenSourcesFindNothing() throws Exception {
        long profileId = createProfile();
        long before = jobs.count();

        mockMvc.perform(post("/api/jobs/collect-matching").param("profileId", String.valueOf(profileId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalFound", is(0)))
                .andExpect(jsonPath("$.newlyAdded", is(0)));

        assertThat(jobs.count()).isEqualTo(before);
    }
}
