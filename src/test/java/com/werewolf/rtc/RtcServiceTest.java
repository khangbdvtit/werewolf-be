package com.werewolf.rtc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jwt.SignedJWT;
import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import com.werewolf.game.GameService;
import com.werewolf.game.Voice;
import com.werewolf.room.RoomService;
import java.util.Map;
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
}
