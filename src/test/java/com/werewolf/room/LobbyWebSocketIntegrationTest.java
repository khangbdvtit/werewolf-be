package com.werewolf.room;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.IntegrationTest;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

class LobbyWebSocketIntegrationTest extends IntegrationTest {

	private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());

	{
		client.setMessageConverter(new JacksonJsonMessageConverter());
	}

	@AfterEach
	void stop() {
		client.stop();
	}

	@Test
	@SuppressWarnings("unchecked")
	void memberReceivesLobbyEventsAndSnapshot() throws Exception {
		var host = guest("WS Host");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");

		var session = connect(host.accessToken());
		var topic = subscribe(session, "/topic/rooms/" + code);
		var mine = subscribe(session, "/user/queue/events");

		var guest = guest("WS Guest");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", guest.accessToken(), null), 200);
		var joined = next(topic);
		assertThat(joined.get("type")).isEqualTo("PLAYER_JOINED");
		assertThat(((Map<String, Object>) ((Map<String, Object>) joined.get("payload")).get("player")).get("id"))
				.isEqualTo(guest.userId());
		long joinedSeq = ((Number) joined.get("seq")).longValue();
		assertThat(joinedSeq).isPositive();

		session.send("/app/rooms/" + code + "/sync", Map.of());
		var snapshot = next(mine);
		assertThat(snapshot.get("type")).isEqualTo("ROOM_SNAPSHOT");
		var payload = (Map<String, Object>) snapshot.get("payload");
		assertThat(((Number) payload.get("publicSeq")).longValue()).isEqualTo(joinedSeq);
		assertThat((java.util.List<?>) ((Map<String, Object>) payload.get("room")).get("players")).hasSize(2);

		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/leave", guest.accessToken(), null), 204);
		var left = next(topic);
		assertThat(left.get("type")).isEqualTo("PLAYER_LEFT");
		assertThat(((Map<String, Object>) left.get("payload")).get("playerId")).isEqualTo(guest.userId());

		var errors = subscribe(session, "/user/queue/errors");
		session.send("/app/rooms/" + code + "/chat", Map.of("text", "  chào cả làng  "));
		var chat = next(topic);
		assertThat(chat.get("type")).isEqualTo("CHAT_MESSAGE");
		assertThat(((Map<String, Object>) chat.get("payload")).get("text")).isEqualTo("chào cả làng");
		assertThat(((Map<String, Object>) chat.get("payload")).get("fromId")).isEqualTo(host.userId());

		session.send("/app/rooms/" + code + "/chat", Map.of("text", "x".repeat(201)));
		assertThat(next(errors).get("code")).isEqualTo("VALIDATION_FAILED");
	}

	@Test
	void nonMemberCannotSubscribeToRoomTopic() throws Exception {
		var host = guest("Private Host");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");
		var outsider = guest("Outsider");

		var errors = new LinkedBlockingQueue<String>();
		var session = client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(),
				bearer(outsider.accessToken()), new StompSessionHandlerAdapter() {
					@Override
					public void handleFrame(StompHeaders headers, Object payload) {
						errors.add(String.valueOf(headers.getFirst("message")));
					}

					@Override
					public void handleTransportError(StompSession s, Throwable ex) {
						errors.add("transport: " + ex.getMessage());
					}
				}).get(5, TimeUnit.SECONDS);
		session.subscribe("/topic/rooms/" + code, new MapHandler(new LinkedBlockingQueue<>()));
		assertThat(errors.poll(5, TimeUnit.SECONDS)).isNotNull();
	}

	@Test
	void connectWithoutTokenIsRejected() {
		var future = client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), new StompHeaders(),
				new StompSessionHandlerAdapter() {});
		assertThat(future).failsWithin(5, TimeUnit.SECONDS);
	}

	private StompSession connect(String token) throws Exception {
		return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), bearer(token),
				new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
	}

	private static StompHeaders bearer(String token) {
		var headers = new StompHeaders();
		headers.add("Authorization", "Bearer " + token);
		return headers;
	}

	private static BlockingQueue<Map<String, Object>> subscribe(StompSession session, String destination)
			throws InterruptedException {
		var queue = new LinkedBlockingQueue<Map<String, Object>>();
		session.subscribe(destination, new MapHandler(queue));
		Thread.sleep(200); // SUBSCRIBE không có receipt mặc định; chờ broker đăng ký xong
		return queue;
	}

	private static Map<String, Object> next(BlockingQueue<Map<String, Object>> queue) throws InterruptedException {
		var message = queue.poll(5, TimeUnit.SECONDS);
		assertThat(message).as("expected a STOMP message").isNotNull();
		return message;
	}

	private record MapHandler(BlockingQueue<Map<String, Object>> queue) implements StompFrameHandler {
		@Override
		public Type getPayloadType(StompHeaders headers) {
			return Map.class;
		}

		@Override
		@SuppressWarnings("unchecked")
		public void handleFrame(StompHeaders headers, Object payload) {
			queue.add((Map<String, Object>) payload);
		}
	}
}
