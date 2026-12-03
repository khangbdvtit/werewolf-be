package com.werewolf.room;

import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import com.werewolf.common.realtime.EventSender;
import com.werewolf.room.RoomSettings.Narrator;
import com.werewolf.room.RoomSettings.NarratorMode;
import com.werewolf.room.RoomViews.MemberView;
import com.werewolf.room.RoomViews.PlayerConnection;
import com.werewolf.room.RoomViews.PlayerJoined;
import com.werewolf.room.RoomViews.PlayerLeft;
import com.werewolf.room.RoomViews.RoomDetail;
import com.werewolf.room.RoomViews.RoomSnapshot;
import com.werewolf.room.RoomViews.RoomSummary;
import com.werewolf.room.RoomViews.SettingsUpdated;
import com.werewolf.user.UserService;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Nghiệp vụ phòng/lobby. Mọi thay đổi của một phòng chạy trong lock của phòng đó (ADR-0003) để
 * join/leave đồng thời không vượt {@code maxPlayers} và {@code seq} sự kiện tăng đúng thứ tự.
 */
@Service
public class RoomService {

	private static final int MAX_CREATE_ATTEMPTS = 10;
	private static final int MAX_SPECTATORS = 20;
	private static final int MAX_PASSWORD_FAILURES = 5;
	private static final int CHAT_MAX = 200;
	private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

	// shortcut: lock trong JVM, chỉ đúng với 1 instance BE; cần lock phân tán khi scale ngang (ADR-0003)
	private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

	private final RoomStore store;
	private final UserService users;
	private final EventSender events;
	private final PresenceTracker presence;
	private final String feBaseUrl;

	RoomService(RoomStore store, UserService users, EventSender events, PresenceTracker presence, AppProperties props) {
		this.store = store;
		this.users = users;
		this.events = events;
		this.presence = presence;
		this.feBaseUrl = props.feBaseUrl().replaceAll("/+$", "");
	}

	RoomDetail create(UUID userId, String name, String password, RoomSettings.Patch patch) {
		var user = users.get(userId);
		leaveCurrentLobby(userId, null);

		var settings = RoomSettings.DEFAULTS.apply(patch);
		var room = new Room();
		room.setName(name.strip());
		room.setHostId(userId);
		if (password != null) room.setPasswordHash(BCRYPT.encode(password));
		room.setCreatedAt(Instant.now());
		room.getMembers().add(new Room.Member(userId, user.displayName(), user.avatarUrl(), Instant.now(), false));
		room.setSettings(validate(settings, room));

		for (int i = 0; i < MAX_CREATE_ATTEMPTS; i++) {
			room.setCode(RoomCode.generate());
			if (store.createIfAbsent(room)) {
				store.save(room); // ghi liên kết user → phòng
				return detail(room);
			}
		}
		throw new IllegalStateException("Could not allocate a unique room code");
	}

	RoomSummary lookup(String query) {
		var code = RoomCode.fromUserInput(query)
				.orElseThrow(() -> ApiException.badRequest("Not a room code or invite link"));
		return summary(load(code));
	}

	/** Thành viên thấy chi tiết, người ngoài chỉ thấy tóm tắt. */
	Object view(String rawCode, UUID userIdOrNull) {
		var room = load(code(rawCode));
		return userIdOrNull != null && room.isMember(userIdOrNull) ? detail(room) : summary(room);
	}

	Optional<RoomDetail> currentRoom(UUID userId) {
		return store.roomOf(userId).flatMap(store::find).filter(r -> r.isMember(userId)).map(this::detail);
	}

