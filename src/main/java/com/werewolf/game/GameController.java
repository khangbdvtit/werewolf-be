package com.werewolf.game;

import com.werewolf.room.RoomCode;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class GameController {

	private final GameService games;

	GameController(GameService games) {
		this.games = games;
	}

	record NarratorRequest(UUID playerId) {}

	/** Chủ phòng đổi quản trò giữa ván; {@code playerId} null = hệ thống dẫn (REST.md). */
	@PostMapping("/api/v1/rooms/{code}/narrator")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void narrator(@PathVariable String code, @AuthenticationPrincipal Jwt jwt, @RequestBody NarratorRequest req) {
		games.changeNarrator(RoomCode.require(code), UUID.fromString(jwt.getSubject()), req.playerId());
	}

	/** Bắt đầu ván qua REST để có mã lỗi đồng bộ; kết quả đến qua WebSocket (REST.md). */
	@PostMapping("/api/v1/rooms/{code}/start")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void start(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
		games.start(RoomCode.require(code), UUID.fromString(jwt.getSubject()));
	}
}
