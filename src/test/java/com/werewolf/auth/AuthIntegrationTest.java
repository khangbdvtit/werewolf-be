package com.werewolf.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

class AuthIntegrationTest extends IntegrationTest {

	@Test
	void healthIsPublic() {
		assertThat(read(body(call(HttpMethod.GET, "/actuator/health", null, null), 200), "$.status").toString())
				.isEqualTo("UP");
	}

	@Test
	void guestLoginThenMe() {
		var s = guest("  Mèo Đen  ");
		var me = body(call(HttpMethod.GET, "/api/v1/me", s.accessToken(), null), 200);
		assertThat(read(me, "$.displayName").toString()).isEqualTo("Mèo Đen");
		assertThat(read(me, "$.kind").toString()).isEqualTo("GUEST");
	}

	@Test
	void guestNameIsValidated() {
		var res = body(call(HttpMethod.POST, "/api/v1/auth/guest", null, "{\"displayName\":\"x\"}"), 400);
		assertThat(read(res, "$.code").toString()).isEqualTo("VALIDATION_FAILED");
		assertThat(read(res, "$.errors[0].field").toString()).isEqualTo("displayName");
	}

	@Test
	void apiWithoutTokenIs401WithCode() {
		var res = body(call(HttpMethod.GET, "/api/v1/me", null, null), 401);
		assertThat(read(res, "$.code").toString()).isEqualTo("UNAUTHENTICATED");
		body(call(HttpMethod.GET, "/api/v1/me", "not-a-jwt", null), 401);
	}

	@Test
	void mockGoogleLoginIsStablePerSub() {
		var first = body(call(HttpMethod.POST, "/api/v1/auth/google", null, "{\"idToken\":\"mock:alice-it:Alice:a@x.com\"}"), 200);
		var second = body(call(HttpMethod.POST, "/api/v1/auth/google", null, "{\"idToken\":\"mock:alice-it:Alice\"}"), 200);
		assertThat(read(first, "$.user.id").toString()).isEqualTo(read(second, "$.user.id").toString());
		assertThat(read(first, "$.user.kind").toString()).isEqualTo("GOOGLE");

		var bad = body(call(HttpMethod.POST, "/api/v1/auth/google", null, "{\"idToken\":\"eyJhbGciOi.fake\"}"), 401);
		assertThat(read(bad, "$.code").toString()).isEqualTo("INVALID_GOOGLE_TOKEN");
	}

	@Test
	void refreshRotatesAndReuseRevokesAllSessions() {
		var s = guest("Rotator");
		var rotated = body(call(HttpMethod.POST, "/api/v1/auth/refresh", null, refresh(s.refreshToken())), 200);
		String newRefresh = read(rotated, "$.refreshToken");
		assertThat(newRefresh).isNotEqualTo(s.refreshToken());

		// dùng lại token cũ → bị từ chối và thu hồi luôn token mới
		var reuse = body(call(HttpMethod.POST, "/api/v1/auth/refresh", null, refresh(s.refreshToken())), 401);
		assertThat(read(reuse, "$.code").toString()).isEqualTo("INVALID_REFRESH_TOKEN");
		body(call(HttpMethod.POST, "/api/v1/auth/refresh", null, refresh(newRefresh)), 401);
	}

	@Test
	void logoutRevokesRefreshToken() {
		var s = guest("Leaver");
		body(call(HttpMethod.POST, "/api/v1/auth/logout", null, refresh(s.refreshToken())), 204);
		body(call(HttpMethod.POST, "/api/v1/auth/refresh", null, refresh(s.refreshToken())), 401);
	}

	@Autowired
	RefreshTokenRepository tokens;

	@Autowired
	RefreshTokenCleanup cleanup;

	@Test
	void cleanupRemovesOnlyExpiredTokens() {
		var s = guest("Cleanup");
		var userId = java.util.UUID.fromString(s.userId());
		var expired = tokens.save(new RefreshToken(userId, "expired-" + userId, java.time.Instant.now().minusSeconds(60)));
		cleanup.purgeExpired();
		assertThat(tokens.findById(expired.getId())).isEmpty();
		// token còn hạn vẫn dùng được
		body(call(HttpMethod.POST, "/api/v1/auth/refresh", null, refresh(s.refreshToken())), 200);
	}

	private static String refresh(String token) {
		return "{\"refreshToken\":\"" + token + "\"}";
	}
}
