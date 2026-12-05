package com.werewolf.room;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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

	/**
	 * {@code spectator}: vào khi ván đang chạy (GAME_RULES §4.2), không tính vào maxPlayers.
	 * {@code bot}: người chơi giả do server điều khiển (§4.3), không có tài khoản hay kết nối.
	 */
	record Member(UUID userId, String displayName, String avatarUrl, Instant joinedAt, boolean spectator, Boolean bot) {

		/** Phòng lưu trong Redis trước khi có bot không có trường {@code bot}: coi như người thật. */
		Member {
			bot = Boolean.TRUE.equals(bot);
		}

		Member withSpectator(boolean value) {
			return new Member(userId, displayName, avatarUrl, joinedAt, value, bot);
		}
	}

	private String code;
	private String name;
	private UUID hostId;
	/** BCrypt; null = phòng mở. Không bao giờ trả ra API. */
	private String passwordHash;
	private Status status = Status.LOBBY;
	private RoomSettings settings = RoomSettings.DEFAULTS;
	/** Theo thứ tự vào phòng: người đầu danh sách nhận host khi host rời. */
	private List<Member> members = new ArrayList<>();
	/** Chủ phòng khoá: người ngoài không vào được (kể cả làm khán giả). */
	private boolean locked;
	/** Người bị chủ phòng mời ra: không vào lại phòng này được. */
	private Set<UUID> kicked = new HashSet<>();
	private long publicSeq;
	private Instant createdAt;

	boolean isMember(UUID userId) {
		return member(userId).isPresent();
	}

	Optional<Member> member(UUID userId) {
		return members.stream().filter(m -> m.userId().equals(userId)).findFirst();
	}

	long playerCount() {
		return members.stream().filter(m -> !m.spectator()).count();
	}

	boolean hasHumans() {
		return members.stream().anyMatch(m -> !m.bot());
	}

	long spectatorCount() {
		return members.size() - playerCount();
	}

	long nextSeq() {
		return ++publicSeq;
	}
}
