package com.werewolf.room;

/** Vai trong ván và giới hạn số thẻ host được chọn (docs/GAME_RULES.md §1, §2). */
public enum Role {
	WEREWOLF(1, Integer.MAX_VALUE, true),
	CURSED_WOLF(0, 1, true),
	SEER(0, 1, false),
	BODYGUARD(0, 1, false),
	WITCH(0, 1, false),
	HUNTER(0, 1, false),
	SILENCER(0, 1, false),
	/** Phe Sói khi tính thắng, nhưng Tiên tri và phép đếm thắng thua coi như Dân (wolfSide = false). */
	MINION(0, 1, false),
	VILLAGER(1, Integer.MAX_VALUE, false);

	public final int min;
	public final int max;
	public final boolean wolfSide;

	Role(int min, int max, boolean wolfSide) {
		this.min = min;
		this.max = max;
		this.wolfSide = wolfSide;
	}
}
