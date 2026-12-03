package com.werewolf.common.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Cấu hình riêng của ứng dụng (prefix {@code app}), giá trị lấy từ biến môi trường. */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
		@NotBlank String feBaseUrl,
		@NotBlank String defaultAvatarUrl,
		List<String> corsOrigins,
		Jwt jwt,
		Google google,
		Livekit livekit) {

	/** {@code secret} dùng cho HS256 nên phải >= 32 byte. */
	public record Jwt(@NotBlank @Size(min = 32) String secret, long accessTtlSeconds, long refreshTtlDays) {}

	/** {@code mock = true}: chấp nhận ID token giả dạng {@code mock:<sub>:<name>} (chỉ dùng khi dev). */
	public record Google(String clientId, boolean mock) {}

	public record Livekit(String url, String apiKey, String apiSecret) {}
}
