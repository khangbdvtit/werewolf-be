package com.werewolf.game;

import com.werewolf.common.error.ApiException;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

@Controller
class GameStompController {

	private final GameService games;

	GameStompController(GameService games) {
		this.games = games;
	}

	@MessageMapping("/rooms/{code}/actions")
	void act(@DestinationVariable String code, GameAction action, Principal principal) {
		games.act(code.toUpperCase(), UUID.fromString(principal.getName()), action);
	}

	@MessageExceptionHandler(ApiException.class)
	@SendToUser(destinations = "/queue/errors", broadcast = false)
	Map<String, String> onError(ApiException ex) {
		return Map.of("code", ex.code(), "message", ex.getMessage());
	}
}
