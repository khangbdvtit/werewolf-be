package com.werewolf.user;

import java.util.UUID;

/** Kiểu {@code User} trong docs/api/REST.md. */
public record UserDto(UUID id, String displayName, String avatarUrl, User.Kind kind) {

	static UserDto from(User u, String defaultAvatarUrl) {
		var avatar = u.getAvatarUrl() == null || u.getAvatarUrl().isBlank() ? defaultAvatarUrl : u.getAvatarUrl();
		return new UserDto(u.getId(), u.getDisplayName(), avatar, u.getKind());
	}
}
