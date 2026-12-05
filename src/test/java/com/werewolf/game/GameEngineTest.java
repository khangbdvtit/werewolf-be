package com.werewolf.game;

import static com.werewolf.room.Role.BODYGUARD;
import static com.werewolf.room.Role.CURSED_WOLF;
import static com.werewolf.room.Role.HUNTER;
import static com.werewolf.room.Role.MINION;
import static com.werewolf.room.Role.SEER;
import static com.werewolf.room.Role.SILENCER;
import static com.werewolf.room.Role.VILLAGER;
import static com.werewolf.room.Role.WEREWOLF;
import static com.werewolf.room.Role.WITCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werewolf.common.error.ApiException;
import com.werewolf.room.Role;
import com.werewolf.room.RoomSettings;
import com.werewolf.room.RoomSettings.Narrator;
import com.werewolf.room.RoomSettings.NarratorMode;
import com.werewolf.room.RoomSettings.RoleDealing;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Luật ở docs/GAME_RULES.md, kiểm bằng engine thuần (không Spring/Redis). */
class GameEngineTest {

	private final GameEngine engine = new GameEngine(Clock.fixed(Instant.parse("2026-12-04T00:00:00Z"), ZoneOffset.UTC), new Random(1));
	private final UUID narrator = UUID.randomUUID();

	// p0..p7, vai cố định theo thứ tự
	private static final Role[] ROLES = {WEREWOLF, CURSED_WOLF, SEER, BODYGUARD, WITCH, HUNTER, SILENCER, VILLAGER};

	private List<UUID> ids;
	private Outbox out;

	private GameState newGame(RoleDealing dealing, Role... roles) {
		ids = IntStream.range(0, roles.length).mapToObj(i -> UUID.randomUUID()).toList();
		var counts = new EnumMap<Role, Integer>(Role.class);
		for (var r : roles) counts.merge(r, 1, Integer::sum);
		var settings = new RoomSettings(20, 45, 180, 60, counts, dealing, new Narrator(NarratorMode.PLAYER, narrator));
		var seats = ids.stream().map(id -> new GameEngine.Seat(id, "P" + ids.indexOf(id))).toList();
		out = new Outbox();
		var g = engine.create("ABC123", seats, narrator, ids.getFirst(), settings, out);
		if (dealing == RoleDealing.AUTO) {
			for (int i = 0; i < roles.length; i++) g.getPlayers().get(i).setRole(roles[i]);
		}
		return g;
	}

	private UUID p(int i) {
		return ids.get(i);
	}

	private void act(GameState g, int actor, String type, UUID target) {
		engine.handle(g, p(actor), new GameAction(type, target, null, null, null, null, null), out);
	}

	private void witch(GameState g, boolean heal, UUID poison) {
		engine.handle(g, p(4), new GameAction("WITCH_ACTION", null, null, heal, poison, null, null), out);
	}

	private void advance(GameState g) {
		engine.handle(g, narrator, new GameAction("ADVANCE_PHASE", null, null, null, null, null, null), out);
	}

	private List<Outbox.Out> events(String type) {
		return out.items.stream().filter(o -> o.type().equals(type)).toList();
	}

	/** Tới đêm 1 với vai cố định. */
	private GameState night(Role... roles) {
		var g = newGame(RoleDealing.AUTO, roles.length == 0 ? ROLES : roles);
		advance(g); // ROLE_REVEAL → NIGHT
		assertThat(g.getPhase()).isEqualTo(Phase.NIGHT);
		assertThat(g.getDay()).isEqualTo(1);
		return g;
	}

	@Test
	void reactionsFollowRoomChatRights() {
		var g = night();
		// ban đêm không ai thả emoji được (kể cả Sói), để không lộ ai đang thức
		assertThatThrownBy(() -> engine.react(g, p(0), "🐺", false, out)).hasFieldOrPropertyWithValue("code", "CHAT_NOT_ALLOWED");
		advance(g);
		witch(g, false, null);
		advance(g); // → DAY_DISCUSSION
		engine.react(g, p(3), "👍", false, out);
		assertThat(events("REACTION")).singleElement().extracting(Outbox.Out::payload)
				.isEqualTo(new GameEngine.Reaction(p(3), "👍"));
		assertThatThrownBy(() -> engine.react(g, UUID.randomUUID(), "👍", true, out))
				.hasFieldOrPropertyWithValue("code", "CHAT_NOT_ALLOWED"); // khán giả
	}

