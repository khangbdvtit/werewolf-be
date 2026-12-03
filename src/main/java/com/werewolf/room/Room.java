package com.werewolf.room;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Phòng đang mở, lưu nguyên khối JSON trong Redis (GAME_RULES.md §6). Chỉ sửa trong lock của phòng. */
@Getter
@Setter
@NoArgsConstructor
class Room {

	enum Status { LOBBY, IN_GAME }

	record Member(UUID userId, String displayName, String avatarUrl, Instant joinedAt) {}

	private String code;
	private String name;
	private UUID hostId;
	private Status status = Status.LOBBY;
	private RoomSettings settings = RoomSettings.DEFAULTS;
	/** Theo thứ tự vào phòng: người đầu danh sách nhận host khi host rời. */
	private List<Member> members = new ArrayList<>();
	private long publicSeq;
	private Instant createdAt;

	boolean isMember(UUID userId) {
		return member(userId).isPresent();
	}

	Optional<Member> member(UUID userId) {
		return members.stream().filter(m -> m.userId().equals(userId)).findFirst();
	}

	long nextSeq() {
		return ++publicSeq;
	}
}
