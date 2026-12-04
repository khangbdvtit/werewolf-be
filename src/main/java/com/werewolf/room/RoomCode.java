package com.werewolf.room;

import com.werewolf.common.error.ApiException;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.regex.Pattern;

/** Mã phòng 6 ký tự Crockford Base32 (ADR-0009): sinh, chuẩn hoá, tách từ link. */
public final class RoomCode {

	static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
	private static final Pattern VALID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{6}");
	private static final SecureRandom RANDOM = new SecureRandom();

	private RoomCode() {}

	static String generate() {
		var sb = new StringBuilder(6);
		for (int i = 0; i < 6; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		return sb.toString();
	}

	/** Mã người dùng gõ: bỏ khoảng trắng/gạch, upper-case, sửa ký tự dễ nhầm (O→0, I/L→1). */
	static Optional<String> normalize(String raw) {
		if (raw == null) return Optional.empty();
		var code = raw.replaceAll("[\\s-]", "").toUpperCase()
				.replace('O', '0').replace('I', '1').replace('L', '1');
		return VALID.matcher(code).matches() ? Optional.of(code) : Optional.empty();
	}

	/** Mã trong URL/destination: chuẩn hoá hoặc 404 ROOM_NOT_FOUND. */
	public static String require(String raw) {
		return normalize(raw).orElseThrow(() -> ApiException.notFound("ROOM_NOT_FOUND", "Invalid room code"));
	}

	/** Chuỗi trong ô tìm kiếm: mã, hoặc link có path {@code /r/<code>} hoặc query {@code room=<code>}. */
	static Optional<String> fromUserInput(String input) {
		if (input == null) return Optional.empty();
		var q = input.strip();
		if (!q.contains("/") && !q.contains("?")) return normalize(q);
		try {
			var uri = URI.create(q.contains("://") ? q : "https://" + q);
			var segments = uri.getPath() == null ? new String[0] : uri.getPath().split("/");
			for (int i = 0; i < segments.length - 1; i++) {
				if (segments[i].equals("r")) return normalize(segments[i + 1]);
			}
			if (uri.getQuery() != null) {
				for (var param : uri.getQuery().split("&")) {
					if (param.startsWith("room=")) return normalize(param.substring(5));
				}
			}
		} catch (IllegalArgumentException e) {
			// không phải URL hợp lệ
		}
		return Optional.empty();
	}
}