	@Test
	void changingNarratorMidGameHandsOverAdvancePhase() {
		var g = night();
		engine.changeNarrator(g, null, out);
		assertThat(g.getNarratorId()).isNull();
		assertThat(events("NARRATOR_CHANGED")).singleElement().extracting(Outbox.Out::payload)
				.isEqualTo(new GameEngine.NarratorChanged(null, narrator));
		assertThatThrownBy(() -> advance(g)).hasFieldOrPropertyWithValue("code", "NOT_NARRATOR");

		var next = UUID.randomUUID();
		engine.changeNarrator(g, next, out);
		engine.handle(g, next, new GameAction("ADVANCE_PHASE", null, null, null, null, null, null), out);
		assertThat(g.getPhase()).isEqualTo(Phase.NIGHT_WITCH);
	}

	@Test
	void bodyguardSavesBittenPlayerAndSeerSeesWolf() {
		var g = night();
		act(g, 0, "NIGHT_TARGET", p(7));
		act(g, 1, "NIGHT_TARGET", p(7));
		act(g, 3, "NIGHT_TARGET", p(7)); // Bảo vệ
		act(g, 2, "NIGHT_TARGET", p(1)); // Tiên tri soi Sói nguyền
		act(g, 6, "NIGHT_TARGET", null); // Pháp sư bỏ lượt
		// đủ người hành động → sang bước Phù thủy
		assertThat(g.getPhase()).isEqualTo(Phase.NIGHT_WITCH);
		assertThat(g.getBitten()).isEqualTo(p(7));
		witch(g, false, null);

		assertThat(g.getPhase()).isEqualTo(Phase.DAY_ANNOUNCE);
		assertThat(g.player(p(7)).orElseThrow().isAlive()).isTrue();
		var seer = (GameState.SeerCheck) events("SEER_RESULT").getFirst().payload();
		assertThat(seer.isWerewolf()).isTrue();
		var result = (GameEngine.NightResult) events("NIGHT_RESULT").getFirst().payload();
		assertThat(result.deaths()).isEmpty();
	}

	@Test
	void witchHealAndPoisonInSameNight() {
		var g = night();
		act(g, 0, "NIGHT_TARGET", p(7));
		advance(g); // hết giờ đêm
		witch(g, true, p(0)); // cứu người bị cắn, độc Sói
		assertThat(g.player(p(7)).orElseThrow().isAlive()).isTrue();
		assertThat(g.player(p(0)).orElseThrow().isAlive()).isFalse();
		assertThat(g.isHealUsed()).isTrue();
		assertThat(g.isPoisonUsed()).isTrue();
		assertThat(g.player(p(0)).orElseThrow().getRevealedRole()).isNull(); // vai giữ kín tới hết ván
	}

	@Test
	void witchMayHealHerselfAndLosesPotionEvenIfGuarded() {
		var g = night();
		act(g, 0, "NIGHT_TARGET", p(4));
		act(g, 3, "NIGHT_TARGET", p(4)); // Bảo vệ cũng che Phù thủy
		advance(g);
		witch(g, true, null);
		assertThat(g.player(p(4)).orElseThrow().isAlive()).isTrue();
		assertThat(g.isHealUsed()).isTrue();
	}

	@Test
	void curseConvertsVictimAndSeerSeesNewWolf() {
		var g = night();
		engine.handle(g, p(1), new GameAction("CURSE", null, true, null, null, null, null), out);
		act(g, 0, "NIGHT_TARGET", p(5)); // cắn Thợ săn
		act(g, 1, "NIGHT_TARGET", p(5));
		act(g, 2, "NIGHT_TARGET", p(5)); // Tiên tri soi đúng người đó
		advance(g);
		witch(g, false, null);

		var hunter = g.player(p(5)).orElseThrow();
		assertThat(hunter.isAlive()).isTrue();
		assertThat(hunter.getRole()).isEqualTo(WEREWOLF); // mất khả năng bắn
		assertThat(g.isCurseUsed()).isTrue();
		assertThat(((GameState.SeerCheck) events("SEER_RESULT").getFirst().payload()).isWerewolf()).isTrue();
		var newTeam = events("ROLE_ASSIGNED").stream().filter(o -> o.users().contains(p(5))).toList().getLast();
		assertThat(((GameEngine.RoleAssigned) newTeam.payload()).teammates()).contains(p(0), p(1));
	}

