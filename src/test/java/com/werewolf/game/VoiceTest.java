package com.werewolf.game;

import static org.assertj.core.api.Assertions.assertThat;

import com.werewolf.room.Role;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VoiceTest {

	private final GameService svc = new GameService(null, null, null, null, null);
	private final GameState g = new GameState();
	private final UUID wolf = add(Role.WEREWOLF, true), dan = add(Role.VILLAGER, true), dead = add(Role.VILLAGER, false);
	private final UUID spec = UUID.randomUUID();

	private UUID add(Role role, boolean alive) {
		var p = new GameState.Player();
		p.setId(UUID.randomUUID());
		p.setRole(role);
		p.setAlive(alive);
		g.getPlayers().add(p);
		return p.getId();
	}

	private Voice at(Phase phase, UUID who) {
		g.setPhase(phase);
		return svc.voices(g, List.of(spec)).get(who);
	}

	@Test
	void nightOnlyWolvesTalkAndHear() {
		assertThat(at(Phase.NIGHT, wolf)).isEqualTo(new Voice(new Voice.Grant(false, false), new Voice.Grant(true, true)));
		assertThat(at(Phase.NIGHT, dan)).isEqualTo(new Voice(new Voice.Grant(false, false), null));
		assertThat(at(Phase.NIGHT, dead).main()).isEqualTo(new Voice.Grant(false, false));
		assertThat(at(Phase.NIGHT, spec).main()).isEqualTo(new Voice.Grant(false, false));
	}

	@Test
	void daySilencedAndGhostsCanOnlyListen() {
		g.setSilencedToday(dan);
		assertThat(at(Phase.DAY_DISCUSSION, dan).main()).isEqualTo(new Voice.Grant(false, true));
		assertThat(at(Phase.DAY_DISCUSSION, wolf).main()).isEqualTo(new Voice.Grant(true, true));
		assertThat(at(Phase.DAY_DISCUSSION, wolf).wolf()).isEqualTo(new Voice.Grant(false, false));
		assertThat(at(Phase.DAY_DISCUSSION, dead).main()).isEqualTo(new Voice.Grant(false, true));
		assertThat(at(Phase.DAY_DISCUSSION, spec).main()).isEqualTo(new Voice.Grant(false, true));
	}

	@Test
	void endedEveryoneTalksAndWolfRoomClosed() {
		assertThat(at(Phase.ENDED, spec).main()).isEqualTo(new Voice.Grant(true, true));
		assertThat(at(Phase.ENDED, wolf).wolf()).isNull();
	}

	@Test
	void silenceOnlyAffectsDay() {
		g.setSilencedToday(dan);
		assertThat(at(Phase.ROLE_REVEAL, dan).main()).isEqualTo(new Voice.Grant(true, true));
	}
}
