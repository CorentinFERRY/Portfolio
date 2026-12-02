package io.github.corentinferry.auth;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.ZoneOffset;

/**
 * Freezes the clock that validates exp and nbf, so that the expiry tests do
 * not depend on when they run. Imported explicitly: a top-level test
 * configuration is not picked up by component scanning.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FixedClockConfig {

	@Bean
	@Primary
	Clock fixedClock() {
		return Clock.fixed(TestJwts.NOW, ZoneOffset.UTC);
	}
}
