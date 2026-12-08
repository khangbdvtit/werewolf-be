package com.werewolf.game;

import com.werewolf.room.Role;
import com.werewolf.room.RoomSettings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Trạng thái một ván, lưu nguyên khối JSON trong Redis ({@code game:{code}}). Chỉ sửa trong lock của phòng. */
@Getter
@Setter
@NoArgsConstructor
class GameState {

	@Getter
	@Setter
	@NoArgsConstructor
	static class Player {
		private UUID id;
		private String displayName;
		private int seat;
		private Role role;
		private boolean alive = true;
		private boolean left;
		/** Vai đã lộ công khai (khi chết nếu revealRoleOnDeath, hoặc lúc hết ván). */
		private Role revealedRole;
	}

	record SeerCheck(UUID targetId, boolean isWerewolf) {}

	private UUID gameId;
	private String roomCode;
	private Phase phase;
	private int day;
	private Instant endsAt;
	/** Tăng mỗi lần đổi pha: timer cũ thấy version lệch thì bỏ qua. */
	private long version;
	private UUID hostId;
	/** null = quản trò tự động. */
	private UUID narratorId;
	/** Người chơi giả do server điều khiển (BotBrain). */
	private Set<UUID> bots = new HashSet<>();
	private RoomSettings settings;
	private List<Player> players = new ArrayList<>();

	// ROLE_PICK: thẻ úp theo index
	private List<Role> deck = new ArrayList<>();
	private Map<Integer, UUID> cardOwners = new HashMap<>();

	// NIGHT
	/** Vai đang được quản trò gọi (§3.0); null ngoài đêm. */
	private Role nightStep;
	private Map<UUID, UUID> nightChoices = new HashMap<>();
	private Set<UUID> nightActed = new HashSet<>();
	/** Mục tiêu Sói → phần tử k = lượt (wolfTick) gần nhất người đó lên k+1 phiếu; hoà thì ai đạt mức đó sớm hơn bị cắn (§3.1). */
	private Map<UUID, List<Long>> wolfReached = new HashMap<>();
	private long wolfTick;
	private boolean curseIntent;
	/** Sói nguyền đã trả lời ở bước nguyền của đêm nay (§3.0). */
	private boolean curseDecided;
	private boolean curseUsed;
	private UUID bitten;
	private boolean witchActed;
	private boolean witchHeal;
	private UUID witchPoison;
	private boolean healUsed;
	private boolean poisonUsed;
	private UUID bodyguardLast;
	private UUID silencerLast;
	private UUID silencedToday;
	private List<SeerCheck> seerHistory = new ArrayList<>();
	/** Danh sách Sói Kẻ phản bội được biết lúc ROLE_REVEAL; không cập nhật về sau. */
	private List<UUID> minionKnows = new ArrayList<>();

	// DAY_VOTE
	private Map<UUID, UUID> votes = new HashMap<>();
	private Set<UUID> voted = new HashSet<>();

	// HUNTER_SHOT
	private List<UUID> hunterQueue = new ArrayList<>();
	private UUID hunter;
	private UUID hunterTarget;
	private Phase afterHunter;

	private String winner;

	Optional<Player> player(UUID id) {
		return players.stream().filter(p -> p.getId().equals(id)).findFirst();
	}

	List<Player> alive() {
		return players.stream().filter(Player::isAlive).toList();
	}

	Optional<Player> aliveWith(Role role) {
		return players.stream().filter(p -> p.isAlive() && p.getRole() == role).findFirst();
	}

	List<UUID> aliveWolves() {
		return players.stream().filter(p -> p.isAlive() && p.getRole() != null && p.getRole().wolfSide)
				.map(Player::getId).toList();
	}
}
