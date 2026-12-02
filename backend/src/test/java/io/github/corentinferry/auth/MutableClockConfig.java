package io.github.corentinferry.auth;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Replaces the application clock with a MutableClock starting at
 * TestJwts.NOW, so that issued tokens stay valid for the test JWTs while a
 * test moves time across a limiter window. Imported explicitly, like
 * FixedClockConfig; never together with it.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MutableClockConfig {

	@Bean
	@Primary
	MutableClock mutableClock() {
		return new MutableClock(TestJwts.NOW);
	}
}
