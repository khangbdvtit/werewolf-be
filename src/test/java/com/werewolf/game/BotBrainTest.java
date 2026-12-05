package com.werewolf.game;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.room.Role;
import com.werewolf.room.RoomSettings;
import com.werewolf.room.RoomSettings.Narrator;
import com.werewolf.room.RoomSettings.NarratorMode;
import com.werewolf.room.RoomSettings.RoleDealing;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Ván toàn bot chạy hết luật mà engine không từ chối lệnh nào (GAME_RULES §4.3). */
class BotBrainTest {

	@ParameterizedTest
	@ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
	void allBotGameFollowsTheRulesToTheEnd(long seed) {
		var random = new Random(seed);
		var engine = new GameEngine(Clock.systemUTC(), random);
		var counts = new EnumMap<Role, Integer>(Role.class);
		counts.putAll(java.util.Map.of(Role.WEREWOLF, 2, Role.CURSED_WOLF, 1, Role.SEER, 1, Role.BODYGUARD, 1,
				Role.WITCH, 1, Role.HUNTER, 1, Role.SILENCER, 1, Role.MINION, 1, Role.VILLAGER, 2));
		var seats = IntStream.range(0, 11).mapToObj(i -> new GameEngine.Seat(UUID.randomUUID(), "Bot " + i)).toList();
		var settings = new RoomSettings(20, 45, 180, 60, counts, RoleDealing.PICK, new Narrator(NarratorMode.AUTO, null));
		var out = new Outbox();
		var g = engine.create("ABC123", seats, null, seats.getFirst().id(), settings, out);

		for (int round = 0; round < 500 && g.getPhase() != Phase.ENDED; round++) {
			var version = g.getVersion();
			for (var seat : seats) {
				if (g.getVersion() != version) break; // pha đã đổi giữa chừng: bot nghĩ lại ở pha mới
				var action = BotBrain.decide(g, seat.id(), random);
				if (action == null) continue;
				if (g.getPhase() == Phase.NIGHT && g.player(seat.id()).orElseThrow().getRole() == Role.SEER
						&& g.alive().stream().anyMatch(p -> !p.getId().equals(seat.id())
								&& g.getSeerHistory().stream().noneMatch(c -> c.targetId().equals(p.getId())))) {
					assertThat(g.getSeerHistory()).noneMatch(c -> c.targetId().equals(action.targetId()));
				}
				engine.handle(g, seat.id(), action, out); // lệnh sai luật sẽ ném lỗi và làm hỏng test
			}
			if (g.getVersion() == version) engine.advance(g, out);
		}
		assertThat(g.getPhase()).isEqualTo(Phase.ENDED);
		assertThat(g.getWinner()).isNotNull();
	}
}
