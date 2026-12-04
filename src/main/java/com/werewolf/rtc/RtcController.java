package com.werewolf.rtc;

import com.werewolf.room.RoomCode;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
}