	RoomDetail join(String rawCode, UUID userId, String password) {
		var code = code(rawCode);
		var user = users.get(userId);
		var preview = load(code);
		if (preview.isMember(userId)) return detail(preview);
		checkPassword(preview, userId, password); // trước khi rời phòng cũ: sai mật khẩu thì không mất chỗ cũ
		leaveCurrentLobby(userId, code);
		return locked(code, () -> {
			var room = load(code);
			if (room.isMember(userId)) return detail(room);
			boolean spectator = room.getStatus() != Room.Status.LOBBY;
			if (spectator ? room.spectatorCount() >= MAX_SPECTATORS
					: room.playerCount() >= room.getSettings().maxPlayers()) {
				throw ApiException.conflict("ROOM_FULL", "Room " + code + " is full");
			}
			var member = new Room.Member(userId, user.displayName(), user.avatarUrl(), Instant.now(), spectator);
			room.getMembers().add(member);
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "PLAYER_JOINED", new PlayerJoined(memberView(room, member)));
			return detail(room);
		});
	}

	void leave(String rawCode, UUID userId) {
		var code = code(rawCode);
		locked(code, () -> {
			var room = store.find(code).orElse(null);
			if (room == null || !room.isMember(userId)) {
				store.clearRoomOf(userId, code);
				return null;
			}
			room.getMembers().removeIf(m -> m.userId().equals(userId));
			store.clearRoomOf(userId, code);
			if (room.getMembers().isEmpty()) {
				store.delete(code);
				locks.remove(code);
				return null;
			}
			UUID newHost = null;
			if (userId.equals(room.getHostId())) {
				newHost = room.getMembers().getFirst().userId();
				room.setHostId(newHost);
			}
			var narrator = room.getSettings().narrator();
			boolean narratorReset = narrator.mode() == NarratorMode.PLAYER && userId.equals(narrator.playerId());
			if (narratorReset) room.setSettings(room.getSettings().withNarrator(Narrator.AUTO));

			var leftSeq = room.nextSeq();
			var settingsSeq = narratorReset ? room.nextSeq() : 0;
			store.save(room);
			events.toRoom(code, leftSeq, "PLAYER_LEFT", new PlayerLeft(userId, newHost));
			if (narratorReset) events.toRoom(code, settingsSeq, "SETTINGS_UPDATED", new SettingsUpdated(room.getSettings()));
			return null;
		});
	}

	RoomDetail updateSettings(String rawCode, UUID userId, RoomSettings.Patch patch) {
		var code = code(rawCode);
		return locked(code, () -> {
			var room = load(code);
			if (!userId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can change settings");
			if (room.getStatus() != Room.Status.LOBBY) {
				throw ApiException.conflict("GAME_IN_PROGRESS", "Settings are locked during a game");
			}
			room.setSettings(validate(room.getSettings().apply(patch), room));
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "SETTINGS_UPDATED", new SettingsUpdated(room.getSettings()));
			return detail(room);
		});
	}

	/** Chat chữ (GAME_RULES §4.1). shortcut: chỉ mở ở LOBBY, luật chat trong ván làm cùng game engine. */
	void chat(String rawCode, UUID userId, String rawText) {
		var text = rawText == null ? "" : rawText.strip();
		if (text.isEmpty() || text.length() > CHAT_MAX) {
			throw ApiException.badRequest("Chat text must be 1-" + CHAT_MAX + " characters");
		}
		var code = code(rawCode);
		locked(code, () -> {
			var room = load(code);
			if (!room.isMember(userId) || room.getStatus() != Room.Status.LOBBY) {
				throw ApiException.forbidden("CHAT_NOT_ALLOWED", "You cannot chat now");
			}
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "CHAT_MESSAGE", new RoomViews.ChatMessage(UUID.randomUUID(), userId, text));
			return null;
		});
	}

	/** Trả lời {@code /app/rooms/{code}/sync}. */
	RoomSnapshot snapshot(String rawCode, UUID userId) {
		var room = load(code(rawCode));
		if (!room.isMember(userId)) throw ApiException.forbidden("Not a member of this room");
		return new RoomSnapshot(detail(room), room.getPublicSeq(), null);
	}

	boolean isMember(String code, UUID userId) {
		return store.find(code).map(r -> r.isMember(userId)).orElse(false);
	}

	void onConnectionChanged(UUID userId, boolean connected) {
		store.roomOf(userId).ifPresent(code -> locked(code, () -> {
			store.find(code).filter(r -> r.isMember(userId)).ifPresent(room -> {
				var seq = room.nextSeq();
				store.save(room);
				events.toRoom(code, seq, "PLAYER_CONNECTION", new PlayerConnection(userId, connected));
			});
			return null;
		}));
	}

	/** Mỗi user một phòng: rời phòng LOBBY cũ trước khi vào phòng khác; đang chơi thì không cho. */
	private void leaveCurrentLobby(UUID userId, String exceptCode) {
		store.roomOf(userId).filter(c -> !c.equals(exceptCode)).ifPresent(old -> {
			var oldRoom = store.find(old).filter(r -> r.isMember(userId));
			if (oldRoom.isEmpty()) return;
			if (oldRoom.get().getStatus() != Room.Status.LOBBY) {
				throw ApiException.conflict("GAME_IN_PROGRESS", "You are playing in room " + old);
			}
			leave(old, userId);
		});
	}

	private RoomSettings validate(RoomSettings s, Room room) {
		if (s.maxPlayers() < room.playerCount()) {
			throw ApiException.badRequest("maxPlayers is below the current member count");
		}
		for (var e : s.roleCounts().entrySet()) {
			var role = e.getKey();
			if (e.getValue() < role.min || e.getValue() > role.max) {
				throw ApiException.badRequest("roleCounts." + role + " must be between " + role.min + " and "
						+ (role.max == Integer.MAX_VALUE ? "any" : role.max));
			}
		}
		if (s.totalCards() > s.maxPlayers()) throw ApiException.badRequest("roleCounts total exceeds maxPlayers");
		if (2 * s.wolfCards() >= s.totalCards()) {
			throw ApiException.badRequest("Wolves must be fewer than half of all role cards");
		}
		var n = s.narrator();
		if (n.mode() == NarratorMode.PLAYER) {
			if (n.playerId() == null || !room.isMember(n.playerId())) {
				throw ApiException.badRequest("narrator.playerId must be a member of the room");
			}
		} else if (n.playerId() != null) {
			return s.withNarrator(new Narrator(n.mode(), null));
		}
		return s;
	}

	/** 5 lần sai trong 30s → khoá người đó với phòng này 30s (đếm trong Redis). */
	private void checkPassword(Room room, UUID userId, String password) {
		if (room.getPasswordHash() == null) return;
		if (store.passwordFailures(room.getCode(), userId) >= MAX_PASSWORD_FAILURES) {
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many wrong passwords, wait 30 seconds");
		}
		if (password == null || !BCRYPT.matches(password, room.getPasswordHash())) {
			store.recordPasswordFailure(room.getCode(), userId);
			throw ApiException.forbidden("WRONG_PASSWORD", "Wrong room password");
		}
	}

	private Room load(String code) {
		return store.find(code).orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "Room " + code + " not found"));
	}

	private static String code(String raw) {
		return RoomCode.normalize(raw).orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "Invalid room code"));
	}

	private <T> T locked(String code, Supplier<T> action) {
		var lock = locks.computeIfAbsent(code, k -> new ReentrantLock());
		lock.lock();
		try {
			return action.get();
		} finally {
			lock.unlock();
		}
	}

	private RoomSummary summary(Room r) {
		return new RoomSummary(r.getCode(), r.getName(), r.getHostId(), r.getStatus(), (int) r.playerCount(),
				r.getSettings().maxPlayers(), r.getPasswordHash() != null, inviteUrl(r));
	}

	private RoomDetail detail(Room r) {
		var players = r.getMembers().stream().map(m -> memberView(r, m)).toList();
		return new RoomDetail(r.getCode(), r.getName(), r.getHostId(), r.getStatus(), (int) r.playerCount(),
				r.getSettings().maxPlayers(), r.getPasswordHash() != null, inviteUrl(r), players, r.getSettings());
	}

	private MemberView memberView(Room r, Room.Member m) {
		return new MemberView(m.userId(), m.displayName(), m.avatarUrl(), m.userId().equals(r.getHostId()),
				m.spectator(), presence.isConnected(m.userId()));
	}

	private String inviteUrl(Room r) {
		return feBaseUrl + "/r/" + r.getCode();
	}
}
