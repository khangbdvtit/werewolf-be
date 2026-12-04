package com.werewolf;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Nền cho test tích hợp: app thật (cổng ngẫu nhiên, cho WebSocket) + Postgres/Redis qua Testcontainers.
 * Tự bỏ qua khi máy không có Docker; CI luôn chạy.
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
// .env của máy dev có thể bật Google thật: test luôn dùng token mock
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {"app.google.mock=true", "app.google.client-id="})
@AutoConfigureMockMvc
public abstract class IntegrationTest {

	@Autowired
	protected MockMvcTester mvc;

	@LocalServerPort
	protected int port;

	protected record Session(String userId, String accessToken, String refreshToken) {}

	protected Session guest(String name) {
		var json = body(call(HttpMethod.POST, "/api/v1/auth/guest", null, "{\"displayName\":\"" + name + "\"}"), 200);
		return new Session(JsonPath.read(json, "$.user.id"), JsonPath.read(json, "$.accessToken"),
				JsonPath.read(json, "$.refreshToken"));
	}

	protected MvcTestResult call(HttpMethod method, String path, String token, String jsonBody) {
		var req = mvc.method(method).uri(path);
		if (token != null) req = req.header("Authorization", "Bearer " + token);
		if (jsonBody != null) req = req.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
		return req.exchange();
	}

	/** Kiểm tra status và trả body dạng chuỗi JSON. */
	protected static String body(MvcTestResult result, int expectedStatus) {
		assertThat(result).hasStatus(expectedStatus);
		try {
			return result.getResponse().getContentAsString();
		} catch (java.io.UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	protected static <T> T read(String json, String path) {
		return JsonPath.read(json, path);
	}
}
