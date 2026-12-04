package com.werewolf.auth;

import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Xác minh Google ID token. Cờ {@code app.google.mock=true}: nhận token giả {@code mock:<sub>:<tên>[:<email>]}
 * để dev khi chưa có Client ID; tắt cờ là dùng xác minh thật qua JWKS của Google (ADR-0005).
 */
@Component
class GoogleIdTokenVerifier {

	record GoogleIdentity(String sub, String email, String name, String picture) {}

	private static final String GOOGLE_JWKS = "https://www.googleapis.com/oauth2/v3/certs";
	private static final Set<String> GOOGLE_ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

	private final boolean mock;
	private final NimbusJwtDecoder decoder;

	@Autowired
	GoogleIdTokenVerifier(AppProperties props) {
		this(props.google().mock(), props.google().clientId(),
				props.google().mock() ? null : NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWKS).build());
	}

	/** Test truyền decoder dùng khoá tự tạo thay cho JWKS của Google; luật iss/aud/exp giữ nguyên. */
	GoogleIdTokenVerifier(boolean mock, String clientId, NimbusJwtDecoder decoder) {
		this.mock = mock;
		this.decoder = decoder;
		if (mock) return;
		if (clientId == null || clientId.isBlank()) {
			throw new IllegalStateException("GOOGLE_CLIENT_ID is required when APP_AUTH_GOOGLE_MOCK=false");
		}
		OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
				new JwtTimestampValidator(),
				new JwtClaimValidator<String>("iss", GOOGLE_ISSUERS::contains),
				new JwtClaimValidator<java.util.List<String>>("aud", aud -> aud != null && aud.contains(clientId)));
		decoder.setJwtValidator(validator);
	}

	GoogleIdentity verify(String idToken) {
		return mock ? parseMock(idToken) : verifyReal(idToken);
	}

	private GoogleIdentity verifyReal(String idToken) {
		try {
			Jwt jwt = decoder.decode(idToken);
			return new GoogleIdentity(jwt.getSubject(), jwt.getClaimAsString("email"),
					jwt.getClaimAsString("name"), jwt.getClaimAsString("picture"));
		} catch (JwtException e) {
			throw invalid();
		}
	}

	static GoogleIdentity parseMock(String token) {
		var parts = token == null ? new String[0] : token.split(":", -1);
		if (parts.length < 3 || parts.length > 4 || !parts[0].equals("mock") || parts[1].isBlank() || parts[2].isBlank()) {
			throw invalid();
		}
		return new GoogleIdentity("mock-" + parts[1], parts.length == 4 ? parts[3] : null, parts[2], null);
	}

	private static ApiException invalid() {
		return ApiException.unauthorized("INVALID_GOOGLE_TOKEN", "Google ID token is invalid");
	}
}
