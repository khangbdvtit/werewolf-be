package com.werewolf.room;

import java.security.Principal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * Đếm kết nối WebSocket theo user (một user có thể mở nhiều tab) và báo RoomService khi user chuyển
 * giữa có/không có kết nối, để phát PLAYER_CONNECTION.
 * shortcut: lưu trong bộ nhớ, chỉ đúng với 1 instance BE; chuyển sang Redis khi scale ngang.
 */
@Component
class PresenceTracker {

	private final Map<UUID, Integer> sessions = new ConcurrentHashMap<>();
	private final RoomService rooms;

	PresenceTracker(@Lazy RoomService rooms) {
		this.rooms = rooms;
	}

	boolean isConnected(UUID userId) {
		return sessions.containsKey(userId);
	}

	@EventListener
	void onConnected(SessionConnectedEvent event) {
		userId(event.getUser()).ifPresent(id -> {
			if (sessions.merge(id, 1, Integer::sum) == 1) rooms.onConnectionChanged(id, true);
		});
	}

	@EventListener
	void onDisconnected(SessionDisconnectEvent event) {
		userId(event.getUser()).filter(sessions::containsKey).ifPresent(id -> {
			if (sessions.computeIfPresent(id, (k, n) -> n > 1 ? n - 1 : null) == null) {
				rooms.onConnectionChanged(id, false);
			}
		});
	}

	private static Optional<UUID> userId(Principal p) {
		return p == null ? Optional.empty() : Optional.of(UUID.fromString(p.getName()));
	}
}
