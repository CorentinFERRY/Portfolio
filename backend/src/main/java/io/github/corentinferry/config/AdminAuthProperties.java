package io.github.corentinferry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Credentials of the single admin and the key that signs its JWT.
 *
 * <p>Everything is checked here, at startup. The hash and the secret stay
 * plain strings on purpose: a conversion done by the binder would print the
 * rejected value in the failure report, whereas an exception thrown here only
 * shows its own message, which never repeats a value.
 */
@ConfigurationProperties(prefix = "portfolio.auth")
public record AdminAuthProperties(String adminUsername, String adminPasswordHash, String jwtSecret,
		Integer tokenTtlMinutes) {

	private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{1,64}");
	private static final Pattern BCRYPT_HASH = Pattern.compile("\\$2[aby]\\$(\\d\\d)\\$[./A-Za-z0-9]{53}");
	// 12 resists offline guessing; above 14 every login, and the dummy check of an
	// unknown user that runs at the same cost, would take seconds.
	private static final int MIN_BCRYPT_COST = 12;
	private static final int MAX_BCRYPT_COST = 14;
	// HS256 needs a key at least as long as its 256-bit output.
	private static final int MIN_SECRET_BYTES = 32;
	private static final int DEFAULT_TOKEN_TTL_MINUTES = 30;
	private static final int MIN_TOKEN_TTL_MINUTES = 5;
	private static final int MAX_TOKEN_TTL_MINUTES = 120;

	public AdminAuthProperties {
		validateUsername(adminUsername);
		validatePasswordHash(adminPasswordHash);
		validateJwtSecret(jwtSecret);
		if (tokenTtlMinutes == null) {
			tokenTtlMinutes = DEFAULT_TOKEN_TTL_MINUTES;
		}
		if (tokenTtlMinutes < MIN_TOKEN_TTL_MINUTES || tokenTtlMinutes > MAX_TOKEN_TTL_MINUTES) {
			throw new IllegalStateException("portfolio.auth.token-ttl-minutes must be between "
					+ MIN_TOKEN_TTL_MINUTES + " and " + MAX_TOKEN_TTL_MINUTES);
		}
	}

	private static void validateUsername(String username) {
		if (username == null || username.isBlank()) {
			throw new IllegalStateException("portfolio.auth.admin-username is required");
		}
		if (!USERNAME.matcher(username).matches()) {
			throw new IllegalStateException("portfolio.auth.admin-username is invalid");
		}
	}

	private static void validatePasswordHash(String hash) {
		if (hash == null || hash.isBlank()) {
			throw new IllegalStateException("portfolio.auth.admin-password-hash is required");
		}
		Matcher matcher = BCRYPT_HASH.matcher(hash);
		if (!matcher.matches()) {
			throw invalidPasswordHash();
		}
		int cost = Integer.parseInt(matcher.group(1));
		if (cost < MIN_BCRYPT_COST || cost > MAX_BCRYPT_COST) {
			throw invalidPasswordHash();
		}
	}

	private static IllegalStateException invalidPasswordHash() {
		return new IllegalStateException("portfolio.auth.admin-password-hash must be a bcrypt hash with a cost between "
				+ MIN_BCRYPT_COST + " and " + MAX_BCRYPT_COST);
	}

	private static void validateJwtSecret(String secret) {
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("portfolio.auth.jwt-secret is required");
		}
		if (decodeSecret(secret).length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
					"portfolio.auth.jwt-secret must decode to at least " + MIN_SECRET_BYTES + " bytes");
		}
	}

	private static byte[] decodeSecret(String secret) {
		try {
			return Base64.getDecoder().decode(secret);
		} catch (IllegalArgumentException e) {
			// Not chained: the decoder's message names the offending character of the secret.
			throw new IllegalStateException("portfolio.auth.jwt-secret must be base64");
		}
	}

	/**
	 * The HS256 key decoded from the secret, built anew on each call so that no
	 * caller shares, or can alter, the key of another.
	 */
	public SecretKey jwtSigningKey() {
		return new SecretKeySpec(decodeSecret(jwtSecret), "HmacSHA256");
	}

	/**
	 * The BCrypt cost of the configured hash, already checked at startup. The
	 * encoder takes it, so that the dummy check of an unknown user costs the
	 * same work as the check of the admin.
	 */
	public int adminPasswordHashCost() {
		Matcher matcher = BCRYPT_HASH.matcher(adminPasswordHash);
		if (!matcher.matches()) {
			throw invalidPasswordHash();
		}
		return Integer.parseInt(matcher.group(1));
	}

	@Override
	public String toString() {
		return "AdminAuthProperties[adminUsername=" + adminUsername
				+ ", adminPasswordHash=[REDACTED], jwtSecret=[REDACTED], tokenTtlMinutes=" + tokenTtlMinutes + "]";
	}
}
