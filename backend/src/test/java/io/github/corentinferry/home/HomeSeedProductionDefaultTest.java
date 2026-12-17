package io.github.corentinferry.home;

import java.util.Base64;
import java.util.List;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R111: in production, a first startup saves the real initial content without
 * any setting added: application.yml enables it and names the file. No value
 * is checked nor shown.
 *
 * <p>The arguments only supply what application.yml takes from the
 * environment, and an in-memory database instead of the local file (model:
 * WebLoggingLevelGuardTest). ProductionContext is not used: it keeps the home
 * tables empty.
 */
class HomeSeedProductionDefaultTest {

	@Test
	void productionFillsAnEmptyDatabase() {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:home-seed-production-default",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};

		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			assertEquals(List.of(true, true, true, true), List.of(
					context.getBean(HomeProfileRepository.class).count() == 1,
					context.getBean(HomeBubbleRepository.class).count() > 0,
					context.getBean(HomeStepRepository.class).count() > 0,
					context.getBean(HomeHobbyRepository.class).count() > 0),
					"one profile, then bubbles, steps and main hobbies");
		}
	}

}
