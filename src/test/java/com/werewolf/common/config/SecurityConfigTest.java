package com.werewolf.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Kiểm tra luật bảo mật không cần Docker: API không có Bearer token → 401. */
@WebMvcTest
@Import(SecurityConfig.class)
class SecurityConfigTest {

	@Autowired
	MockMvcTester mvc;

	@Test
	void apiWithoutTokenIsUnauthorized() {
		assertThat(mvc.get().uri("/api/v1/me")).hasStatus(401);
	}

	@Test
	void apiWithInvalidTokenIsUnauthorized() {
		assertThat(mvc.get().uri("/api/v1/me").header("Authorization", "Bearer not-a-jwt")).hasStatus(401);
	}
}
