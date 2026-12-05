package com.werewolf.room;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class RoomIntegrationTest extends IntegrationTest {

	@Test
	void createLookupAndView() {
		var host = guest("Host A");
		var room = body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201);
		String code = read(room, "$.code");
		assertThat(code).matches("[0-9A-HJKMNP-TV-Z]{6}");
		assertThat(read(room, "$.name").toString()).isEqualTo("Bàn test");
		assertThat(read(room, "$.inviteUrl").toString()).isEqualTo("http://localhost:5173/r/" + code);
		assertThat(read(room, "$.settings.narrator.mode").toString()).isEqualTo("AUTO");
		assertThat(read(room, "$.settings.roleDealing").toString()).isEqualTo("PICK");
		assertThat((Boolean) read(room, "$.players[0].isHost")).isTrue();

		// ô tìm kiếm: mã viết thường hoặc link đều ra phòng, không cần đăng nhập
		var byCode = body(call(HttpMethod.GET, "/api/v1/rooms/lookup?q=" + code.toLowerCase(), null, null), 200);
		assertThat(read(byCode, "$.code").toString()).isEqualTo(code);
		var byLink = body(call(HttpMethod.GET, "/api/v1/rooms/lookup?q=https://x.vn/r/" + code, null, null), 200);
		assertThat(read(byLink, "$.playerCount").toString()).isEqualTo("1");
		body(call(HttpMethod.GET, "/api/v1/rooms/lookup?q=hello", null, null), 400);
		body(call(HttpMethod.GET, "/api/v1/rooms/lookup?q=ZZZZZZ", null, null), 404);

		// người ngoài thấy tóm tắt, thành viên thấy chi tiết
		var anon = body(call(HttpMethod.GET, "/api/v1/rooms/" + code, null, null), 200);
		assertThat(anon).doesNotContain("players");
		var member = body(call(HttpMethod.GET, "/api/v1/rooms/" + code, host.accessToken(), null), 200);
		assertThat(member).contains("players");
		assertThat(read(body(call(HttpMethod.GET, "/api/v1/me/room", host.accessToken(), null), 200), "$.code").toString())
				.isEqualTo(code);
	}

	@Test
	void joinIsIdempotentAndRespectsCapacity() {
		var host = guest("Host B");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(),
				"{\"name\":\"Bàn 8\",\"settings\":{\"maxPlayers\":8}}"), 201), "$.code");
		for (int i = 0; i < 7; i++) {
			var p = guest("Player " + i);
			body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), null), 200);
			body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", p.accessToken(), null), 200);
		}
		var full = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", guest("Late").accessToken(), null), 409);
		assertThat(read(full, "$.code").toString()).isEqualTo("ROOM_FULL");
		var detail = body(call(HttpMethod.GET, "/api/v1/rooms/" + code, host.accessToken(), null), 200);
		assertThat(read(detail, "$.playerCount").toString()).isEqualTo("8");
	}

	@Test
	void hostLeavingTransfersHostAndResetsNarrator() {
		var host = guest("Host C");
		var other = guest("Other C");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", other.accessToken(), null), 200);

		// host chọn chính mình làm quản trò, rồi rời phòng
		body(call(HttpMethod.PATCH, "/api/v1/rooms/" + code + "/settings", host.accessToken(),
				"{\"narrator\":{\"mode\":\"PLAYER\",\"playerId\":\"" + host.userId() + "\"}}"), 200);
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/leave", host.accessToken(), null), 204);

		var detail = body(call(HttpMethod.GET, "/api/v1/rooms/" + code, other.accessToken(), null), 200);
		assertThat(read(detail, "$.hostId").toString()).isEqualTo(other.userId());
		assertThat(read(detail, "$.settings.narrator.mode").toString()).isEqualTo("AUTO");
		body(call(HttpMethod.GET, "/api/v1/me/room", host.accessToken(), null), 204);

		// người cuối rời → phòng đóng
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/leave", other.accessToken(), null), 204);
		body(call(HttpMethod.GET, "/api/v1/rooms/" + code, null, null), 404);
	}

	@Test
	void settingsRulesAndHostOnly() {
		var host = guest("Host D");
		var other = guest("Other D");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", other.accessToken(), null), 200);

		var forbidden = body(call(HttpMethod.PATCH, "/api/v1/rooms/" + code + "/settings", other.accessToken(),
				"{\"voteSeconds\":30}"), 403);
		assertThat(read(forbidden, "$.code").toString()).isEqualTo("FORBIDDEN");

		var outOfRange = body(call(HttpMethod.PATCH, "/api/v1/rooms/" + code + "/settings", host.accessToken(),
				"{\"maxPlayers\":21}"), 400);
		List<String> fields = read(outOfRange, "$.errors[*].field");
		assertThat(fields).containsExactly("maxPlayers");

		body(call(HttpMethod.PATCH, "/api/v1/rooms/" + code + "/settings", host.accessToken(),
				"{\"narrator\":{\"mode\":\"PLAYER\",\"playerId\":\"00000000-0000-0000-0000-000000000000\"}}"), 400);

		var ok = body(call(HttpMethod.PATCH, "/api/v1/rooms/" + code + "/settings", host.accessToken(),
				"{\"voteSeconds\":30,\"roleDealing\":\"AUTO\",\"narrator\":{\"mode\":\"RANDOM\",\"playerId\":\"" + other.userId() + "\"}}"), 200);
		assertThat(read(ok, "$.settings.voteSeconds").toString()).isEqualTo("30");
		assertThat(read(ok, "$.settings.narrator.mode").toString()).isEqualTo("RANDOM");
		assertThat((Object) read(ok, "$.settings.narrator.playerId")).isNull();
		assertThat(read(ok, "$.settings.nightSeconds").toString()).isEqualTo("45");
		assertThat(read(ok, "$.settings.roleDealing").toString()).isEqualTo("AUTO");
	}

	@Test
	void hostKicksAndLocks() {
		var host = guest("Host K");
		var other = guest("Other K");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", other.accessToken(), null), 200);
		var kick = "{\"userId\":\"" + other.userId() + "\"}";

		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/kick", other.accessToken(), "{\"userId\":\"" + host.userId() + "\"}"), 403);
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/kick", host.accessToken(), kick), 204);
		body(call(HttpMethod.GET, "/api/v1/me/room", other.accessToken(), null), 204);
		var again = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", other.accessToken(), null), 403);
		assertThat(read(again, "$.code").toString()).isEqualTo("KICKED");

		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/lock", host.accessToken(), "{\"locked\":true}"), 204);
		assertThat((Boolean) read(body(call(HttpMethod.GET, "/api/v1/rooms/" + code, null, null), 200), "$.locked")).isTrue();
		var locked = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", guest("Late K").accessToken(), null), 403);
		assertThat(read(locked, "$.code").toString()).isEqualTo("ROOM_LOCKED");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/join", host.accessToken(), null), 200); // thành viên vẫn vào lại được
	}

	@Test
	void hostAddsAndRemovesBots() {
		var host = guest("Host Bot");
		String code = read(body(call(HttpMethod.POST, "/api/v1/rooms", host.accessToken(),
				"{\"name\":\"Bàn bot\",\"settings\":{\"maxPlayers\":8}}"), 201), "$.code");
		String detail = null;
		for (int i = 0; i < 7; i++) detail = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/bots", host.accessToken(), null), 200);
		assertThat(read(detail, "$.playerCount").toString()).isEqualTo("8");
		assertThat((Boolean) read(detail, "$.players[1].isBot")).isTrue();
		assertThat(read(detail, "$.players[1].displayName").toString()).isEqualTo("Bot 1");
		var full = body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/bots", host.accessToken(), null), 409);
		assertThat(read(full, "$.code").toString()).isEqualTo("ROOM_FULL");

		String botId = read(detail, "$.players[1].id");
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/kick", host.accessToken(), "{\"userId\":\"" + botId + "\"}"), 204);
		// chủ phòng rời: phòng chỉ còn bot nên đóng
		body(call(HttpMethod.POST, "/api/v1/rooms/" + code + "/leave", host.accessToken(), null), 204);
		body(call(HttpMethod.GET, "/api/v1/rooms/" + code, null, null), 404);
	}

	@Test
	void joiningAnotherRoomLeavesThePreviousLobby() {
		var a = guest("Hopper");
		String first = read(body(call(HttpMethod.POST, "/api/v1/rooms", a.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");
		var b = guest("Owner");
		String second = read(body(call(HttpMethod.POST, "/api/v1/rooms", b.accessToken(), "{\"name\":\"Bàn test\"}"), 201), "$.code");

		body(call(HttpMethod.POST, "/api/v1/rooms/" + second + "/join", a.accessToken(), null), 200);
		body(call(HttpMethod.GET, "/api/v1/rooms/" + first, null, null), 404); // phòng cũ trống nên đã đóng
		assertThat(read(body(call(HttpMethod.GET, "/api/v1/me/room", a.accessToken(), null), 200), "$.code").toString())
				.isEqualTo(second);
	}
}
