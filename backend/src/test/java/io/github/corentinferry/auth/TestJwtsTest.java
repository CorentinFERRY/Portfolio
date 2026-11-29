package io.github.corentinferry.auth;

import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards the R4 test against a false positive: a tampered token must be a
 * readable JWT whose only defect is its signature. If the payload could not
 * be parsed, the 401 would come from parsing, not from signature checking.
 */
class TestJwtsTest {

	@Test
	void tamperedPayloadIsReadableWithTheForgedClaimsAndTheOriginalSignature() throws Exception {
		Date forgedExpiry = Date.from(TestJwts.NOW.plusSeconds(86_400));

		SignedJWT tampered = SignedJWT.parse(TestJwts.tamperedPayload(
				TestJwts.validClaims().expirationTime(forgedExpiry).build()));
		SignedJWT original = SignedJWT.parse(TestJwts.valid());

		assertEquals(forgedExpiry, tampered.getJWTClaimsSet().getExpirationTime());
		assertEquals(original.getSignature(), tampered.getSignature());
		assertEquals(original.getHeader().toBase64URL(), tampered.getHeader().toBase64URL());
	}
}
