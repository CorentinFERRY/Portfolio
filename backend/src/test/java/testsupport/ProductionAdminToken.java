package testsupport;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.config.ProductionContext;

import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * An admin token for a context started by ProductionContext: signed with its
 * fake secret, for its admin name, on the real clock it runs with. The tests
 * of slice 11d group 1 keep their own copy (a limit written in
 * docs/slice11d-requirements.md).
 */
public final class ProductionAdminToken {

	private ProductionAdminToken() {
	}

	public static String create() {
		Instant now = Instant.now();
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
				.subject(ProductionContext.ADMIN_USERNAME)
				.issuer(TestJwts.ISSUER)
				.issueTime(Date.from(now.minusSeconds(60)))
				.expirationTime(Date.from(now.plusSeconds(30 * 60)))
				.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
		try {
			jwt.sign(new MACSigner(Base64.getDecoder().decode(ProductionContext.JWT_SECRET)));
		}
		catch (JOSEException exception) {
			throw new IllegalStateException(exception);
		}
		return jwt.serialize();
	}

}
