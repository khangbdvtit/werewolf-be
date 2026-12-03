package com.werewolf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Cả app chạy với Postgres + Redis thật: health UP và API cần JWT. Bỏ qua nếu máy không có Docker. */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.MOCK)
@AutoConfigureMockMvc
class HealthIntegrationTest {

	@Autowired
	MockMvcTester mvc;

	@Test
	void healthIsUpAndPublic() {
		assertThat(mvc.get().uri("/actuator/health")).hasStatusOk().bodyJson()
				.extractingPath("$.status").isEqualTo("UP");
	}

	@Test
	void apiRequiresAuthentication() {
		assertThat(mvc.get().uri("/api/v1/me")).hasStatus(401);
	}
}
