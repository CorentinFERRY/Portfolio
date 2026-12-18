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

	/** The fake admin name and JWT secret passed below, for a test that signs its own admin token. */
	public static final String ADMIN_USERNAME = "admin";
	public static final String JWT_SECRET = Base64.getEncoder().encodeToString(new byte[32]);

	private ProductionContext() {
	}

	/**
	 * The caller names its own database, so that no row is shared, and closes
	 * the context. The extra sources are added to the application, such as a
	 * probe controller of testsupport, which the component scan does not reach.
	 */
	public static ConfigurableApplicationContext start(String database, Class<?>... extraSources) {
		Class<?>[] sources = new Class<?>[extraSources.length + 1];
		sources[0] = PortfolioBackendApplication.class;
		System.arraycopy(extraSources, 0, sources, 1, extraSources.length);
		return new SpringApplicationBuilder(sources).run(
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:" + database,
				"--portfolio.home.seed.enabled=false",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=" + ADMIN_USERNAME,
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + JWT_SECRET);
	}

}
