package com.werewolf.auth;

import com.werewolf.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	record GoogleLoginRequest(@NotBlank String idToken) {}

	record GuestLoginRequest(
			@NotBlank @Size(min = UserService.NAME_MIN, max = UserService.NAME_MAX) String displayName) {}

	record RefreshRequest(@NotBlank String refreshToken) {}

	private final AuthService auth;

	AuthController(AuthService auth) {
		this.auth = auth;
	}

	@PostMapping("/google")
	AuthService.AuthResponse google(@Valid @RequestBody GoogleLoginRequest req) {
		return auth.loginGoogle(req.idToken());
	}

	@PostMapping("/guest")
	AuthService.AuthResponse guest(@Valid @RequestBody GuestLoginRequest req) {
		return auth.loginGuest(req.displayName().strip());
	}

	@PostMapping("/refresh")
	AuthService.AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
		return auth.refresh(req.refreshToken());
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(@Valid @RequestBody RefreshRequest req) {
		auth.logout(req.refreshToken());
	}
}
