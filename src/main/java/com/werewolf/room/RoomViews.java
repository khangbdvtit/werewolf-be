package com.werewolf.room;

import java.util.List;
import java.util.UUID;

/** Kiểu trả về khớp docs/api/REST.md. */
final class RoomViews {

	private RoomViews() {}

	record RoomSummary(String code, String name, UUID hostId, Room.Status status, int playerCount, int maxPlayers,
			boolean hasPassword, boolean locked, String inviteUrl) {}

	record MemberView(UUID id, String displayName, String avatarUrl, boolean isHost, boolean isSpectator,
			boolean connected, boolean isBot) {}

	record RoomDetail(String code, String name, UUID hostId, Room.Status status, int playerCount, int maxPlayers,
			boolean hasPassword, boolean locked, String inviteUrl, List<MemberView> players, RoomSettings settings) {}

	record ChatMessage(UUID id, UUID fromId, String text) {}

	record ReturnedToLobby(RoomDetail room) {}

	/** Payload của ROOM_SNAPSHOT; {@code game} null cho tới khi có game engine. */
	record RoomSnapshot(RoomDetail room, long publicSeq, Object game) {}

	/** {@code kicked}: chủ phòng mời ra (người đó không vào lại được). */
	record PlayerLeft(UUID playerId, UUID newHostId, boolean kicked) {}

	record RoomLocked(boolean locked) {}

	record Reaction(UUID fromId, String emoji) {}

	record PlayerJoined(MemberView player) {}

	record PlayerConnection(UUID playerId, boolean connected) {}

	record SettingsUpdated(RoomSettings settings) {}
}
