package com.smartjobs.job.source;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Parses sample responses served from a local HTTP server; never calls the real boards. */
class JobSourceParsingTest {

    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void serve(String path, int status, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private final JobQuery query = new JobQuery("Backend Engineer", List.of("Java"), "Remote", "FULL_TIME");

    @Test
    void parsesRemotivePostings() {
        serve("/api/remote-jobs", 200, """
                {"jobs":[{"url":"https://remotive.com/remote-jobs/1","title":"Java Developer","company_name":"Fluence",
                  "tags":["java","aws"],"job_type":"full_time","candidate_required_location":"Worldwide",
                  "description":"<p>Build APIs &amp; services.</p><ul><li>Java</li></ul>"}]}
                """);

        List<CollectedJob> jobs = new RemotiveJobSource(baseUrl, Duration.ofSeconds(5)).search(query);

        assertThat(jobs).singleElement().satisfies(job -> {
            assertThat(job.source()).isEqualTo("Remotive");
            assertThat(job.title()).isEqualTo("Java Developer");
            assertThat(job.company()).isEqualTo("Fluence");
            assertThat(job.location()).isEqualTo("Remote (Worldwide)");
            assertThat(job.employmentType()).isEqualTo("Full-time");
            assertThat(job.url()).isEqualTo("https://remotive.com/remote-jobs/1");
            assertThat(job.description()).isEqualTo("Build APIs & services.\n- Java");
            assertThat(job.tags()).containsExactly("java", "aws");
        });
    }

    @Test
    void keepsOnlyRelevantArbeitnowPostings() {
        serve("/api/job-board-api", 200, """
                {"data":[
                  {"url":"https://arbeitnow.com/jobs/1","title":"Backend Engineer (Java)","company_name":"Acme",
                   "tags":["Software"],"job_types":["full time"],"location":"Berlin","remote":true,"description":"<p>Java</p>"},
                  {"url":"https://arbeitnow.com/jobs/2","title":"Office Manager","company_name":"Beta",
                   "tags":["Admin"],"job_types":[],"location":"Hamburg","remote":false,"description":"<p>Organise the office.</p>"}
                ]}
                """);

        List<CollectedJob> jobs = new ArbeitnowJobSource(baseUrl, Duration.ofSeconds(5)).search(query);

        assertThat(jobs).singleElement().satisfies(job -> {
            assertThat(job.title()).isEqualTo("Backend Engineer (Java)");
            assertThat(job.location()).isEqualTo("Berlin (remote)");
            assertThat(job.employmentType()).isEqualTo("Full-time");
        });
    }

    @Test
    void failsLoudlyOnAnErrorResponse() {
        serve("/api/job-board-api", 503, "{}");

        assertThatThrownBy(() -> new ArbeitnowJobSource(baseUrl, Duration.ofSeconds(5)).search(query))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void failsLoudlyOnAnUnexpectedBody() {
        serve("/api/remote-jobs", 200, "{\"message\":\"blocked\"}");

        assertThatThrownBy(() -> new RemotiveJobSource(baseUrl, Duration.ofSeconds(5)).search(query))
                .hasMessageContaining("unexpected response format");
    }
}
