package io.github.corentinferry.auth;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * The admin password of the login tests, drawn at random for each run and
 * known only in memory: no password, real or fake, is ever committed. The
 * application receives its BCrypt hash only, as in production.
 *
 * <p>Cost 12, the lowest the application accepts, to keep the tests fast.
 */
public final class TestAdminPassword {

	/** 24 ASCII characters, so 24 bytes: well under the 72-byte BCrypt limit. */
	public static final String PASSWORD = randomPassword();

	public static final int COST = 12;

	private static final String HASH = hashWithCost(COST);

	private TestAdminPassword() {
	}

	/** Replaces the unusable hash of application-test.yml by the hash of this run. */
	public static void registerHash(DynamicPropertyRegistry registry) {
		registry.add("portfolio.auth.admin-password-hash", () -> HASH);
	}

	/** Registers the hash of the same password at another cost (R26). */
	public static void registerHashWithCost(DynamicPropertyRegistry registry, int cost) {
		String hash = hashWithCost(cost);
		registry.add("portfolio.auth.admin-password-hash", () -> hash);
	}

	private static String hashWithCost(int cost) {
		return new BCryptPasswordEncoder(cost).encode(PASSWORD);
	}

	private static String randomPassword() {
		byte[] bytes = new byte[18];
		new SecureRandom().nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
