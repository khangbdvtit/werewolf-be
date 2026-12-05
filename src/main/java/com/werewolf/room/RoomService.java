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
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.context.annotation.Lazy;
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
	/** Emoji thả nhanh (WEBSOCKET.md, REACTION); FE dùng đúng danh sách này. */
	static final Set<String> REACTIONS = Set.of("👍", "😂", "😮", "😡", "😢", "🤔", "👏", "🐺");
	private static final Duration REACTION_GAP = Duration.ofMillis(700);

	// shortcut: chống spam emoji trong bộ nhớ JVM, chỉ đúng với 1 instance BE; chuyển sang Redis khi scale ngang.
	private final Map<UUID, Instant> lastReaction = new ConcurrentHashMap<>();

	private final RoomStore store;
	private final UserService users;
	private final EventSender events;
	private final PresenceTracker presence;
	private final String feBaseUrl;
	private final String defaultAvatarUrl;
	private final RoomLocks locks;
	private final GameHooks game;

	RoomService(RoomStore store, UserService users, EventSender events, PresenceTracker presence, AppProperties props,
			RoomLocks locks, @Lazy GameHooks game) {
		this.store = store;
		this.locks = locks;
		this.game = game;
		this.users = users;
		this.events = events;
		this.presence = presence;
		this.feBaseUrl = props.feBaseUrl().replaceAll("/+$", "");
		this.defaultAvatarUrl = props.defaultAvatarUrl();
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
		room.getMembers().add(new Room.Member(userId, user.displayName(), user.avatarUrl(), Instant.now(), false, false));
		room.setSettings(validate(settings, room));

		for (int i = 0; i < MAX_CREATE_ATTEMPTS; i++) {
			room.setCode(RoomCode.generate());
			if (store.createIfAbsent(room)) {
				store.link(userId, room.getCode());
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
		checkOpen(preview, userId);
		checkPassword(preview, userId, password); // trước khi rời phòng cũ: sai mật khẩu thì không mất chỗ cũ
		leaveCurrentLobby(userId, code);
		return locked(code, () -> {
			var room = load(code);
			if (room.isMember(userId)) return detail(room);
			checkOpen(room, userId);
			boolean spectator = room.getStatus() != Room.Status.LOBBY;
			if (spectator ? room.spectatorCount() >= MAX_SPECTATORS
					: room.playerCount() >= room.getSettings().maxPlayers()) {
				throw ApiException.conflict("ROOM_FULL", "Room " + code + " is full");
			}
			var member = new Room.Member(userId, user.displayName(), user.avatarUrl(), Instant.now(), spectator, false);
			room.getMembers().add(member);
			var seq = room.nextSeq();
			store.save(room);
			store.link(userId, code);
			events.toRoom(code, seq, "PLAYER_JOINED", new PlayerJoined(memberView(room, member)));
			return detail(room);
		});
	}

	void leave(String rawCode, UUID userId) {
		remove(code(rawCode), userId, false);
	}

	/** Chủ phòng mời một người ra khỏi phòng (chỉ ở LOBBY); người đó không vào lại phòng này được. */
	void kick(String rawCode, UUID hostId, UUID targetId) {
		var code = code(rawCode);
		locked(code, () -> {
			var room = load(code);
			if (!hostId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can kick members");
			if (room.getStatus() != Room.Status.LOBBY) throw ApiException.conflict("GAME_IN_PROGRESS", "A game is running");
			if (hostId.equals(targetId)) throw ApiException.badRequest("The host cannot kick themselves");
			if (!room.isMember(targetId)) throw ApiException.conflict("PLAYER_NOT_IN_ROOM", "That player is not in this room");
			room.getKicked().add(targetId);
			store.save(room);
			// shortcut: kết nối STOMP của người bị mời ra vẫn nhận sự kiện công khai tới khi FE tự rời trang.
			remove(code, targetId, true);
			return null;
		});
	}

	/** Chủ phòng thêm một bot chơi thử (chỉ ở LOBBY, còn chỗ). Bỏ bot bằng {@link #kick}. */
	RoomDetail addBot(String rawCode, UUID hostId) {
		var code = code(rawCode);
		return locked(code, () -> {
			var room = load(code);
			if (!hostId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can add bots");
			if (room.getStatus() != Room.Status.LOBBY) throw ApiException.conflict("GAME_IN_PROGRESS", "A game is running");
			if (room.playerCount() >= room.getSettings().maxPlayers()) throw ApiException.conflict("ROOM_FULL", "Room " + code + " is full");
			var names = room.getMembers().stream().map(Room.Member::displayName).collect(java.util.stream.Collectors.toSet());
			int n = 1;
			while (names.contains("Bot " + n)) n++;
			var bot = new Room.Member(UUID.randomUUID(), "Bot " + n, defaultAvatarUrl, Instant.now(), false, true);
			room.getMembers().add(bot);
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "PLAYER_JOINED", new PlayerJoined(memberView(room, bot)));
			return detail(room);
		});
	}

	/** Chủ phòng khoá/mở phòng, ở mọi lúc. Thành viên hiện có vẫn ở lại và F5 vẫn vào lại được. */
	void setLocked(String rawCode, UUID hostId, boolean value) {
		var code = code(rawCode);
		locked(code, () -> {
			var room = load(code);
			if (!hostId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can lock the room");
			if (room.isLocked() == value) return null;
			room.setLocked(value);
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "ROOM_LOCKED", new RoomViews.RoomLocked(value));
			return null;
		});
	}

	/** Thả emoji lên avatar của mình: ở LOBBY ai cũng được, trong ván theo quyền chat chung (§4.1). */
	void react(String rawCode, UUID userId, String emoji) {
		if (emoji == null || !REACTIONS.contains(emoji)) throw ApiException.badRequest("Unknown reaction");
		var now = Instant.now();
		var last = lastReaction.put(userId, now);
		if (last != null && last.plus(REACTION_GAP).isAfter(now)) return; // bấm dồn: bỏ qua, không báo lỗi
		var code = code(rawCode);
		locked(code, () -> {
			var room = load(code);
			var member = room.member(userId)
					.orElseThrow(() -> ApiException.forbidden("CHAT_NOT_ALLOWED", "You cannot react now"));
			if (room.getStatus() == Room.Status.IN_GAME) {
				game.react(code, userId, emoji, member.spectator());
				return null;
			}
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "REACTION", new RoomViews.Reaction(userId, emoji));
			return null;
		});
	}

	private void remove(String code, UUID userId, boolean kicked) {
		locked(code, () -> {
			var room = store.find(code).orElse(null);
			if (room == null || !room.isMember(userId)) {
				store.clearRoomOf(userId, code);
				return null;
			}
			boolean wasPlayer = !room.member(userId).orElseThrow().spectator();
			room.getMembers().removeIf(m -> m.userId().equals(userId));
			store.clearRoomOf(userId, code);
			if (!room.hasHumans()) { // chỉ còn bot thì không ai chơi nữa
				store.delete(code);
				locks.remove(code);
				if (room.getStatus() == Room.Status.IN_GAME) game.onRoomClosed(code);
				return null;
			}
			UUID newHost = null;
			if (userId.equals(room.getHostId())) {
				newHost = room.getMembers().stream().filter(m -> !m.bot()).findFirst().orElseThrow().userId();
				room.setHostId(newHost);
			}
			var narrator = room.getSettings().narrator();
			boolean narratorReset = narrator.mode() == NarratorMode.PLAYER && userId.equals(narrator.playerId());
			if (narratorReset) room.setSettings(room.getSettings().withNarrator(Narrator.AUTO));

			var leftSeq = room.nextSeq();
			var settingsSeq = narratorReset ? room.nextSeq() : 0;
			store.save(room);
			events.toRoom(code, leftSeq, "PLAYER_LEFT", new PlayerLeft(userId, newHost, kicked));
			if (narratorReset) events.toRoom(code, settingsSeq, "SETTINGS_UPDATED", new SettingsUpdated(room.getSettings()));
			if (wasPlayer && room.getStatus() == Room.Status.IN_GAME) game.onLeave(code, userId, newHost);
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

	/** Chat chữ (GAME_RULES §4.1): ở LOBBY xử lý tại đây, trong ván giao cho game. */
	void chat(String rawCode, UUID userId, String rawText, String channel) {
		var text = rawText == null ? "" : rawText.strip();
		if (text.isEmpty() || text.length() > CHAT_MAX) {
			throw ApiException.badRequest("Chat text must be 1-" + CHAT_MAX + " characters");
		}
		var code = code(rawCode);
		locked(code, () -> {
			var room = load(code);
			var member = room.member(userId)
					.orElseThrow(() -> ApiException.forbidden("CHAT_NOT_ALLOWED", "You cannot chat now"));
			if (room.getStatus() == Room.Status.IN_GAME) {
				game.chat(code, userId, text, channel, member.spectator());
				return null;
			}
			if ("SPECTATOR".equals(channel)) throw ApiException.forbidden("CHAT_NOT_ALLOWED", "No spectator channel in the lobby");
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "CHAT_MESSAGE", new RoomViews.ChatMessage(UUID.randomUUID(), userId, text));
			return null;
		});
	}

	/** Trả lời {@code /app/rooms/{code}/sync}. */
	RoomSnapshot snapshot(String rawCode, UUID userId) {
		var code = code(rawCode);
		return locked(code, () -> {
			var room = load(code);
			var member = room.member(userId).orElseThrow(() -> ApiException.forbidden("Not a member of this room"));
			var gameView = room.getStatus() == Room.Status.IN_GAME ? game.snapshot(code, userId, member.spectator()) : null;
			return new RoomSnapshot(detail(room), room.getPublicSeq(), gameView);
		});
	}

	void afterSync(String code, UUID userId) {
		locks.run(code, () -> store.find(code).filter(r -> r.getStatus() == Room.Status.IN_GAME)
				.flatMap(r -> r.member(userId)).ifPresent(m -> game.afterSync(code, userId, m.spectator())));
	}

	public boolean isMember(String code, UUID userId) {
		return store.find(code).map(r -> r.isMember(userId)).orElse(false);
	}

	public boolean exists(String code) {
		return store.find(code).isPresent();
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

	/** Mất kết nối quá lâu trong lúc phòng đang chơi = rời phòng (GAME_RULES §4). Ở LOBBY thì vẫn giữ chỗ. */
	void leaveInGame(UUID userId) {
		store.roomOf(userId).filter(code -> store.find(code)
				.filter(r -> r.getStatus() == Room.Status.IN_GAME && r.isMember(userId)).isPresent())
				.ifPresent(code -> leave(code, userId));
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
		var n = s.narrator();
		if (n.mode() == NarratorMode.PLAYER) {
			if (n.playerId() == null || room.member(n.playerId()).filter(m -> !m.bot()).isEmpty()) {
				throw ApiException.badRequest("narrator.playerId must be a member of the room");
			}
		} else if (n.playerId() != null) {
			return s.withNarrator(new Narrator(n.mode(), null));
		}
		return s;
	}

	/** Người ngoài không vào được phòng đã khoá; người bị mời ra không vào lại được. */
	private static void checkOpen(Room room, UUID userId) {
		if (room.getKicked().contains(userId)) throw ApiException.forbidden("KICKED", "You were removed from this room");
		if (room.isLocked()) throw ApiException.forbidden("ROOM_LOCKED", "This room is locked");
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
		return RoomCode.require(raw);
	}

	private <T> T locked(String code, Supplier<T> action) {
		return locks.withLock(code, action);
	}

	// ---- Cho game (gọi khi đang giữ lock của phòng) ----

	/** Chủ phòng tắt mic một thành viên: chỉ host, chỉ ở LOBBY, người đó phải trong phòng. */
	public void checkCanMute(String code, UUID hostId, UUID targetId) {
		var room = load(code);
		if (!hostId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can mute members");
		if (room.getStatus() != Room.Status.LOBBY) throw ApiException.conflict("GAME_IN_PROGRESS", "A game is running");
		if (!room.isMember(targetId)) throw ApiException.conflict("PLAYER_NOT_IN_ROOM", "That player is not in this room");
	}

	/**
	 * Đổi quản trò giữa ván (chỉ chủ phòng): {@code newId} null = hệ thống, hoặc một khán giả (không có vai).
	 * Quản trò cũ (nếu là người) thành khán giả, quản trò mới thôi là khán giả.
	 */
	public void swapNarrator(String code, UUID hostId, UUID oldId, UUID newId) {
		var room = load(code);
		if (!hostId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can change the narrator");
		if (room.getStatus() != Room.Status.IN_GAME) throw ApiException.conflict("PHASE_MISMATCH", "No game is running");
		if (newId != null && !room.member(newId).map(Room.Member::spectator).orElse(false)) {
			throw ApiException.badRequest("Only a spectator can become the narrator mid-game");
		}
		var members = room.getMembers();
		for (int i = 0; i < members.size(); i++) {
			var m = members.get(i);
			boolean spectator = m.userId().equals(oldId) || (m.spectator() && !m.userId().equals(newId));
			if (spectator != m.spectator()) {
				members.set(i, m.withSpectator(spectator));
			}
		}
		store.save(room);
	}

	public record StartMember(UUID id, String displayName, boolean bot) {}

	public record StartInfo(UUID hostId, java.util.List<StartMember> members, RoomSettings settings) {}

	/** Kiểm tra host + LOBBY, trả thành viên (không gồm khán giả) theo thứ tự vào phòng. */
	public StartInfo prepareStart(String rawCode, UUID userId) {
		var room = load(code(rawCode));
		if (!userId.equals(room.getHostId())) throw ApiException.forbidden("Only the host can start the game");
		if (room.getStatus() != Room.Status.LOBBY) throw ApiException.conflict("GAME_IN_PROGRESS", "A game is running");
		var members = room.getMembers().stream().filter(m -> !m.spectator())
				.map(m -> new StartMember(m.userId(), m.displayName(), m.bot())).toList();
		return new StartInfo(room.getHostId(), members, room.getSettings());
	}

	public void markInGame(String code) {
		var room = load(code);
		room.setStatus(Room.Status.IN_GAME);
		store.save(room);
	}

	/** Ván xong: phòng về LOBBY, khán giả thành thành viên nếu còn chỗ (theo thứ tự vào). */
	public void returnToLobby(String code) {
		store.find(code).ifPresent(room -> {
			room.setStatus(Room.Status.LOBBY);
			var players = room.playerCount();
			var max = room.getSettings().maxPlayers();
			var members = room.getMembers();
			for (int i = 0; i < members.size(); i++) {
				var m = members.get(i);
				if (m.spectator() && players < max) {
					members.set(i, m.withSpectator(false));
					players++;
				}
			}
			var narrator = room.getSettings().narrator();
			if (narrator.mode() == NarratorMode.PLAYER && !room.isMember(narrator.playerId())) {
				room.setSettings(room.getSettings().withNarrator(Narrator.AUTO));
			}
			var seq = room.nextSeq();
			store.save(room);
			events.toRoom(code, seq, "RETURNED_TO_LOBBY", new RoomViews.ReturnedToLobby(detail(room)));
		});
	}

	/** Giữ chỗ {@code n} seq công khai liên tiếp bằng một lần đọc/ghi phòng; trả seq đầu tiên. */
	public long reserveSeqs(String code, int n) {
		if (!locks.isHeld(code)) throw new IllegalStateException("reserveSeqs requires the room lock");
		var room = load(code);
		var first = room.getPublicSeq() + 1;
		room.setPublicSeq(room.getPublicSeq() + n);
		store.save(room);
		return first;
	}

	public java.util.List<UUID> spectatorIds(String code) {
		return store.find(code).map(r -> r.getMembers().stream().filter(Room.Member::spectator).map(Room.Member::userId).toList())
				.orElse(java.util.List.of());
	}

	boolean isSpectator(String code, UUID userId) {
		return store.find(code).flatMap(r -> r.member(userId)).map(Room.Member::spectator).orElse(false);
	}

	private RoomSummary summary(Room r) {
		return new RoomSummary(r.getCode(), r.getName(), r.getHostId(), r.getStatus(), (int) r.playerCount(),
				r.getSettings().maxPlayers(), r.getPasswordHash() != null, r.isLocked(), inviteUrl(r));
	}

	private RoomDetail detail(Room r) {
		var players = r.getMembers().stream().map(m -> memberView(r, m)).toList();
		return new RoomDetail(r.getCode(), r.getName(), r.getHostId(), r.getStatus(), (int) r.playerCount(),
				r.getSettings().maxPlayers(), r.getPasswordHash() != null, r.isLocked(), inviteUrl(r), players, r.getSettings());
	}

	private MemberView memberView(Room r, Room.Member m) {
		return new MemberView(m.userId(), m.displayName(), m.avatarUrl(), m.userId().equals(r.getHostId()),
				m.spectator(), m.bot() || presence.isConnected(m.userId()), m.bot());
	}

	private String inviteUrl(Room r) {
		return feBaseUrl + "/r/" + r.getCode();
	}
}
