package com.werewolf.game;

import java.util.Map;
import java.util.UUID;

/**
 * Quyền âm thanh của một người ở hai kênh LiveKit. {@code main}/{@code wolf} null = không ở kênh đó (bị gỡ).
 * Do game tính (server quyết định), {@code rtc} chỉ áp lên LiveKit.
 */
public record Voice(Grant main, Grant wolf) {

	public record Grant(boolean pub, boolean sub) {}

	/** Phát sau mỗi lần lưu ván; {@code voices} rỗng = ván đã đóng. */
	public record Changed(String code, Map<UUID, Voice> voices) {}
}
