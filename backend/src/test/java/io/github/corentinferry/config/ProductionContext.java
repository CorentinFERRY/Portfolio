package io.github.corentinferry.config;

import java.util.Base64;

import io.github.corentinferry.PortfolioBackendApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The application started with its production configuration: application.yml
 * without the test profile and without any logging property. The arguments
 * only supply what application.yml takes from the environment, and an
 * in-memory database instead of the local file. Starting a context applies
 * its logging levels again, so the levels are those of application.yml even
 * when another test of the same JVM changed them.
 *
 * <p>The initial home content is not saved: the home tests insert their own
 * rows. HomeSeedProductionDefaultTest covers the startup that saves it.
 */
public final class ProductionContext {

	private ProductionContext() {
	}

	/** The caller names its own database, so that no row is shared, and closes the context. */
	public static ConfigurableApplicationContext start(String database) {
		return new SpringApplicationBuilder(PortfolioBackendApplication.class).run(
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:" + database,
				"--portfolio.home.seed.enabled=false",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32]));
	}

}
