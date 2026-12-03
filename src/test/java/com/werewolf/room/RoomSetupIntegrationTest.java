package com.werewolf.room;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** Sprint 2: tên/mật khẩu phòng, số lượng vai, khán giả, ảnh mặc định. */
class RoomSetupIntegrationTest extends IntegrationTest {

	@Autowired
	RoomStore store;

	@Test
	void nameIsRequiredAndDefaultsApply() {
		var host = guest("Setup Host");
		body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{}"), 400);
		body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"   \"}"), 400);

		var room = body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Đêm trăng\"}"), 201);
		assertThat(read(room, "$.settings.nightSeconds").toString()).isEqualTo("45");
		assertThat(read(room, "$.settings.discussionSeconds").toString()).isEqualTo("180");
		assertThat(read(room, "$.settings.voteSeconds").toString()).isEqualTo("60");
		assertThat(read(room, "$.settings.roleCounts.WEREWOLF").toString()).isEqualTo("2");
		assertThat(read(room, "$.settings.roleCounts.SILENCER").toString()).isEqualTo("0");
		assertThat((Boolean) read(room, "$.hasPassword")).isFalse();
		assertThat(read(room, "$.players[0].avatarUrl").toString()).isEqualTo("/avatars/default.png");
	}

	@Test
	void passwordProtectedJoin() {
		var host = guest("Pw Host");
		var room = body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(),
				"{\"name\":\"Kín\",\"password\":\"soi123\"}"), 201);
		String code = read(room, "$.code");
		assertThat(room).doesNotContain("soi123").doesNotContain("passwordHash");
		assertThat((Boolean) read(body(call(HttpMethod.GET, "/api/v1/rooms/" + code, null, null), 200), "$.hasPassword"))
				.isTrue();

		var p = guest("Pw Guest");
		var wrong = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), "{\"password\":\"nope\"}"), 403);
		assertThat(read(wrong, "$.code").toString()).isEqualTo("WRONG_PASSWORD");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), null), 403);
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), "{\"password\":\"soi123\"}"), 200);
		// đã là thành viên: không cần mật khẩu nữa
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), null), 200);

		// 5 lần sai → bị khoá kể cả khi nhập đúng
		var q = guest("Pw Spammer");
		for (int i = 0; i < 5; i++) {
			body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", q.accessToken(), "{\"password\":\"x\"}"), 403);
		}
		var locked = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", q.accessToken(), "{\"password\":\"soi123\"}"), 429);
		assertThat(read(locked, "$.code").toString()).isEqualTo("RATE_LIMITED");
	}

	@Test
	void roleCountRules() {
		var host = guest("Roles Host");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Vai\"}"), 201), "$.code");
		var url = "/api/v1/rooms/" + code + "/settings";

		// vai độc nhất tối đa 1
		body(call(HttpMethod.PATCH, url, host.accessToken(), "{\"roleCounts\":{\"WEREWOLF\":2,\"SEER\":2,\"VILLAGER\":5}}"), 400);
		// thiếu Dân
		body(call(HttpMethod.PATCH, url, host.accessToken(), "{\"roleCounts\":{\"WEREWOLF\":2,\"SEER\":1}}"), 400);
		// Sói nguyền tối đa 1; không còn luật "ít hơn một nửa"
		body(call(HttpMethod.PATCH, url, host.accessToken(), "{\"roleCounts\":{\"WEREWOLF\":1,\"CURSED_WOLF\":2,\"VILLAGER\":1}}"), 400);
		body(call(HttpMethod.PATCH, url, host.accessToken(),
				"{\"roleCounts\":{\"WEREWOLF\":4,\"CURSED_WOLF\":1,\"VILLAGER\":1}}"), 200);
		// tổng vượt maxPlayers (12)
		body(call(HttpMethod.PATCH, url, host.accessToken(), "{\"roleCounts\":{\"WEREWOLF\":3,\"VILLAGER\":10}}"), 400);

		var ok = body(call(HttpMethod.PATCH, url, host.accessToken(),
				"{\"roleCounts\":{\"WEREWOLF\":2,\"CURSED_WOLF\":1,\"SILENCER\":1,\"HUNTER\":1,\"VILLAGER\":5}}"), 200);
		assertThat(read(ok, "$.settings.roleCounts.CURSED_WOLF").toString()).isEqualTo("1");
		assertThat(read(ok, "$.settings.roleCounts.SEER").toString()).isEqualTo("0");
		// giảm maxPlayers xuống dưới tổng số thẻ (10) → lỗi
		body(call(HttpMethod.PATCH, url, host.accessToken(), "{\"maxPlayers\":8}"), 400);
	}

	@Test
	void joiningDuringGameMakesSpectator() {
		var host = guest("Spec Host");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Đang chơi\"}"), 201), "$.code");
		// chưa có game engine: giả lập phòng đang chơi
		var room = store.find(code).orElseThrow();
		room.setStatus(Room.Status.IN_GAME);
		store.save(room);

		var late = guest("Late Viewer");
		var detail = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", late.accessToken(), null), 200);
		assertThat((Boolean) read(detail, "$.players[1].isSpectator")).isTrue();
		assertThat(read(detail, "$.playerCount").toString()).isEqualTo("1");
	}
}
