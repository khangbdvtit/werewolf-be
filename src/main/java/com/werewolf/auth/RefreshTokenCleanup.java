package com.werewolf.auth;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Xoá refresh token đã hết hạn mỗi đêm. Token đã thu hồi nhưng còn hạn được giữ lại để phát hiện dùng lại. */
@Component
class RefreshTokenCleanup {

	private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanup.class);

	private final RefreshTokenRepository tokens;

	RefreshTokenCleanup(RefreshTokenRepository tokens) {
		this.tokens = tokens;
	}

	@Scheduled(cron = "0 0 4 * * *")
	void purgeExpired() {
		var removed = tokens.deleteExpired(Instant.now());
		if (removed > 0) log.info("Removed {} expired refresh tokens", removed);
	}
}
