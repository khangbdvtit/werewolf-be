package com.werewolf.game;

import java.util.UUID;

/** Hành động gửi tới {@code /app/rooms/{code}/actions} (docs/api/WEBSOCKET.md); chỉ dùng các trường của {@code type}. */
public record GameAction(String type, UUID targetId, Boolean enabled, Boolean heal, UUID poisonTargetId, Integer index,
		String text) {}
