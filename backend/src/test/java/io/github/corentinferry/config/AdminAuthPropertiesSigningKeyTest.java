package io.github.corentinferry.config;

import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/**
 * The record keeps the secret as a string and hands out the decoded key on
 * demand, a fresh key each time, so no caller can alter the key of another.
 */
class AdminAuthPropertiesSigningKeyTest {

	private static final String RAW_SECRET = "signing-key-test-secret-32-bytes";
	private static final String BASE64_SECRET =
			Base64.getEncoder().encodeToString(RAW_SECRET.getBytes(StandardCharsets.UTF_8));
	private static final String FAKE_HASH = "$2y$12$" + "a".repeat(53);

	private final AdminAuthProperties properties =
			new AdminAuthProperties("test-admin", FAKE_HASH, BASE64_SECRET, 30);

	@Test
	void signingKeyIsTheDecodedSecretForHmacSha256() {
		SecretKey key = properties.jwtSigningKey();

		assertArrayEquals(RAW_SECRET.getBytes(StandardCharsets.UTF_8), key.getEncoded());
		assertEquals("HmacSHA256", key.getAlgorithm());
	}

	@Test
	void eachCallReturnsAFreshKey() {
		assertNotSame(properties.jwtSigningKey(), properties.jwtSigningKey());
	}

	@Test
	void toStringRevealsNeitherTheSecretNorItsDecodedForm() {
		String text = properties.toString();

		assertFalse(text.contains(BASE64_SECRET), text);
		assertFalse(text.contains(RAW_SECRET), text);
	}
}