	@Test
	void curseIsNotUsedWhenVictimIsSaved() {
		var g = night();
		engine.handle(g, p(1), new GameAction("CURSE", null, true, null, null, null, null), out);
		act(g, 0, "NIGHT_TARGET", p(7));
		act(g, 3, "NIGHT_TARGET", p(7));
		advance(g);
		witch(g, false, null);
		assertThat(g.isCurseUsed()).isFalse();
		assertThat(g.player(p(7)).orElseThrow().getRole()).isEqualTo(VILLAGER);
	}

	@Test
	void wolfTieBitesWhoReachedTheTopCountFirst() {
		var g = night();
		act(g, 0, "NIGHT_TARGET", p(6));
		act(g, 1, "NIGHT_TARGET", p(7));
		advance(g);
		assertThat(g.getBitten()).isEqualTo(p(6));
	}

	/** 4 Sói (p0–p3), mục tiêu A = p4, B = p5, C = p6; Tiên tri p9 chưa chọn nên đêm chỉ hết khi hết giờ. */
	private GameState fourWolves() {
		return night(WEREWOLF, WEREWOLF, WEREWOLF, WEREWOLF, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER, SEER);
	}

	@Test
	void wolfTieAReachedTwoBeforeB() {
		var g = fourWolves();
		act(g, 0, "NIGHT_TARGET", p(4));
		act(g, 1, "NIGHT_TARGET", p(4)); // A: 2
		act(g, 2, "NIGHT_TARGET", p(5));
		act(g, 3, "NIGHT_TARGET", p(5)); // B: 2
		advance(g); // hết giờ
		assertThat(g.getBitten()).isEqualTo(p(4));
	}

	@Test
	void wolfTieAfterADropsAndCReachesTwoBitesB() {
		var g = fourWolves();
		act(g, 0, "NIGHT_TARGET", p(4));
		act(g, 1, "NIGHT_TARGET", p(4)); // A: 2
		act(g, 2, "NIGHT_TARGET", p(5));
		act(g, 3, "NIGHT_TARGET", p(5)); // B: 2
		act(g, 0, "NIGHT_TARGET", p(6));
		act(g, 1, "NIGHT_TARGET", p(6)); // bỏ A, C: 2 (sau B)
		advance(g);
		assertThat(g.getBitten()).isEqualTo(p(5));
	}

	@Test
	void wolfDroppingBackKeepsWhenItFirstHeldThatCount() {
		var g = fourWolves();
		act(g, 0, "NIGHT_TARGET", p(4));
		act(g, 1, "NIGHT_TARGET", p(4));
		act(g, 2, "NIGHT_TARGET", p(4)); // A: 3
		act(g, 3, "NIGHT_TARGET", p(5));
		act(g, 1, "NIGHT_TARGET", p(5)); // A tụt 3 → 2 (đã giữ ≥ 2 từ trước), B lên 2 sau
		advance(g);
		assertThat(g.getBitten()).isEqualTo(p(4));
	}

	@Test
	void wolfTargetDroppingToZeroAndBackGetsANewTime() {
		var g = fourWolves();
		act(g, 0, "NIGHT_TARGET", p(4)); // A: 1
		act(g, 1, "NIGHT_TARGET", p(5)); // B: 1
		act(g, 0, "NIGHT_TARGET", null);
		act(g, 0, "NIGHT_TARGET", p(4)); // A: 1 lại, sau B
		advance(g);
		assertThat(g.getBitten()).isEqualTo(p(5));
	}

	@Test
	void nightTargetRules() {
		var g = night();
		assertThatThrownBy(() -> act(g, 0, "NIGHT_TARGET", p(1))).hasFieldOrPropertyWithValue("code", "INVALID_TARGET");
		assertThatThrownBy(() -> act(g, 6, "NIGHT_TARGET", p(6))).hasFieldOrPropertyWithValue("code", "INVALID_TARGET");
		assertThatThrownBy(() -> act(g, 7, "NIGHT_TARGET", p(0))).hasFieldOrPropertyWithValue("code", "ACTION_NOT_ALLOWED");
		assertThatThrownBy(() -> act(g, 0, "VOTE", p(1))).hasFieldOrPropertyWithValue("code", "PHASE_MISMATCH");
		assertThatThrownBy(() -> engine.handle(g, p(0), new GameAction("ADVANCE_PHASE", null, null, null, null, null, null), out))
				.hasFieldOrPropertyWithValue("code", "NOT_NARRATOR");
	}

