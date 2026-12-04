package com.werewolf.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.werewolf.common.error.ApiException;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class GoogleIdTokenVerifierTest {

	@Test
	void parsesMockToken() {
		var id = GoogleIdTokenVerifier.parseMock("mock:alice:Alice Nguyen:alice@x.com");
		assertThat(id.sub()).isEqualTo("mock-alice");
		assertThat(id.name()).isEqualTo("Alice Nguyen");
		assertThat(id.email()).isEqualTo("alice@x.com");
	}

	@Test
	void rejectsMalformedMockTokens() {
		for (var bad : new String[] {null, "", "mock:alice", "mock::Alice", "real:alice:Alice", "mock:a:b:c:d"}) {
			assertThatThrownBy(() -> GoogleIdTokenVerifier.parseMock(bad))
					.isInstanceOf(ApiException.class)
					.extracting(e -> ((ApiException) e).code()).isEqualTo("INVALID_GOOGLE_TOKEN");
		}
	}

	// ---------------------------------------------------------------- token thật (khoá tự tạo thay JWKS Google)

	private static final String CLIENT_ID = "test-client.apps.googleusercontent.com";
	private static final RSAKey KEY = generate();

	private static RSAKey generate() {
		try {
			return new RSAKeyGenerator(2048).generate();
		} catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private final GoogleIdTokenVerifier real = verifierFor(KEY);

	private static GoogleIdTokenVerifier verifierFor(RSAKey key) {
		try {
			return new GoogleIdTokenVerifier(false, CLIENT_ID, NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build());
		} catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String token(RSAKey key, String iss, String aud, Instant exp) throws JOSEException {
		var claims = new JWTClaimsSet.Builder().issuer(iss).audience(aud).subject("1234567890")
				.claim("email", "kam@example.com").claim("name", "Kam").claim("picture", "https://lh3.googleusercontent.com/a/x")
				.issueTime(Date.from(exp.minusSeconds(3600))).expirationTime(Date.from(exp)).build();
		var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

	@Test
	void acceptsValidGoogleToken() throws Exception {
		var id = real.verify(token(KEY, "https://accounts.google.com", CLIENT_ID, Instant.now().plusSeconds(600)));
		assertThat(id).isEqualTo(new GoogleIdTokenVerifier.GoogleIdentity("1234567890", "kam@example.com", "Kam",
				"https://lh3.googleusercontent.com/a/x"));
		assertThat(real.verify(token(KEY, "accounts.google.com", CLIENT_ID, Instant.now().plusSeconds(600))).sub())
				.isEqualTo("1234567890");
	}

	@Test
	void rejectsWrongAudienceIssuerExpirySignatureAndMockTokens() throws Exception {
		var later = Instant.now().plusSeconds(600);
		for (var bad : new String[] {
				token(KEY, "https://accounts.google.com", "another-client", later),
				token(KEY, "https://evil.example.com", CLIENT_ID, later),
				token(KEY, "https://accounts.google.com", CLIENT_ID, Instant.now().minusSeconds(600)),
				token(generate(), "https://accounts.google.com", CLIENT_ID, later),
				"mock:alice:Alice",
				"not-a-jwt"}) {
			assertThatThrownBy(() -> real.verify(bad))
					.isInstanceOf(ApiException.class)
					.extracting(e -> ((ApiException) e).code()).isEqualTo("INVALID_GOOGLE_TOKEN");
		}
	}

	@Test
	void realModeNeedsClientId() {
		assertThatThrownBy(() -> new GoogleIdTokenVerifier(false, " ", null)).isInstanceOf(IllegalStateException.class);
	}
}
