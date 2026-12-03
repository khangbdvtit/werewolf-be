package com.werewolf.room;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RoomCodeTest {

	@Test
	void generatesSixCharsFromAlphabet() {
		for (int i = 0; i < 1000; i++) {
			var code = RoomCode.generate();
			assertThat(code).hasSize(6);
			assertThat(RoomCode.normalize(code)).contains(code);
		}
	}

	@Test
	void normalizesHumanInput() {
		assertThat(RoomCode.normalize("k7q2mx")).contains("K7Q2MX");
		assertThat(RoomCode.normalize(" K7Q-2MX ")).contains("K7Q2MX");
		assertThat(RoomCode.normalize("o1lI23")).contains("011123");
		assertThat(RoomCode.normalize("K7Q2M")).isEmpty();
		assertThat(RoomCode.normalize("K7Q2MU")).isEmpty(); // U không có trong bảng chữ
	}

	@Test
	void extractsCodeFromLinksOrPlainCode() {
		assertThat(RoomCode.fromUserInput("K7Q2MX")).contains("K7Q2MX");
		assertThat(RoomCode.fromUserInput("https://ma-soi.vn/r/k7q2mx")).contains("K7Q2MX");
		assertThat(RoomCode.fromUserInput("http://localhost:5173/r/K7Q2MX/play")).contains("K7Q2MX");
		assertThat(RoomCode.fromUserInput("ma-soi.vn/r/K7Q2MX")).contains("K7Q2MX");
		assertThat(RoomCode.fromUserInput("https://ma-soi.vn/join?room=K7Q2MX&x=1")).contains("K7Q2MX");
		assertThat(RoomCode.fromUserInput("https://ma-soi.vn/about")).isEmpty();
		assertThat(RoomCode.fromUserInput("  ")).isEmpty();
	}
}
