package com.werewolf.room;

import java.util.UUID;

/** Điểm nối room → game (game phụ thuộc room, không ngược lại). Mọi hàm được gọi khi đang giữ lock của phòng. */
public interface GameHooks {

	/** Phần {@code game} của ROOM_SNAPSHOT cho người này, null nếu phòng không có ván. */
	Object snapshot(String code, UUID userId, boolean spectator);

	/** Sau snapshot: gửi NARRATOR_VIEW / SPECTATOR_VIEW nếu người này được xem. */
	void afterSync(String code, UUID userId, boolean spectator);

	void chat(String code, UUID userId, String text, String channel, boolean spectator);

	/** Thả emoji ({@code emoji} đã kiểm) theo quyền chat chung trong ván. */
	void react(String code, UUID userId, String emoji, boolean spectator);

	/** Một người chơi (không phải khán giả) rời phòng giữa ván; {@code newHostId} khác null nếu host vừa đổi. */
	void onLeave(String code, UUID userId, UUID newHostId);

	void onRoomClosed(String code);
}