	@Test
	void bodyguardAndSilencerCannotRepeatLastNightTarget() {
		var g = night();
		act(g, 3, "NIGHT_TARGET", p(7));
		act(g, 6, "NIGHT_TARGET", p(5));
		toNextNight(g);
		assertThatThrownBy(() -> act(g, 3, "NIGHT_TARGET", p(7))).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> act(g, 6, "NIGHT_TARGET", p(5))).isInstanceOf(ApiException.class);
		act(g, 3, "NIGHT_TARGET", null); // bỏ lượt đêm 2
		toNextNight(g);
		act(g, 3, "NIGHT_TARGET", p(7)); // đêm 3 lại được che người cũ
	}

	/** Ở pha đêm: bỏ qua mọi pha tới đêm kế tiếp, không ai chết. */
	private void toNextNight(GameState g) {
		while (g.getPhase() != Phase.DAY_VOTE) advance(g);
		advance(g); // không ai bầu → không ai bị treo
		advance(g); // VOTE_RESULT → NIGHT
		assertThat(g.getPhase()).isEqualTo(Phase.NIGHT);
	}

	@Test
	void silencedPlayerCannotVoteOrChatAndHunterVotedOutShoots() {
		var g = night();
		act(g, 6, "NIGHT_TARGET", p(2)); // câm Tiên tri
		advance(g);
		witch(g, false, null);
		assertThat(g.getSilencedToday()).isEqualTo(p(2));
		advance(g); // DAY_ANNOUNCE → DAY_DISCUSSION
		assertThatThrownBy(() -> engine.chat(g, p(2), "xin chào", null, false, out))
				.hasFieldOrPropertyWithValue("code", "CHAT_NOT_ALLOWED");
		engine.chat(g, p(3), "xin chào", null, false, out);
		advance(g); // → DAY_VOTE
		assertThatThrownBy(() -> act(g, 2, "VOTE", p(5))).hasFieldOrPropertyWithValue("code", "PLAYER_SILENCED");

		// 4 phiếu cho Thợ săn, 1 trắng, 1 cho người khác; 7 người được bầu (Tiên tri bị câm)
		for (int voter : new int[] {0, 1, 3, 4}) act(g, voter, "VOTE", p(5));
		act(g, 6, "VOTE", null);
		act(g, 7, "VOTE", p(0));
		act(g, 5, "VOTE", p(0)); // người cuối → hết vote sớm
		assertThat(g.getPhase()).isEqualTo(Phase.VOTE_RESULT);
		var result = (GameEngine.VoteResult) events("VOTE_RESULT").getFirst().payload();
		assertThat(result.eliminated().playerId()).isEqualTo(p(5));
		assertThat(result.blank()).isEqualTo(1);

		advance(g); // VOTE_RESULT → Thợ săn bắn
		assertThat(g.getPhase()).isEqualTo(Phase.HUNTER_SHOT);
		act(g, 5, "HUNTER_SHOT", p(0));
		assertThat(g.player(p(0)).orElseThrow().isAlive()).isFalse();
		assertThat(g.getPhase()).isEqualTo(Phase.NIGHT);
		assertThat(g.getDay()).isEqualTo(2);
	}

	@Test
	void votesArePublicAndFollowChanges() {
		var g = night();
		advance(g); // → NIGHT_WITCH
		witch(g, false, null); // không ai chết
		advance(g); // → DAY_DISCUSSION
		advance(g); // → DAY_VOTE
		act(g, 3, "VOTE", p(5));
		act(g, 0, "VOTE", p(5));
		act(g, 4, "VOTE", null);
		var last = events("VOTE_TARGETS").getLast();
		assertThat(last.to()).isEqualTo(Outbox.To.PUBLIC);
		assertThat(((GameEngine.VoteTargets) last.payload()).votes()).containsExactly(
				new GameEngine.VoteChoice(p(0), p(5)), new GameEngine.VoteChoice(p(3), p(5)), new GameEngine.VoteChoice(p(4), null));

		act(g, 3, "VOTE", p(1)); // đổi phiếu
		assertThat(((GameEngine.VoteTargets) events("VOTE_TARGETS").getLast().payload()).votes())
				.contains(new GameEngine.VoteChoice(p(3), p(1))).doesNotContain(new GameEngine.VoteChoice(p(3), p(5)));
		@SuppressWarnings("unchecked")
		var seen = (List<GameEngine.VoteChoice>) engine.snapshot(g, p(7), false).get("voteTargets");
		assertThat(seen).hasSize(3).contains(new GameEngine.VoteChoice(p(3), p(1)));
	}

	@Test
	void tieOrBlankMajorityEliminatesNobody() {
		var g = night();
		advance(g);
		advance(g);
		advance(g);
		advance(g); // → DAY_VOTE
		act(g, 0, "VOTE", p(7));
		act(g, 1, "VOTE", p(6));
		advance(g);
		assertThat(((GameEngine.VoteResult) events("VOTE_RESULT").getFirst().payload()).eliminated()).isNull();
	}

	@Test
	void villagersWinWhenAllWolvesAreDead() {
		var g = night(WEREWOLF, SEER, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER);
		while (g.getPhase() != Phase.DAY_VOTE) advance(g);
		for (int i = 1; i < 8; i++) act(g, i, "VOTE", p(0));
		act(g, 0, "VOTE", null);
		assertThat(g.getPhase()).isEqualTo(Phase.VOTE_RESULT);
		advance(g);
		assertThat(g.getPhase()).isEqualTo(Phase.ENDED);
		assertThat(g.getWinner()).isEqualTo("VILLAGERS");
		assertThat(g.getPlayers()).allMatch(p -> p.getRevealedRole() != null);
	}

	@Test
	void wolvesWinWhenTheyEqualTheRest() {
		var g = night(WEREWOLF, WEREWOLF, WEREWOLF, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER);
		// hai người rời phòng ban đêm → 3 Sói vs 3 Dân, xét ở cuối pha công bố
		engine.onLeave(g, p(6), null, out);
		engine.onLeave(g, p(7), null, out);
		advance(g); // NIGHT → DAY_ANNOUNCE (không có Phù thủy)
		advance(g);
		assertThat(g.getWinner()).isEqualTo("WEREWOLVES");
	}

	@Test
	void wolvesSplitBiteTheMostChosenAndEveryWolfSeesTheChoices() {
		var g = night(WEREWOLF, WEREWOLF, WEREWOLF, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER);
		act(g, 0, "NIGHT_TARGET", p(3));
		act(g, 1, "NIGHT_TARGET", p(4));
		var targets = events("WOLF_TARGETS").getLast();
		assertThat(targets.users()).containsExactlyInAnyOrder(p(0), p(1), p(2));
		assertThat(((GameEngine.WolfTargets) targets.payload()).choices())
				.containsExactlyInAnyOrder(new GameEngine.WolfChoice(p(0), p(3)), new GameEngine.WolfChoice(p(1), p(4)));
		act(g, 2, "NIGHT_TARGET", p(4));
		assertThat(g.getPhase()).isEqualTo(Phase.DAY_ANNOUNCE);
		assertThat(g.player(p(4)).orElseThrow().isAlive()).isFalse();
		assertThat(g.player(p(3)).orElseThrow().isAlive()).isTrue();
	}

	@Test
	void deathsKeepRolesSecretUntilTheGameEnds() {
		var g = night(WEREWOLF, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER, VILLAGER);
		act(g, 0, "NIGHT_TARGET", p(1));
		engine.onLeave(g, p(2), p(3), out); // p2 rời, p3 thành host
		var left = (GameEngine.PlayerDied) events("PLAYER_DIED").getLast().payload();
		assertThat(left).isEqualTo(new GameEngine.PlayerDied(p(2), "LEFT", null));
		assertThat(g.getHostId()).isEqualTo(p(3));
		advance(g); // NIGHT → DAY_ANNOUNCE
		assertThat(((GameEngine.NightResult) events("NIGHT_RESULT").getLast().payload()).deaths())
				.containsExactly(new GameEngine.DeathView(p(1)));
		assertThat(g.getPlayers()).allMatch(p -> p.getRevealedRole() == null);
		@SuppressWarnings("unchecked")
		var seen = (List<GameEngine.PlayerView>) engine.snapshot(g, p(4), false).get("players");
		assertThat(seen).allMatch(p -> p.revealedRole() == null);
	}

	@Test
	void narratorLeavingHandsOverToTheSystem() {
		var g = night();
		engine.onLeave(g, narrator, null, out);
		assertThat(g.getNarratorId()).isNull();
		assertThat(g.getPlayers()).allMatch(GameState.Player::isAlive);
	}

	@Test
	void minionKnowsWolvesSeesAsVillagerAndCountsAsVillagerForParity() {
		Role[] roles = {WEREWOLF, WEREWOLF, MINION, SEER, VILLAGER, VILLAGER, VILLAGER, VILLAGER};
		// PICK + gán sẵn vai để ROLE_REVEAL gửi đúng các vai này
		var g = newGame(RoleDealing.PICK, roles);
		for (int i = 0; i < roles.length; i++) g.getPlayers().get(i).setRole(roles[i]);
		advance(g); // ROLE_PICK → ROLE_REVEAL
		advance(g); // → NIGHT
		var assigned = events("ROLE_ASSIGNED").stream().filter(o -> o.users().equals(List.of(p(2)))).toList().getLast();
		assertThat(((GameEngine.RoleAssigned) assigned.payload()).teammates()).containsExactlyInAnyOrder(p(0), p(1));
		var wolfAssigned = events("ROLE_ASSIGNED").stream().filter(o -> o.users().equals(List.of(p(0)))).toList().getLast();
		assertThat(((GameEngine.RoleAssigned) wolfAssigned.payload()).teammates()).containsExactly(p(1));
		assertThatThrownBy(() -> act(g, 2, "NIGHT_TARGET", p(4))).hasFieldOrPropertyWithValue("code", "ACTION_NOT_ALLOWED");

		act(g, 3, "NIGHT_TARGET", p(2)); // Tiên tri soi Kẻ phản bội
		advance(g);
		assertThat(((GameState.SeerCheck) events("SEER_RESULT").getFirst().payload()).isWerewolf()).isFalse();

		// 2 Sói vs 1 Dân + Kẻ phản bội → Sói thắng; 2 Sói vs 2 Dân + Kẻ phản bội → chưa
		List.of(4, 5, 6).forEach(i -> g.player(p(i)).orElseThrow().setAlive(false));
		assertThat(GameEngine.winner(g)).isNull();
		g.player(p(3)).orElseThrow().setAlive(false);
		assertThat(GameEngine.winner(g)).isEqualTo("WEREWOLVES");
	}

	@Test
	void pickModeFirstClaimWinsAndTimeoutDealsTheRest() {
		var g = newGame(RoleDealing.PICK, ROLES);
		assertThat(g.getPhase()).isEqualTo(Phase.ROLE_PICK);
		engine.handle(g, p(0), new GameAction("PICK_CARD", null, null, null, null, 3, null), out);
		assertThatThrownBy(() -> engine.handle(g, p(1), new GameAction("PICK_CARD", null, null, null, null, 3, null), out))
				.hasFieldOrPropertyWithValue("code", "CARD_TAKEN");
		assertThatThrownBy(() -> engine.handle(g, p(0), new GameAction("PICK_CARD", null, null, null, null, 4, null), out))
				.hasFieldOrPropertyWithValue("code", "ALREADY_PICKED");
		assertThat(g.player(p(0)).orElseThrow().getRole()).isEqualTo(g.getDeck().get(3));
		// lúc lấy thẻ: ROLE_ASSIGNED chỉ có vai, chưa có đồng bọn
		assertThat(((GameEngine.RoleAssigned) events("ROLE_ASSIGNED").getFirst().payload()).teammates()).isNull();

		advance(g); // hết giờ: chia nốt
		assertThat(g.getPhase()).isEqualTo(Phase.ROLE_REVEAL);
		assertThat(g.getPlayers()).allMatch(p -> p.getRole() != null);
		var dealt = new ArrayList<Role>();
		g.getPlayers().forEach(p -> dealt.add(p.getRole()));
		assertThat(dealt).containsExactlyInAnyOrder(ROLES);
		assertThat(events("CARD_PICKED")).hasSize(8);
	}

	@Test
	void snapshotHidesOtherRoles() {
		var g = night();
		Map<String, Object> view = engine.snapshot(g, p(7), false);
		assertThat(view.toString()).doesNotContain("CURSED_WOLF");
		@SuppressWarnings("unchecked")
		var me = (Map<String, Object>) view.get("me");
		assertThat(me.get("role")).isEqualTo(VILLAGER);
		@SuppressWarnings("unchecked")
		var wolfMe = (Map<String, Object>) engine.snapshot(g, p(0), false).get("me");
		assertThat(wolfMe.get("teammates")).isEqualTo(List.of(p(1)));
	}
}
