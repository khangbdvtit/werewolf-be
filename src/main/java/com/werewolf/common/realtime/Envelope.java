package com.werewolf.common.realtime;

import java.time.Instant;

/** Phong bì mọi sự kiện server → client (docs/api/WEBSOCKET.md). {@code seq} chỉ có ở sự kiện công khai. */
public record Envelope(String type, String roomCode, Long seq, Instant ts, Object payload) {}
