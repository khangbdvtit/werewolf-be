package com.werewolf.auth;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Xác thực WebSocket ở frame CONNECT bằng header {@code Authorization: Bearer <jwt>} (docs/api/WEBSOCKET.md).
 * Principal name = userId, nên {@code /user/queue/...} định tuyến theo userId.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class StompAuthInterceptor implements ChannelInterceptor {

	private final JwtDecoder jwtDecoder;

	StompAuthInterceptor(JwtDecoder jwtDecoder) {
		this.jwtDecoder = jwtDecoder;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		var accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null) return message;

		if (StompCommand.CONNECT.equals(accessor.getCommand())) {
			var header = accessor.getFirstNativeHeader("Authorization");
			if (header == null || !header.startsWith("Bearer ")) {
				throw new MessageDeliveryException("UNAUTHENTICATED: missing bearer token");
			}
			try {
				var jwt = jwtDecoder.decode(header.substring(7));
				accessor.setUser(new JwtAuthenticationToken(jwt));
			} catch (JwtException e) {
				throw new MessageDeliveryException("UNAUTHENTICATED: invalid token");
			}
		} else if (accessor.getCommand() != null && accessor.getUser() == null
				&& (StompCommand.SUBSCRIBE.equals(accessor.getCommand()) || StompCommand.SEND.equals(accessor.getCommand()))) {
			throw new MessageDeliveryException("UNAUTHENTICATED");
		}
		return message;
	}
}
