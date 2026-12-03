package com.werewolf.room;

import com.werewolf.common.error.ApiException;
import com.werewolf.common.realtime.EventSender;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

@Controller
class RoomStompController {

	private final RoomService rooms;
	private final EventSender events;

	RoomStompController(RoomService rooms, EventSender events) {
		this.rooms = rooms;
		this.events = events;
	}

	/** Client xin trạng thái đầy đủ (mới vào hoặc thấy hổng seq) → ROOM_SNAPSHOT riêng. */
	@MessageMapping("/rooms/{code}/sync")
	void sync(@DestinationVariable String code, Principal principal) {
		var userId = UUID.fromString(principal.getName());
		var snapshot = rooms.snapshot(code, userId);
		events.toUser(userId, snapshot.room().code(), "ROOM_SNAPSHOT", snapshot);
	}

	record ChatRequest(String text) {}

	@MessageMapping("/rooms/{code}/chat")
	void chat(@DestinationVariable String code, ChatRequest req, Principal principal) {
		rooms.chat(code, UUID.fromString(principal.getName()), req == null ? null : req.text());
	}

	@MessageExceptionHandler(ApiException.class)
	@SendToUser(destinations = "/queue/errors", broadcast = false)
	Map<String, String> onError(ApiException ex) {
		return Map.of("code", ex.code(), "message", ex.getMessage());
	}
}
