package com.werewolf.common.error;

import java.util.Map;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.ControllerAdvice;

/** Lỗi khi xử lý message STOMP → {@code /user/queue/errors} của người gửi (WEBSOCKET.md). */
@ControllerAdvice
class StompErrorAdvice {

	@MessageExceptionHandler(ApiException.class)
	@SendToUser(destinations = "/queue/errors", broadcast = false)
	Map<String, String> onError(ApiException ex) {
		return Map.of("code", ex.code(), "message", ex.getMessage());
	}
}
