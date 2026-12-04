package com.werewolf.game;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code game:{code}} = JSON GameState (ADR-0003), kèm bản trong bộ nhớ để không đọc + parse Redis mỗi hành động/chat.
 * Redis vẫn là bản bền vững (khôi phục khi restart). Chỉ dùng trong lock của phòng.
 * shortcut: cache trong JVM, chỉ đúng với 1 instance BE; bỏ cache khi scale ngang.
 */
@Component
class GameStore {

	private static final Duration TTL = Duration.ofHours(2);

	private final Map<String, GameState> cache = new ConcurrentHashMap<>();

	private final StringRedisTemplate redis;
	private final JsonMapper json;

	GameStore(StringRedisTemplate redis, JsonMapper json) {
		this.redis = redis;
		this.json = json;
	}

	Optional<GameState> find(String code) {
		var cached = cache.get(code);
		if (cached != null) return Optional.of(cached);
		var loaded = Optional.ofNullable(redis.opsForValue().get(key(code))).map(s -> json.readValue(s, GameState.class));
		loaded.ifPresent(g -> cache.put(code, g));
		return loaded;
	}

	void save(GameState g) {
		redis.opsForValue().set(key(g.getRoomCode()), json.writeValueAsString(g), TTL);
		cache.put(g.getRoomCode(), g);
	}

	void delete(String code) {
		redis.delete(key(code));
		cache.remove(code);
	}

	/** Engine lỗi giữa chừng có thể đã sửa bản trong bộ nhớ: bỏ nó, lần sau đọc lại từ Redis. */
	void evict(String code) {
		cache.remove(code);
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
