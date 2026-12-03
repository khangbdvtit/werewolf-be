package com.werewolf.room;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * Chỉ thành viên phòng được SUBSCRIBE {@code /topic/rooms/{code}}; mọi topic khác bị chặn.
 * Dùng RoomStore (không dùng RoomService) để tránh vòng phụ thuộc với cấu hình broker.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class RoomSubscriptionInterceptor implements ChannelInterceptor {

	private static final Pattern ROOM_TOPIC = Pattern.compile("^/topic/rooms/([0-9A-Z]{6})$");

	private final RoomStore store;

	RoomSubscriptionInterceptor(RoomStore store) {
		this.store = store;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		var accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null || !StompCommand.SUBSCRIBE.equals(accessor.getCommand())) return message;

		var destination = String.valueOf(accessor.getDestination());
		if (destination.startsWith("/user/")) return message;

		var m = ROOM_TOPIC.matcher(destination);
		var userId = UUID.fromString(accessor.getUser().getName());
		if (!m.matches() || !store.find(m.group(1)).map(r -> r.isMember(userId)).orElse(false)) {
			throw new MessageDeliveryException("FORBIDDEN: cannot subscribe to " + destination);
		}
		return message;
	}
}
