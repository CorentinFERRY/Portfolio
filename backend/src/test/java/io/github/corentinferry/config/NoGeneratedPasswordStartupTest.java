package io.github.corentinferry.config;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boot creates an in-memory "user" with a generated password, printed at
 * startup, unless a JwtDecoder bean (among others) exists. That default user
 * would be a second, unintended account; this test proves a real startup
 * neither creates it nor prints its password.
 */
@ExtendWith(OutputCaptureExtension.class)
class NoGeneratedPasswordStartupTest {

	@Test
	void startupCreatesNoDefaultUserAndPrintsNoGeneratedPassword(CapturedOutput output) {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:no-generated-password",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};

		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			assertNull(context.getBeanProvider(UserDetailsService.class).getIfAvailable(),
					"Boot's default in-memory user must not exist");
		}

		// Proves the startup log was captured, so the absence below means something.
		// Not "Started PortfolioBackendApplication": under surefire Boot deduces
		// the main class from the stack and logs "Started ForkedBooter".
		assertTrue(output.getAll().contains("Tomcat started on port"), "startup log not captured");
		assertFalse(output.getAll().toLowerCase().contains("generated security password"),
				"Boot printed a generated password");
	}
}
