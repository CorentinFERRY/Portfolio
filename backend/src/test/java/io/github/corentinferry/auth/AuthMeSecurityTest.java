package io.github.corentinferry.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves that GET /api/auth/me trusts only a valid HS256 JWT carried by the
 * auth cookie, and that every rejection looks the same to the client: the
 * reason (expired, forged, wrong algorithm...) is never revealed.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AuthMeSecurityTest {

	private static final String ME = "/api/auth/me";
	private static final String GENERIC_401_BODY = "{\"error\":\"unauthorized\"}";

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	// R9: also proves that the filter added by http.addFilter(...) runs before
	// authorization, since nothing else could authenticate the request.
	@Test
	void validCookieReturnsOnlyTheUsername() throws Exception {
		mockMvc.perform(me(TestJwts.valid()))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"username\":\"test-admin\"}", JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	// R3
	@Test
	void missingCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(ME));
	}

	// R4: the payload is edited (exp pushed a day later), the signature is kept.
	@Test
	void tamperedPayloadIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.tamperedPayload(TestJwts.validClaims()
				.expirationTime(Date.from(TestJwts.NOW.plusSeconds(86_400))).build())));
	}

	// R5
	@Test
	void tokenSignedWithAnotherKeyIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256WithAnotherKey(TestJwts.validClaims().build())));
	}

	// R6
	@Test
	void tokenExpiredOneSecondAgoIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims()
				.expirationTime(Date.from(TestJwts.NOW.minusSeconds(1))).build())));
	}

	// R6: with a clock skew of zero, a token is still valid one second before exp.
	@Test
	void tokenExpiringInOneSecondIsAccepted() throws Exception {
		mockMvc.perform(me(TestJwts.hs256(TestJwts.validClaims()
						.expirationTime(Date.from(TestJwts.NOW.plusSeconds(1))).build())))
				.andExpect(status().isOk());
	}

	// R6, characterization of a known gap: RFC 7519 requires rejecting a token
	// on or after exp, but JwtTimestampValidator only rejects when now is
	// strictly after exp. Recorded in the slice 9 ADR; no custom validator.
	@Test
	void tokenExpiringExactlyNowIsAcceptedBySpringTimestampValidator() throws Exception {
		mockMvc.perform(me(TestJwts.hs256(TestJwts.validClaims()
						.expirationTime(Date.from(TestJwts.NOW)).build())))
				.andExpect(status().isOk());
	}

	// R6: JwtTimestampValidator accepts a missing exp unless told otherwise.
	@Test
	void tokenWithoutExpiryIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims()
				.expirationTime(null).build())));
	}

	// R6
	@Test
	void tokenNotYetValidIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims()
				.notBeforeTime(Date.from(TestJwts.NOW.plusSeconds(1))).build())));
	}

	// R7
	@Test
	void unsignedTokenIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.unsigned(TestJwts.validClaims().build())));
	}

	// R7: same key as the application, so only the algorithm can cause the refusal.
	@Test
	void hs512TokenSignedWithTheApplicationSecretIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs512WithApplicationSecret(TestJwts.validClaims().build())));
	}

	// R7
	@Test
	void rs256TokenIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.rs256(TestJwts.validClaims().build())));
	}

	// R7
	@Test
	void hs256TokenWithEmptySignatureIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256WithEmptySignature(TestJwts.validClaims().build())));
	}

	// R8
	@Test
	void emptyCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(""));
	}

	// R8
	@Test
	void cookieThatIsNotAJwtIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me("not-a-jwt"));
	}

	// R8
	@Test
	void cookieWithTwoSegmentsIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me("a.b"));
	}

	// R8
	@Test
	void cookieWithCharactersOutsideBase64UrlIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me("e30!.e30*.c2ln"));
	}

	// R8: two auth cookies are ambiguous (cookie tossing), even if both are valid.
	@Test
	void duplicateAuthCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(ME).cookie(
				new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()),
				new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid())));
	}

	// R9: a valid signature for another subject is not the admin.
	@Test
	void tokenForAnotherSubjectIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims().subject("intruder").build())));
	}

	// R9
	@Test
	void tokenWithoutSubjectIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims().subject(null).build())));
	}

	// R9
	@Test
	void tokenFromAnotherIssuerIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims().issuer("someone-else").build())));
	}

	// R9
	@Test
	void tokenWithoutIssuerIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(me(TestJwts.hs256(TestJwts.validClaims().issuer(null).build())));
	}

	// R9, characterization: iat is not required at verification. Spring's
	// MappedJwtClaimSetConverter derives a missing iat from exp - 1 s, so no
	// validator could see it absent; and only the holder of the secret can sign,
	// who could add an iat anyway. The guarantee moves to issuance (group C).
	@Test
	void tokenWithoutIssuedAtIsAcceptedBecauseSpringDerivesIt() throws Exception {
		mockMvc.perform(me(TestJwts.hs256(TestJwts.validClaims().issueTime(null).build())))
				.andExpect(status().isOk());
	}

	// R9: the cookie is the only carrier; a valid token in the header is ignored.
	@Test
	void validTokenInBearerHeaderWithoutCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwts.valid()));
	}

	// R9: an invalid header next to a valid cookie changes nothing, so the header is never read.
	@Test
	void invalidBearerHeaderNextToValidCookieIsIgnored() throws Exception {
		mockMvc.perform(me(TestJwts.valid()).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"username\":\"test-admin\"}", JsonCompareMode.STRICT));
	}

	private static MockHttpServletRequestBuilder me(String token) {
		return get(ME).cookie(new Cookie(TestJwts.COOKIE_NAME, token));
	}

	private void assertGenericUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(content().json(GENERIC_401_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}
}
