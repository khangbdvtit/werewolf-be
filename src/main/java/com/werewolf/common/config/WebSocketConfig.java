package com.werewolf.common.config;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/** STOMP over WebSocket, hợp đồng ở docs/api/WEBSOCKET.md. */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

	private final AppProperties props;
	private final List<ChannelInterceptor> inboundInterceptors; // auth + quyền subscribe, sắp theo @Order

	public WebSocketConfig(AppProperties props, List<ChannelInterceptor> inboundInterceptors) {
		this.props = props;
		this.inboundInterceptors = inboundInterceptors;
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		List<String> origins = props.corsOrigins() == null ? List.of() : props.corsOrigins();
		registry.addEndpoint("/ws").setAllowedOrigins(origins.toArray(String[]::new));
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(inboundInterceptors.toArray(ChannelInterceptor[]::new));
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		var heartbeat = new ThreadPoolTaskScheduler();
		heartbeat.setPoolSize(1);
		heartbeat.setThreadNamePrefix("ws-heartbeat-");
		heartbeat.initialize();

		// shortcut: simple in-memory broker chỉ đúng với 1 instance; đổi sang broker relay khi scale ngang (ADR-0004)
		registry.enableSimpleBroker("/topic", "/queue")
				.setHeartbeatValue(new long[] {10_000, 10_000})
				.setTaskScheduler(heartbeat);
		registry.setApplicationDestinationPrefixes("/app");
		registry.setUserDestinationPrefix("/user");
		registry.setPreservePublishOrder(true); // seq trên /topic phải tới client đúng thứ tự, nếu không FE tưởng hổng seq
	}
}
