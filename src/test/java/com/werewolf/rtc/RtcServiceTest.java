package com.werewolf.rtc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jwt.SignedJWT;
import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import com.werewolf.game.GameService;
import com.werewolf.game.Voice;
import com.werewolf.room.RoomService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RtcServiceTest {

	private final UUID user = UUID.randomUUID();
	private final GameService games = mock(GameService.class);
	private final RoomService rooms = mock(RoomService.class);

	private RtcService svc(String url) {
		return new RtcService(new AppProperties("http://fe", "img", null, null, null,
				new AppProperties.Livekit(url, "key", "secret-secret-secret-secret-secret-12")), games, rooms);
	}

	@Test
	void httpUrlFromWs() {
		assertThat(RtcService.httpUrl("wss://x.livekit.cloud")).isEqualTo("https://x.livekit.cloud");
		assertThat(RtcService.httpUrl("ws://localhost:7880")).isEqualTo("http://localhost:7880");
	}

	@Test
	void silencedPlayerGetsTokenWithoutPublishAndNoWolfRoom() throws Exception {
		when(rooms.exists("ABC234")).thenReturn(true);
		when(rooms.isMember("ABC234", user)).thenReturn(true);
		when(games.voices("ABC234")).thenReturn(Map.of(user, new Voice(new Voice.Grant(false, true), null)));
		var t = svc("wss://x.livekit.cloud").token("ABC234", user);
		assertThat(t.canPublish()).isFalse();
		assertThat(t.wolfRoom()).isNull();
		var video = (Map<?, ?>) SignedJWT.parse(t.room().token()).getJWTClaimsSet().getClaim("video");
		assertThat(video.get("canPublish")).isEqualTo(false);
		assertThat(video.get("room")).isEqualTo("room-ABC234");
	}

	@Test
	void unconfiguredIs503() {
		assertThatThrownBy(() -> svc("").token("ABC234", user)).isInstanceOf(ApiException.class);
	}

	@Test
	void muteServerMutesEveryLiveTrackOfThatMember() throws Exception {
		var target = UUID.randomUUID();
		var calls = new CopyOnWriteArrayList<String>();
		var lk = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		lk.createContext("/twirp/livekit.RoomService/", ex -> {
			var method = ex.getRequestURI().getPath().replaceFirst(".*/", "");
			calls.add(method + " " + new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			var body = method.equals("GetParticipant")
					? "{\"identity\":\"" + target + "\",\"tracks\":[{\"sid\":\"TR_mic\",\"muted\":false},{\"sid\":\"TR_old\",\"muted\":true}]}"
					: "{}";
			var bytes = body.getBytes(StandardCharsets.UTF_8);
			ex.getResponseHeaders().add("Content-Type", "application/json");
			ex.sendResponseHeaders(200, bytes.length);
			ex.getResponseBody().write(bytes);
			ex.close();
		});
		lk.start();
		try {
			svc("ws://127.0.0.1:" + lk.getAddress().getPort()).mute("ABC234", user, target);
		} finally {
			lk.stop(0);
		}
		assertThat(calls).hasSize(2);
		assertThat(calls.get(0)).startsWith("GetParticipant").contains("room-ABC234").contains(target.toString());
		assertThat(calls.get(1)).startsWith("MutePublishedTrack").contains("TR_mic").contains("\"muted\":true");
	}

	@Test
	void muteChecksTheRoomBeforeCallingLiveKit() {
		var target = UUID.randomUUID();
		doThrow(ApiException.forbidden("Only the host can mute members")).when(rooms).checkCanMute("ABC234", user, target);
		assertThatThrownBy(() -> svc("ws://127.0.0.1:1").mute("ABC234", user, target))
				.isInstanceOf(ApiException.class).hasMessageContaining("host");
	}

	@Test
	void muteUnconfiguredIs503() {
		assertThatThrownBy(() -> svc("").mute("ABC234", user, UUID.randomUUID()))
				.isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("RTC_UNAVAILABLE"));
	}
}
