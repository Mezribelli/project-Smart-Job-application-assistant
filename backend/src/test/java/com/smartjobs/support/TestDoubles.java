package com.smartjobs.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces outside systems (job boards, AI service, browser) with controllable fakes. Import it in every Spring test. */
@TestConfiguration
public class TestDoubles {

    @Bean
    public FakeJobSource boardA() {
        return new FakeJobSource("Board A");
    }

    @Bean
    public FakeJobSource boardB() {
        return new FakeJobSource("Board B");
    }

    @Bean
    @Primary
    public FakeDraftClient fakeDraftClient() {
        return new FakeDraftClient();
    }

    @Bean
    @Primary
    public FakeBrowserLauncher fakeBrowserLauncher() {
        return new FakeBrowserLauncher();
    }
}
