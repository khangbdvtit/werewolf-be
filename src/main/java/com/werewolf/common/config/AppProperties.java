package com.werewolf.common.config;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Cấu hình riêng của ứng dụng (prefix {@code app}), giá trị lấy từ biến môi trường. */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
		@NotBlank String feBaseUrl,
		List<String> corsOrigins,
		Jwt jwt,
		Google google,
		Livekit livekit) {

	public record Jwt(@NotBlank String secret, long accessTtlSeconds, long refreshTtlDays) {}

	public record Google(String clientId) {}

	public record Livekit(String url, String apiKey, String apiSecret) {}
}
