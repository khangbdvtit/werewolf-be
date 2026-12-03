package com.werewolf.user;

import com.werewolf.common.config.AppProperties;
import com.werewolf.common.error.ApiException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

	/** Tên hiển thị 2–24 ký tự sau khi trim (REST.md). */
	public static final int NAME_MIN = 2;
	public static final int NAME_MAX = 24;

	private final UserRepository users;
	private final String defaultAvatarUrl;

	UserService(UserRepository users, AppProperties props) {
		this.users = users;
		this.defaultAvatarUrl = props.defaultAvatarUrl();
	}

	private UserDto dto(User u) {
		return UserDto.from(u, defaultAvatarUrl);
	}

	@Transactional
	public UserDto createGuest(String displayName) {
		return dto(users.save(new User(User.Kind.GUEST, cleanName(displayName))));
	}

	/** Tạo hoặc cập nhật user Google theo {@code sub}; tên/ảnh lấy từ Google mỗi lần đăng nhập. */
	@Transactional
	public UserDto upsertGoogle(String sub, String email, String name, String avatarUrl) {
		var user = users.findByGoogleSub(sub).orElseGet(() -> {
			var u = new User(User.Kind.GOOGLE, cleanName(name));
			u.setGoogleSub(sub);
			return u;
		});
		user.setEmail(email);
		user.setAvatarUrl(avatarUrl);
		return dto(users.save(user));
	}

	@Transactional(readOnly = true)
	public UserDto get(UUID id) {
		return users.findById(id).map(this::dto)
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHENTICATED", "User no longer exists"));
	}

	/** Google có thể trả tên dài/ngắn tuỳ ý: cắt hoặc bù cho hợp lệ thay vì từ chối đăng nhập. */
	private static String cleanName(String raw) {
		var name = raw == null ? "" : raw.strip();
		if (name.length() > NAME_MAX) name = name.substring(0, NAME_MAX).strip();
		if (name.length() < NAME_MIN) name = "Người chơi";
		return name;
	}
}
