package io.github.corentinferry.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Builds the JWTs the authentication tests send, signed with a secret drawn at
 * random for each run: no real or committed value ever signs a test token.
 *
 * <p>The secret is 64 bytes, not the 32 the application requires, because
 * Nimbus refuses to sign HS512 with a key shorter than 512 bits, and the HS512
 * test must use the very same key to prove that the algorithm alone is refused.
 */
public final class TestJwts {

	/** Instant of the fixed test clock; every token is built relative to it. */
	public static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

	public static final String COOKIE_NAME = "__Host-portfolio_auth";
	public static final String ADMIN_USERNAME = "test-admin";
	public static final String ISSUER = "portfolio-backend";

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final byte[] SECRET = randomBytes(64);
	private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

	private TestJwts() {
	}

	/** Replaces the secret of application-test.yml by the secret of this run. */
	public static void registerSecret(DynamicPropertyRegistry registry) {
		registry.add("portfolio.auth.jwt-secret", () -> Base64.getEncoder().encodeToString(SECRET));
	}

	/** Claims of a valid admin token: issued a minute ago, expiring in 30 minutes. */
	public static JWTClaimsSet.Builder validClaims() {
		return new JWTClaimsSet.Builder()
				.subject(ADMIN_USERNAME)
				.issuer(ISSUER)
				.issueTime(Date.from(NOW.minusSeconds(60)))
				.expirationTime(Date.from(NOW.plusSeconds(30 * 60)));
	}

	public static String valid() {
		return hs256(validClaims().build());
	}

	public static String hs256(JWTClaimsSet claims) {
		return sign(JWSAlgorithm.HS256, macSigner(SECRET), claims);
	}

	/** HS512 with the application secret itself: only the algorithm differs. */
	public static String hs512WithApplicationSecret(JWTClaimsSet claims) {
		return sign(JWSAlgorithm.HS512, macSigner(SECRET), claims);
	}

	public static String hs256WithAnotherKey(JWTClaimsSet claims) {
		return sign(JWSAlgorithm.HS256, macSigner(randomBytes(64)), claims);
	}

	public static String rs256(JWTClaimsSet claims) {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return sign(JWSAlgorithm.RS256, new RSASSASigner(generator.generateKeyPair().getPrivate()), claims);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** An unsecured JWT: header {"alg":"none"} and an empty signature. */
	public static String unsigned(JWTClaimsSet claims) {
		return new PlainJWT(claims).serialize();
	}

	/** A valid HS256 header and payload whose signature segment is empty. */
	public static String hs256WithEmptySignature(JWTClaimsSet claims) {
		String token = hs256(claims);
		return token.substring(0, token.lastIndexOf('.') + 1);
	}

	/**
	 * Keeps the header and the signature of a valid token but swaps its payload,
	 * as an attacker editing the cookie would.
	 */
	public static String tamperedPayload(JWTClaimsSet forgedClaims) {
		String[] parts = valid().split("\\.");
		String payload = BASE64_URL.encodeToString(forgedClaims.toString().getBytes(StandardCharsets.UTF_8));
		return parts[0] + "." + payload + "." + parts[2];
	}

	/** True if the token is signed with the secret of this run, the one the application uses. */
	public static boolean signedWithApplicationSecret(SignedJWT jwt) {
		try {
			return jwt.verify(new MACVerifier(SECRET));
		} catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String sign(JWSAlgorithm algorithm, JWSSigner signer, JWTClaimsSet claims) {
		SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), claims);
		try {
			jwt.sign(signer);
		} catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
		return jwt.serialize();
	}

	private static MACSigner macSigner(byte[] key) {
		try {
			return new MACSigner(key);
		} catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] randomBytes(int length) {
		byte[] bytes = new byte[length];
		RANDOM.nextBytes(bytes);
		return bytes;
	}
}
