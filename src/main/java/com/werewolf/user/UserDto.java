package com.werewolf.user;

import java.util.UUID;

/** Kiểu {@code User} trong docs/api/REST.md. */
public record UserDto(UUID id, String displayName, String avatarUrl, User.Kind kind) {

	static UserDto from(User u) {
		return new UserDto(u.getId(), u.getDisplayName(), u.getAvatarUrl(), u.getKind());
	}
}
