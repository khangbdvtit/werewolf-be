package com.werewolf.game;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** {@code game:{code}} = JSON GameState (ADR-0003). */
@Component
class GameStore {

	private static final Duration TTL = Duration.ofHours(2);

	private final StringRedisTemplate redis;
	private final JsonMapper json;

	GameStore(StringRedisTemplate redis, JsonMapper json) {
		this.redis = redis;
		this.json = json;
	}

	Optional<GameState> find(String code) {
		return Optional.ofNullable(redis.opsForValue().get(key(code))).map(s -> json.readValue(s, GameState.class));
	}

	void save(GameState g) {
		redis.opsForValue().set(key(g.getRoomCode()), json.writeValueAsString(g), TTL);
	}

	void delete(String code) {
		redis.delete(key(code));
	}

	/** shortcut: KEYS quét toàn bộ, chỉ ổn khi ít phòng; đổi sang SCAN hoặc set riêng khi nhiều phòng. */
	Set<String> allCodes() {
		var keys = redis.keys("game:*");
		return keys == null ? Set.of() : keys.stream().map(k -> k.substring(5)).collect(Collectors.toSet());
	}

	private static String key(String code) {
		return "game:" + code;
	}
}
