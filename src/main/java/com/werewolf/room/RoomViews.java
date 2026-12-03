package com.werewolf.room;

import java.util.List;
import java.util.UUID;

/** Kiểu trả về khớp docs/api/REST.md. */
final class RoomViews {

	private RoomViews() {}

	record RoomSummary(String code, String name, UUID hostId, Room.Status status, int playerCount, int maxPlayers,
			String inviteUrl) {}

	record MemberView(UUID id, String displayName, String avatarUrl, boolean isHost, boolean connected) {}

	record RoomDetail(String code, String name, UUID hostId, Room.Status status, int playerCount, int maxPlayers,
			String inviteUrl, List<MemberView> players, RoomSettings settings) {}

	/** Payload của ROOM_SNAPSHOT; {@code game} null cho tới khi có game engine. */
	record RoomSnapshot(RoomDetail room, long publicSeq, Object game) {}

	record PlayerLeft(UUID playerId, UUID newHostId) {}

	record PlayerJoined(MemberView player) {}

	record PlayerConnection(UUID playerId, boolean connected) {}

	record SettingsUpdated(RoomSettings settings) {}
}
