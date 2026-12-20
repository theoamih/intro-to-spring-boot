package com.selassies.table;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

// Used by every test, including the inherited ones, so the past-date rule gives the same
// result on any day: "now" is always 1 December 2026, 10:00 in Accra.
// It lives in the test sources, so the running application still uses the real clock.
@Configuration
public class TestClockConfig {

    @Bean
    @Primary
    public Clock testClock() {
        return Clock.fixed(
            Instant.parse("2026-12-01T10:00:00Z"),
            ZoneId.of("Africa/Accra")
        );
    }
}
