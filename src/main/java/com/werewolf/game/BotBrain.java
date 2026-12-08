package com.werewolf.game;

import com.werewolf.game.GameState.Player;
import com.werewolf.room.Role;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * Bot chơi thử (GAME_RULES §4.3): mỗi pha chọn ngẫu nhiên một lựa chọn hợp lệ theo vai, gửi đúng loại lệnh như
 * người thật qua engine. Đủ khôn để Sói không cắn hay treo đồng bọn và Tiên tri không soi lại người đã soi.
 * Trả null khi bot không có gì để làm ở pha này.
 */
final class BotBrain {

	private BotBrain() {}

	static GameAction decide(GameState g, UUID bot, Random random) {
		var me = g.player(bot).orElse(null);
		if (me == null || me.isLeft()) return null;
		return switch (g.getPhase()) {
			case ROLE_PICK -> me.getRole() != null ? null : pickCard(g, random);
			case NIGHT -> !me.isAlive() || g.getNightActed().contains(bot) || stepOf(me.getRole()) != g.getNightStep() ? null : night(g, me, random);
			case NIGHT_WITCH -> me.isAlive() && me.getRole() == Role.WITCH && !g.isWitchActed() ? witch(g, bot, random) : null;
			case HUNTER_SHOT -> bot.equals(g.getHunter()) ? action("HUNTER_SHOT", pick(g, random, p -> !p.getId().equals(bot))) : null;
			case DAY_VOTE -> !me.isAlive() || bot.equals(g.getSilencedToday()) || g.getVoted().contains(bot) ? null
					: action("VOTE", pick(g, random, p -> !p.getId().equals(bot) && !friends(g, me).contains(p.getId())));
			default -> null;
		};
	}

	/** Bước đêm của vai (Sói nguyền cùng bước với bầy Sói). */
	private static Role stepOf(Role role) {
		return role == Role.CURSED_WOLF ? Role.WEREWOLF : role;
	}

	private static GameAction pickCard(GameState g, Random random) {
		var free = IntStream.range(0, g.getDeck().size()).filter(i -> !g.getCardOwners().containsKey(i)).boxed().toList();
		return free.isEmpty() ? null
				: new GameAction("PICK_CARD", null, null, null, null, free.get(random.nextInt(free.size())), null);
	}

	private static GameAction night(GameState g, Player me, Random random) {
		var self = me.getId();
		Predicate<Player> notMe = p -> !p.getId().equals(self);
		Predicate<Player> rule = switch (me.getRole()) {
			case WEREWOLF, CURSED_WOLF -> p -> !p.getRole().wolfSide;
			case SEER -> notMe.and(p -> g.getSeerHistory().stream().noneMatch(c -> c.targetId().equals(p.getId())));
			case BODYGUARD -> p -> !p.getId().equals(g.getBodyguardLast());
			case SILENCER -> notMe.and(p -> !p.getId().equals(g.getSilencerLast()));
			default -> null;
		};
		if (rule == null) return null;
		var target = pick(g, random, rule);
		// Tiên tri đã soi hết người còn sống thì soi lại ai đó còn hơn bỏ lượt.
		if (target == null && me.getRole() == Role.SEER) target = pick(g, random, notMe);
		return action("NIGHT_TARGET", target);
	}

	/** Cứu người bị cắn một nửa số lần, thỉnh thoảng (1/4) dùng bình độc. */
	private static GameAction witch(GameState g, UUID self, Random random) {
		boolean heal = !g.isHealUsed() && g.getBitten() != null && random.nextBoolean();
		UUID poison = !g.isPoisonUsed() && random.nextInt(4) == 0 ? pick(g, random, p -> !p.getId().equals(self)) : null;
		return new GameAction("WITCH_ACTION", null, null, heal, poison, null, null);
	}

	/** Người bot không muốn hại: Sói tránh đồng bọn, Kẻ phản bội tránh các Sói nó biết. */
	private static Set<UUID> friends(GameState g, Player me) {
		if (me.getRole().wolfSide) return Set.copyOf(g.aliveWolves());
		if (me.getRole() == Role.MINION) return Set.copyOf(g.getMinionKnows());
		return Set.of();
	}

	private static UUID pick(GameState g, Random random, Predicate<Player> ok) {
		List<UUID> options = g.alive().stream().filter(ok).map(Player::getId).toList();
		return options.isEmpty() ? null : options.get(random.nextInt(options.size()));
	}

	private static GameAction action(String type, UUID target) {
		return new GameAction(type, target, null, null, null, null, null);
	}
}
