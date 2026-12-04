package com.werewolf.game;

import com.werewolf.room.RoomCode;
import java.security.Principal;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Controller
class GameStompController {

	private final GameService games;

	GameStompController(GameService games) {
		this.games = games;
	}

	@MessageMapping("/rooms/{code}/actions")
	void act(@DestinationVariable String code, GameAction action, Principal principal) {
		games.act(RoomCode.require(code), UUID.fromString(principal.getName()), action);
	}
}
