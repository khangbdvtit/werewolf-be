package com.werewolf.rtc;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import com.werewolf.game.GameService;
import com.werewolf.game.Voice;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Cấp token LiveKit và áp quyền theo pha qua server API (Twirp JSON, không cần SDK). Quyền do game tính
 * ({@link Voice}); ở đây chỉ gửi phần thay đổi so với lần trước.
 */
@Service
public class RtcService {

	private static final Logger log = LoggerFactory.getLogger(RtcService.class);
	private static final long TOKEN_TTL_SECONDS = 6 * 3600;

	public record Room(String roomName, String token) {}

	public record RtcToken(String url, String identity, boolean canPublish, Room room, Room wolfRoom) {}

	private final AppProperties.Livekit cfg;
	private final GameService games;
	private final com.werewolf.room.RoomService rooms;
	private final RestClient http;
	// shortcut: trạng thái đã áp nằm trong JVM (1 instance BE); mất khi restart thì lần đổi pha sau gửi lại đủ
	private final Map<String, Map<UUID, Voice>> applied = new ConcurrentHashMap<>();
	// một luồng: các lần đổi quyền của cùng phòng không chạy chồng nhau, và không giữ lock phòng khi gọi mạng
	private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());

	RtcService(AppProperties props, GameService games, com.werewolf.room.RoomService rooms) {
		this.cfg = props.livekit();
		this.games = games;
		this.rooms = rooms;
		this.http = RestClient.builder().baseUrl(httpUrl(cfg.url())).build();
	}

	boolean configured() {
		return notBlank(cfg.url()) && notBlank(cfg.apiKey()) && notBlank(cfg.apiSecret());
	}

	RtcToken token(String code, UUID userId) {
		if (!configured()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RTC_UNAVAILABLE", "LiveKit is not configured");
		if (!rooms.exists(code)) throw ApiException.notFound("ROOM_NOT_FOUND", "Room " + code + " not found");
		if (!rooms.isMember(code, userId)) throw ApiException.forbidden("You are not in this room");
		// Không có ván (lobby) → ai trong phòng cũng nói + nghe kênh chung
		var voice = games.voices(code).get(userId);
		var main = voice != null && voice.main() != null ? voice.main() : new Voice.Grant(true, true);
		var wolf = voice == null ? null : voice.wolf();
		var roomName = "room-" + code;
		return new RtcToken(cfg.url(), userId.toString(), main.pub(),
				new Room(roomName, join(roomName, userId, main)),
				wolf == null ? null : new Room(roomName + "-wolves", join(roomName + "-wolves", userId, wolf)));
	}

	/** Chủ phòng tắt mic (server mute) mọi track của người đó ở kênh chung; họ tự bật lại được. */
	void mute(String code, UUID hostId, UUID targetId) {
		if (!configured()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RTC_UNAVAILABLE", "LiveKit is not configured");
		rooms.checkCanMute(code, hostId, targetId);
		var room = "room-" + code;
		var identity = targetId.toString();
		try {
			var info = call("GetParticipant", Map.of("room", room, "identity", identity), room);
			if (info == null || !(info.get("tracks") instanceof List<?> tracks)) return; // chưa vào voice: không có gì để tắt
			for (var t : tracks) {
				if (t instanceof Map<?, ?> track && track.get("sid") instanceof String sid && !Boolean.TRUE.equals(track.get("muted")))
					call("MutePublishedTrack", Map.of("room", room, "identity", identity, "track_sid", sid, "muted", true), room);
			}
		} catch (RuntimeException e) {
			log.warn("LiveKit mute failed for {} in {}: {}", targetId, code, e.getMessage());
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RTC_UNAVAILABLE", "Could not reach LiveKit");
		}
	}

	@EventListener
	void onVoiceChanged(Voice.Changed e) {
		if (!configured()) return;
		if (e.voices().isEmpty()) {
			applied.remove(e.code());
			return;
		}
		worker.execute(() -> apply(e.code(), e.voices()));
	}

	/** Khoá kênh chung trước, rồi mới mở kênh Sói (infra/README §2), nên làm hai lượt. */
	private void apply(String code, Map<UUID, Voice> next) {
		var prev = applied.getOrDefault(code, Map.of());
		for (var wolf : List.of(false, true)) {
			for (var en : next.entrySet()) {
				var old = prev.get(en.getKey());
				var now = en.getValue();
				var was = old == null ? null : wolf ? old.wolf() : old.main();
				var will = wolf ? now.wolf() : now.main();
				if (old != null && java.util.Objects.equals(was, will)) continue;
				var room = "room-" + code + (wolf ? "-wolves" : "");
				try {
					if (will == null) {
						if (was != null || now.main() == null) call("RemoveParticipant", Map.of("room", room, "identity", en.getKey().toString()), room);
					} else {
						call("UpdateParticipant", Map.of("room", room, "identity", en.getKey().toString(), "permission", Map.of(
								"canSubscribe", will.sub(), "canPublish", will.pub(), "canPublishData", false,
								"canPublishSources", List.of("MICROPHONE"))), room);
					}
				} catch (RuntimeException ex) {
					log.warn("LiveKit {} failed for {} in {}: {}", wolf ? "wolf" : "main", en.getKey(), code, ex.getMessage());
				}
			}
		}
		applied.put(code, next);
	}

	/** Trả JSON trả về, hoặc null khi LiveKit báo 404. */
	private Map<?, ?> call(String method, Map<String, Object> body, String room) {
		try {
			return http.post().uri("/twirp/livekit.RoomService/" + method)
					.header("Authorization", "Bearer " + sign(admin(room)))
					.contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(body).retrieve().body(Map.class);
		} catch (RestClientResponseException e) {
			// 404 = người đó chưa/không còn kết nối vào room: bình thường
			if (e.getStatusCode().value() != 404) throw e;
			return null;
		}
	}

	private String join(String room, UUID userId, Voice.Grant g) {
		return sign(new JWTClaimsSet.Builder().issuer(cfg.apiKey()).subject(userId.toString())
				.notBeforeTime(Date.from(Instant.now().minusSeconds(10)))
				.expirationTime(Date.from(Instant.now().plusSeconds(TOKEN_TTL_SECONDS)))
				.claim("video", Map.of("room", room, "roomJoin", true, "canSubscribe", g.sub(), "canPublish", g.pub(),
						"canPublishData", false, "canPublishSources", List.of("microphone")))
				.build());
	}

	private JWTClaimsSet admin(String room) {
		return new JWTClaimsSet.Builder().issuer(cfg.apiKey()).expirationTime(Date.from(Instant.now().plusSeconds(60)))
				.claim("video", Map.of("roomAdmin", true, "room", room)).build();
	}

	private String sign(JWTClaimsSet claims) {
		try {
			var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
			jwt.sign(new MACSigner(cfg.apiSecret().getBytes(StandardCharsets.UTF_8)));
			return jwt.serialize();
		} catch (com.nimbusds.jose.JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	/** wss://x.livekit.cloud → https://x.livekit.cloud; ws://localhost:7880 → http://localhost:7880. */
	static String httpUrl(String url) {
		return url == null ? "" : url.replaceFirst("^ws", "http");
	}

	private static boolean notBlank(String s) {
		return s != null && !s.isBlank();
	}
}
