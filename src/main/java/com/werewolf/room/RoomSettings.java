package com.werewolf.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Kiểu {@code RoomSettings} trong docs/api/REST.md. */
public record RoomSettings(
		int maxPlayers,
		int nightSeconds,
		int discussionSeconds,
		int voteSeconds,
		boolean revealRoleOnDeath,
		Map<Role, Integer> roleCounts,
		RoleDealing roleDealing,
		Narrator narrator) {

	/** AUTO: hệ thống chia thẻ; PICK: người chơi tự lật thẻ úp (GAME_RULES §2.1). */
	public enum RoleDealing { AUTO, PICK }

	public enum NarratorMode { AUTO, RANDOM, PLAYER }

	public record Narrator(@NotNull NarratorMode mode, UUID playerId) {
		static final Narrator AUTO = new Narrator(NarratorMode.AUTO, null);
	}

	static final RoomSettings DEFAULTS = new RoomSettings(12, 45, 180, 60, true,
			counts(Map.of(Role.WEREWOLF, 2, Role.SEER, 1, Role.BODYGUARD, 1, Role.WITCH, 1, Role.VILLAGER, 3)),
			RoleDealing.AUTO, Narrator.AUTO);

	/** Đủ mọi vai (vai không gửi = 0), thứ tự cố định để JSON ổn định. */
	static Map<Role, Integer> counts(Map<Role, Integer> given) {
		var all = new EnumMap<Role, Integer>(Role.class);
		for (var r : Role.values()) all.put(r, given.get(r) == null ? 0 : given.get(r));
		return all;
	}

	int totalCards() {
		return roleCounts.values().stream().mapToInt(Integer::intValue).sum();
	}

	int wolfCards() {
		return roleCounts.entrySet().stream().filter(e -> e.getKey().wolfSide).mapToInt(Map.Entry::getValue).sum();
	}

	/** Thay đổi một phần (POST /rooms, PATCH settings); null = giữ nguyên. */
	record Patch(
			@Min(8) @Max(20) Integer maxPlayers,
			@Min(30) @Max(180) Integer nightSeconds,
			@Min(30) @Max(600) Integer discussionSeconds,
			@Min(15) @Max(120) Integer voteSeconds,
			Boolean revealRoleOnDeath,
			Map<Role, Integer> roleCounts,
			RoleDealing roleDealing,
			@Valid Narrator narrator) {}

	RoomSettings apply(Patch p) {
		if (p == null) return this;
		return new RoomSettings(
				p.maxPlayers() != null ? p.maxPlayers() : maxPlayers,
				p.nightSeconds() != null ? p.nightSeconds() : nightSeconds,
				p.discussionSeconds() != null ? p.discussionSeconds() : discussionSeconds,
				p.voteSeconds() != null ? p.voteSeconds() : voteSeconds,
				p.revealRoleOnDeath() != null ? p.revealRoleOnDeath() : revealRoleOnDeath,
				p.roleCounts() != null ? counts(p.roleCounts()) : roleCounts,
				p.roleDealing() != null ? p.roleDealing() : roleDealing,
				p.narrator() != null ? p.narrator() : narrator);
	}

	RoomSettings withNarrator(Narrator n) {
		return new RoomSettings(maxPlayers, nightSeconds, discussionSeconds, voteSeconds, revealRoleOnDeath, roleCounts, roleDealing, n);
	}
}
