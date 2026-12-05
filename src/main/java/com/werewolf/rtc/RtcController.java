package com.werewolf.rtc;

import com.werewolf.room.RoomCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RtcController {

	private final RtcService rtc;

	RtcController(RtcService rtc) {
		this.rtc = rtc;
	}

	@PostMapping("/api/v1/rooms/{code}/rtc-token")
	RtcService.RtcToken token(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
		return rtc.token(RoomCode.require(code), UUID.fromString(jwt.getSubject()));
	}

	record MuteRequest(@NotNull UUID playerId) {}

	@PostMapping("/api/v1/rooms/{code}/mute")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void mute(@PathVariable String code, @Valid @RequestBody MuteRequest body, @AuthenticationPrincipal Jwt jwt) {
		rtc.mute(RoomCode.require(code), UUID.fromString(jwt.getSubject()), body.playerId());
	}
}
