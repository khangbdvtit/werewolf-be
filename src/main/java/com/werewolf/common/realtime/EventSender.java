package com.werewolf.common.realtime;

import java.time.Instant;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Gửi sự kiện STOMP: công khai tới {@code /topic/rooms/{code}}, riêng tới {@code /user/{id}/queue/events}. */
@Component
public class EventSender {

	private final SimpMessagingTemplate template;

	EventSender(SimpMessagingTemplate template) {
		this.template = template;
	}

	public void toRoom(String roomCode, long seq, String type, Object payload) {
		template.convertAndSend("/topic/rooms/" + roomCode, new Envelope(type, roomCode, seq, Instant.now(), payload));
	}

	public void toUser(UUID userId, String roomCode, String type, Object payload) {
		template.convertAndSendToUser(userId.toString(), "/queue/events",
				new Envelope(type, roomCode, null, Instant.now(), payload));
	}
}
