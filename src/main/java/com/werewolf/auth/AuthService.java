package com.werewolf.auth;

import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import com.werewolf.user.UserDto;
import com.werewolf.user.UserService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Phát access JWT + refresh token xoay vòng (ADR-0005). */
@Service
class AuthService {

	record AuthResponse(String accessToken, String refreshToken, long expiresIn, UserDto user) {}

	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserService users;
	private final GoogleIdTokenVerifier google;
	private final RefreshTokenRepository refreshTokens;
	private final JwtEncoder jwtEncoder;
	private final AppProperties.Jwt jwtProps;

	AuthService(UserService users, GoogleIdTokenVerifier google, RefreshTokenRepository refreshTokens,
			JwtEncoder jwtEncoder, AppProperties props) {
		this.users = users;
		this.google = google;
		this.refreshTokens = refreshTokens;
		this.jwtEncoder = jwtEncoder;
		this.jwtProps = props.jwt();
	}

	@Transactional
	AuthResponse loginGuest(String displayName) {
		return issue(users.createGuest(displayName));
	}

	@Transactional
	AuthResponse loginGoogle(String idToken) {
		var id = google.verify(idToken);
		return issue(users.upsertGoogle(id.sub(), id.email(), id.name(), id.picture()));
	}

	/** Dùng lại token đã xoay = dấu hiệu bị đánh cắp: thu hồi toàn bộ phiên của user. */
	@Transactional(noRollbackFor = ApiException.class)
	AuthResponse refresh(String rawToken) {
		var token = refreshTokens.findByTokenHash(hash(rawToken)).orElseThrow(AuthService::invalidRefresh);
		var now = Instant.now();
		if (token.getRevokedAt() != null) {
			refreshTokens.revokeAllForUser(token.getUserId(), now);
			throw invalidRefresh();
		}
		if (token.getExpiresAt().isBefore(now)) throw invalidRefresh();
		token.setRevokedAt(now);
		return issue(users.get(token.getUserId()));
	}

	@Transactional
	void logout(String rawToken) {
		refreshTokens.findByTokenHash(hash(rawToken)).ifPresent(t -> {
			if (t.getRevokedAt() == null) t.setRevokedAt(Instant.now());
		});
	}

	private AuthResponse issue(UserDto user) {
		var now = Instant.now();
		var claims = JwtClaimsSet.builder()
				.issuer("werewolf-be")
				.subject(user.id().toString())
				.issuedAt(now)
				.expiresAt(now.plusSeconds(jwtProps.accessTtlSeconds()))
				.claim("name", user.displayName())
				.claim("kind", user.kind().name())
				.build();
		var access = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));

		var bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		var refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		refreshTokens.save(new RefreshToken(user.id(), hash(refresh), now.plus(Duration.ofDays(jwtProps.refreshTtlDays()))));

		return new AuthResponse(access.getTokenValue(), refresh, jwtProps.accessTtlSeconds(), user);
	}

	private static String hash(String raw) {
		try {
			var digest = MessageDigest.getInstance("SHA-256").digest(String.valueOf(raw).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static ApiException invalidRefresh() {
		return ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid or expired");
	}
}
