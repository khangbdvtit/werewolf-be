package com.werewolf.game;

/** Pha của ván (docs/GAME_RULES.md §3). */
public enum Phase {
	ROLE_PICK, ROLE_REVEAL, NIGHT, NIGHT_WITCH, DAY_ANNOUNCE, HUNTER_SHOT, DAY_DISCUSSION, DAY_VOTE, VOTE_RESULT, ENDED;

	/** Ban ngày: chat chung, người bị câm bị khoá. */
	boolean isDay() {
		return this == DAY_ANNOUNCE || this == HUNTER_SHOT || this == DAY_DISCUSSION || this == DAY_VOTE || this == VOTE_RESULT;
	}
}
