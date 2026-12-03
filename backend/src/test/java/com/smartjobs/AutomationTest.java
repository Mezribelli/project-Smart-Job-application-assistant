package com.smartjobs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartjobs.automation.BrowserLauncher.BrowserUnavailableException;
import com.smartjobs.job.JobOfferRequest;
import com.smartjobs.profile.ProfileRequest;
import com.smartjobs.support.FakeBrowserLauncher;
import com.smartjobs.support.FakeDraftClient;
import com.smartjobs.support.TestDoubles;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.WebDriver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(TestDoubles.class)
class AutomationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private FakeBrowserLauncher browser;
    @Autowired private FakeDraftClient aiService;

    private long profileId;
    private long jobId;

    @BeforeEach
    void setUp() throws Exception {
        browser.reset();
        aiService.reset();
        profileId = idOf(post("/api/profiles"), new ProfileRequest("Edward Lane", "edward@example.test", "+1 555 0199",
                "Backend engineer", "BSc Software Engineering", "Remote", "FULL_TIME", 3, List.of("Java", "Spring Boot")));
        jobId = idOf(post("/api/jobs"), new JobOfferRequest("Java developer", "Proxym", "Remote", "Full-time", null,
                "Spring Boot services.", 2, List.of("Java", "Spring Boot")));
    }

    @AfterEach
    void tearDown() {
        browser.reset();
    }

    @Test
    void noBrowserMeansNothingIsSubmitted() throws Exception {
        long applicationId = createApplication();
        approve(generate("COVER_LETTER"));

        mockMvc.perform(post("/api/automation/selenium-apply")
                        .param("applicationId", String.valueOf(applicationId))
                        .param("url", "http://localhost:1/apply")
                        .param("confirm", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("BROWSER_UNAVAILABLE")))
                .andExpect(jsonPath("$.submitted", is(false)))
                .andExpect(jsonPath("$.fieldsFilled", empty()))
                .andExpect(jsonPath("$.documentsSent", empty()))
                .andExpect(jsonPath("$.executionLogs[0]", containsString("browser disabled")));

        mockMvc.perform(get("/api/applications").param("profileId", String.valueOf(profileId)))
                .andExpect(jsonPath("$[?(@.id == " + applicationId + ")].status", contains("DRAFT")))
                .andExpect(jsonPath("$[?(@.id == " + applicationId + ")].appliedAt", contains(nullValue())));
        mockMvc.perform(get("/api/applications/" + applicationId + "/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void refusesToSubmitWithoutAnApprovedDocument() throws Exception {
        generate("CV"); // a draft that was never approved

        mockMvc.perform(post("/api/automation/selenium-apply")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("url", "http://localhost:1/apply")
                        .param("confirm", "true"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("Approve a CV or cover letter for Java developer before submitting.")));
    }

    @Test
    void rejectsMissingIdentifiersAndNonWebAddresses() throws Exception {
        mockMvc.perform(post("/api/automation/selenium-apply").param("url", "http://localhost:1/apply"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/automation/selenium-apply")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("url", "file:///C:/Windows/win.ini"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fillsAndSubmitsALocalFormInARealBrowser() throws Exception {
        browser.useRealBrowser();
        try {
            WebDriver probe = browser.launch();
            probe.quit();
        } catch (BrowserUnavailableException e) {
            Assumptions.assumeTrue(false, "No browser on this machine: " + e.getMessage());
        }

        AtomicReference<String> received = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/apply", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, "<html><body><h1>Thanks, we got your application.</h1></body></html>");
            } else {
                respond(exchange, """
                        <html><body>
                        <form method="post" action="/apply" enctype="multipart/form-data">
                          <input name="full_name" placeholder="Full name">
                          <input type="email" name="email">
                          <input type="tel" name="phone">
                          <textarea name="cover_letter"></textarea>
                          <input type="file" name="cv">
                          <button type="submit">Send application</button>
                        </form>
                        </body></html>""");
            }
        });
        server.start();
        try {
            long applicationId = createApplication();
            long coverLetterId = approve(generate("COVER_LETTER"));
            long cvId = approve(generate("CV"));
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/apply";

            mockMvc.perform(post("/api/automation/selenium-apply")
                            .param("applicationId", String.valueOf(applicationId))
                            .param("url", url)
                            .param("confirm", "true"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status", is("SUBMITTED")))
                    .andExpect(jsonPath("$.submitted", is(true)))
                    .andExpect(jsonPath("$.fieldsFilled", containsInAnyOrder("full_name", "email", "phone", "cover_letter", "cv_upload")));

            assertThat(received.get())
                    .contains("Edward Lane")
                    .contains("edward@example.test")
                    .contains("Dear Proxym hiring team,")
                    .contains("filename=\"CV - Edward Lane.txt\"");

            mockMvc.perform(get("/api/applications").param("profileId", String.valueOf(profileId)))
                    .andExpect(jsonPath("$[?(@.id == " + applicationId + ")].status", contains("APPLIED")))
                    .andExpect(jsonPath("$[?(@.id == " + applicationId + ")].appliedAt", contains(notNullValue())));
            mockMvc.perform(get("/api/applications/" + applicationId + "/documents"))
                    .andExpect(jsonPath("$[*].id", containsInAnyOrder((int) coverLetterId, (int) cvId)));
        } finally {
            server.stop(0);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String html) throws IOException {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private long createApplication() throws Exception {
        String response = mockMvc.perform(post("/api/applications")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    private long generate(String type) throws Exception {
        String response = mockMvc.perform(post("/api/documents/generate")
                        .param("profileId", String.valueOf(profileId))
                        .param("jobId", String.valueOf(jobId))
                        .param("type", type))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    private long approve(long documentId) throws Exception {
        mockMvc.perform(post("/api/documents/" + documentId + "/approve")).andExpect(status().isOk());
        return documentId;
    }

    private long idOf(MockHttpServletRequestBuilder request, Object body) throws Exception {
        String response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("id").asLong();
    }
}
