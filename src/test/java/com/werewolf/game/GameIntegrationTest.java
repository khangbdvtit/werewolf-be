package com.werewolf.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werewolf.IntegrationTest;
import com.werewolf.room.Role;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Một ván thật qua REST + service + Redis; quản trò là người để bấm qua pha thay vì chờ timer. */
class GameIntegrationTest extends IntegrationTest {

	@Autowired
	GameService games;

	@Autowired
	GameStore store;

	@Autowired
	ApplicationContext context;

	private final WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient());

	{
		stomp.setMessageConverter(new JacksonJsonMessageConverter());
	}

	@AfterEach
	void stop() {
		stomp.stop();
	}

	private record Table(String code, Session host, List<Session> players) {}

	/** Host làm quản trò + 8 người chơi, chia vai AUTO, bộ thẻ mặc định (2 Sói, Tiên tri, Bảo vệ, Phù thủy, 3 Dân). */
	private Table table() {
		var host = guest("Narrator");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(),
				"{\"name\":\"Ván thử\",\"settings\":{\"roleDealing\":\"AUTO\",\"narrator\":{\"mode\":\"PLAYER\",\"playerId\":\""
						+ host.userId() + "\"}}}"), 201), "$.code");
		var players = new ArrayList<Session>();
		for (int i = 0; i < 8; i++) {
			var p = guest("Player " + i);
			body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), null), 200);
			players.add(p);
		}
		return new Table(code, host, players);
	}

	private void advance(Table t) {
		games.act(t.code(), UUID.fromString(t.host().userId()), new GameAction("ADVANCE_PHASE", null, null, null, null, null, null));
	}

	private GameState state(Table t) {
		return store.find(t.code()).orElseThrow();
	}

	@Test
	void startRules() {
		var t = table();
		var outsider = t.players().getFirst();
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", outsider.accessToken(), null), 403);
		// quản trò tự động → 9 người chơi nhưng chỉ 8 thẻ
		body(call(HttpMethod.PATCH, "/api/v1/rooms/" + t.code() + "/settings", t.host().accessToken(),
				"{\"narrator\":{\"mode\":\"AUTO\"}}"), 200);
		var mismatch = body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 409);
		assertThat(read(mismatch, "$.code").toString()).isEqualTo("ROLE_COUNT_MISMATCH");
		// rời bớt → không đủ 8 người
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/leave", t.players().get(7).accessToken(), null), 204);
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/leave", t.players().get(6).accessToken(), null), 204);
		var few = body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 409);
		assertThat(read(few, "$.code").toString()).isEqualTo("NOT_ENOUGH_PLAYERS");
	}

	@Test
	@SuppressWarnings("unchecked")
	void playersGetPrivateRolesOverStomp() throws Exception {
		var t = table();
		var player = t.players().getFirst();
		var headers = new StompHeaders();
		headers.add("Authorization", "Bearer " + player.accessToken());
		var session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
				new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
		var topic = new LinkedBlockingQueue<Map<String, Object>>();
		var mine = new LinkedBlockingQueue<Map<String, Object>>();
		session.subscribe("/topic/rooms/" + t.code(), handler(topic));
		session.subscribe("/user/queue/events", handler(mine));
		Thread.sleep(300);

		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 202);
		// cả lô sự kiện công khai lúc bắt đầu: đúng thứ tự, seq liên tiếp (giữ chỗ seq một lần cho cả lô)
		var batch = new ArrayList<Map<String, Object>>();
		for (Map<String, Object> m; (m = topic.poll(1, TimeUnit.SECONDS)) != null; ) batch.add(m);
		assertThat(batch).extracting(m -> m.get("type")).startsWith("GAME_STARTED").contains("PHASE_CHANGED");
		var seqs = batch.stream().map(m -> ((Number) m.get("seq")).longValue()).toList();
		for (int i = 1; i < seqs.size(); i++) assertThat(seqs.get(i)).isEqualTo(seqs.get(i - 1) + 1);
		var role = nextOfType(mine, "ROLE_ASSIGNED");
		assertThat(((Map<String, Object>) role.get("payload")).get("role")).isNotNull();

		// snapshot của người chơi không lộ vai người khác
		session.send("/app/rooms/" + t.code() + "/sync", Map.of());
		var snap = (Map<String, Object>) nextOfType(mine, "ROOM_SNAPSHOT").get("payload");
		var game = (Map<String, Object>) snap.get("game");
		assertThat(game.get("phase")).isEqualTo("ROLE_REVEAL");
		assertThat((List<Map<String, Object>>) game.get("players")).allMatch(p -> p.get("revealedRole") == null);
	}

	@Test
	void closingTheTabMidGameCountsAsLeavingAfterTheGracePeriod() throws Exception {
		var tracker = context.getBean("presenceTracker");
		ReflectionTestUtils.setField(tracker, "leaveAfter", Duration.ofMillis(300));
		try {
			var t = table();
			body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 202);
			var player = t.players().getFirst();
			var id = UUID.fromString(player.userId());
			var headers = new StompHeaders();
			headers.add("Authorization", "Bearer " + player.accessToken());
			var session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
					new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
			Thread.sleep(200);
			session.disconnect();
			for (int i = 0; i < 50 && state(t).player(id).orElseThrow().isAlive(); i++) Thread.sleep(100);
			var p = state(t).player(id).orElseThrow();
			assertThat(p.isLeft()).isTrue();
			assertThat(p.isAlive()).isFalse();
			assertThat(p.getRevealedRole()).isNull();
		} finally {
			ReflectionTestUtils.setField(tracker, "leaveAfter", Duration.ofSeconds(10));
		}
	}

	@Test
	void fullGameVillagersVoteOutBothWolves() {
		var t = table();
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 202);
		assertThat(read(body(call(HttpMethod.GET, "/api/v1/rooms/" + t.code(), null, null), 200), "$.status").toString())
				.isEqualTo("IN_GAME");
		var g = state(t);
		assertThat(g.getPlayers()).hasSize(8).noneMatch(p -> p.getId().toString().equals(t.host().userId()));
		var wolves = g.getPlayers().stream().filter(p -> p.getRole() == Role.WEREWOLF).map(GameState.Player::getId).toList();
		assertThat(wolves).hasSize(2);

		// hành động sai bị từ chối; bản trong bộ nhớ bị bỏ và đọc lại từ Redis, ván chạy tiếp bình thường
		var someone = g.getPlayers().getFirst().getId();
		assertThatThrownBy(() -> games.act(t.code(), someone, new GameAction("VOTE", someone, null, null, null, null, null)))
				.hasFieldOrPropertyWithValue("code", "PHASE_MISMATCH");
		assertThat(state(t).getPhase()).isEqualTo(Phase.ROLE_REVEAL);

		for (var wolf : wolves) {
			while (state(t).getPhase() != Phase.DAY_VOTE) advance(t);
			for (var p : state(t).alive()) {
				games.act(t.code(), p.getId(), new GameAction("VOTE", wolves.contains(p.getId()) ? null : wolf, null, null, null, null, null));
			}
			assertThat(state(t).player(wolf).orElseThrow().isAlive()).isFalse();
			advance(t); // VOTE_RESULT → đêm sau hoặc hết ván
		}
		g = state(t);
		assertThat(g.getPhase()).isEqualTo(Phase.ENDED);
		assertThat(g.getWinner()).isEqualTo("VILLAGERS");

		// quản trò đóng ván → phòng về LOBBY
		advance(t);
		assertThat(store.find(t.code())).isEmpty();
		assertThat(read(body(call(HttpMethod.GET, "/api/v1/rooms/" + t.code(), null, null), 200), "$.status").toString())
				.isEqualTo("LOBBY");
	}

	@Test
	void leavingMidGameKillsAndRejoinIsSpectator() {
		var t = table();
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/start", t.host().accessToken(), null), 202);
		advance(t); // → NIGHT
		var leaver = t.players().get(3);
		body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/leave", leaver.accessToken(), null), 204);
		var p = state(t).player(UUID.fromString(leaver.userId())).orElseThrow();
		assertThat(p.isAlive()).isFalse();
		assertThat(p.isLeft()).isTrue();

		var back = body(call(HttpMethod.POST, "/api/v1/rooms/" + t.code() + "/join", leaver.accessToken(), null), 200);
		List<Map<String, Object>> members = read(back, "$.players");
		assertThat(members).filteredOn(m -> m.get("id").equals(leaver.userId())).first()
				.satisfies(m -> assertThat(m.get("isSpectator")).isEqualTo(true));
	}

	private static StompFrameHandler handler(BlockingQueue<Map<String, Object>> queue) {
		return new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return Map.class;
			}

			@Override
			@SuppressWarnings("unchecked")
			public void handleFrame(StompHeaders headers, Object payload) {
				queue.add((Map<String, Object>) payload);
			}
		};
	}

	private static Map<String, Object> nextOfType(BlockingQueue<Map<String, Object>> queue, String type)
			throws InterruptedException {
		long deadline = System.currentTimeMillis() + 5000;
		while (System.currentTimeMillis() < deadline) {
			var m = queue.poll(200, TimeUnit.MILLISECONDS);
			if (m != null && type.equals(m.get("type"))) return m;
		}
		throw new AssertionError("No " + type + " event");
	}
}
