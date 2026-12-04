package com.werewolf.room;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lưu phòng trong Redis (ADR-0003): {@code room:{code}} = JSON Room, {@code user:{id}:room} = code.
 * Phòng không hoạt động {@link #TTL} thì tự hết hạn.
 */
@Component
class RoomStore {

	static final Duration TTL = Duration.ofHours(2);
	/** Dài hơn mọi ván: không cần gia hạn mỗi lần ghi phòng; liên kết trỏ tới phòng đã hết hạn bị bỏ qua khi đọc. */
	private static final Duration LINK_TTL = Duration.ofHours(24);

	private final StringRedisTemplate redis;
	private final JsonMapper json;

	RoomStore(StringRedisTemplate redis, JsonMapper json) {
		this.redis = redis;
		this.json = json;
	}

	Optional<Room> find(String code) {
		return Optional.ofNullable(redis.opsForValue().get(roomKey(code))).map(s -> json.readValue(s, Room.class));
	}

	/** Chỉ ghi nếu mã chưa có ai dùng (tạo phòng mới). */
	boolean createIfAbsent(Room room) {
		return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(roomKey(room.getCode()), json.writeValueAsString(room), TTL));
	}

	void save(Room room) {
		redis.opsForValue().set(roomKey(room.getCode()), json.writeValueAsString(room), TTL);
	}

	/** Liên kết user → phòng; chỉ ghi khi vào phòng (tạo hoặc join). */
	void link(UUID userId, String code) {
		redis.opsForValue().set(userKey(userId), code, LINK_TTL);
	}

	void delete(String code) {
		redis.delete(roomKey(code));
	}

	Optional<String> roomOf(UUID userId) {
		return Optional.ofNullable(redis.opsForValue().get(userKey(userId)));
	}

	void clearRoomOf(UUID userId, String code) {
		// chỉ xoá nếu vẫn trỏ tới phòng này (user có thể đã sang phòng khác)
		if (code.equals(redis.opsForValue().get(userKey(userId)))) redis.delete(userKey(userId));
	}

	long passwordFailures(String code, UUID userId) {
		var n = redis.opsForValue().get(failKey(code, userId));
		return n == null ? 0 : Long.parseLong(n);
	}

	void recordPasswordFailure(String code, UUID userId) {
		var key = failKey(code, userId);
		if (Long.valueOf(1).equals(redis.opsForValue().increment(key))) redis.expire(key, Duration.ofSeconds(30));
	}

	private static String failKey(String code, UUID userId) {
		return "pwfail:" + code + ":" + userId;
	}

	private static String roomKey(String code) {
		return "room:" + code;
	}

	private static String userKey(UUID userId) {
		return "user:" + userId + ":room";
	}
}
