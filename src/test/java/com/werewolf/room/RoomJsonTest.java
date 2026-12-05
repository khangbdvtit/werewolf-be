package com.werewolf.room;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Phòng đã lưu trong Redis từ bản trước phải đọc được sau khi Room có thêm trường mới. */
class RoomJsonTest {

	private final JsonMapper json = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();

	@Test
	void readsARoomSavedBeforeBotsLocksAndKicks() {
		var old = """
				{"code":"ABC123","name":"Bàn cũ","hostId":"00000000-0000-0000-0000-000000000001","status":"LOBBY",
				 "members":[{"userId":"00000000-0000-0000-0000-000000000001","displayName":"Kam",
				   "avatarUrl":"/avatars/default.png","joinedAt":"2026-12-05T00:00:00Z","spectator":false}],
				 "publicSeq":3,"createdAt":"2026-12-05T00:00:00Z"}
				""";
		var room = json.readValue(old, Room.class);
		assertThat(room.getMembers().getFirst().bot()).isFalse();
		assertThat(room.isLocked()).isFalse();
		assertThat(room.getKicked()).isEmpty();
		assertThat(room.hasHumans()).isTrue();
	}
}
