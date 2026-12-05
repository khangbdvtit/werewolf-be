package com.werewolf.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RoomController {

	record CreateRoomRequest(@NotBlank @Size(max = 40) String name, @Size(min = 4, max = 32) String password,
			@Valid RoomSettings.Patch settings) {}

	record JoinRequest(String password) {}

	record KickRequest(@NotNull UUID userId) {}

	record LockRequest(@NotNull Boolean locked) {}

	private final RoomService rooms;

	RoomController(RoomService rooms) {
		this.rooms = rooms;
	}

	@PostMapping("/api/v1/rooms")
	@ResponseStatus(HttpStatus.CREATED)
	RoomViews.RoomDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRoomRequest req) {
		return rooms.create(id(jwt), req.name(), req.password(), req.settings());
	}

	@GetMapping("/api/v1/rooms/lookup")
	RoomViews.RoomSummary lookup(@RequestParam String q) {
		return rooms.lookup(q);
	}

	@GetMapping("/api/v1/rooms/{code}")
	Object get(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
		return rooms.view(code, jwt == null ? null : id(jwt));
	}

	@PostMapping("/api/v1/rooms/{code}/join")
	RoomViews.RoomDetail join(@PathVariable String code, @AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) JoinRequest req) {
		return rooms.join(code, id(jwt), req == null ? null : req.password());
	}

	@PostMapping("/api/v1/rooms/{code}/leave")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void leave(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
		rooms.leave(code, id(jwt));
	}

	@PostMapping("/api/v1/rooms/{code}/kick")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void kick(@PathVariable String code, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody KickRequest req) {
		rooms.kick(code, id(jwt), req.userId());
	}

	@PostMapping("/api/v1/rooms/{code}/bots")
	RoomViews.RoomDetail addBot(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
		return rooms.addBot(code, id(jwt));
	}

	@PostMapping("/api/v1/rooms/{code}/lock")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void lock(@PathVariable String code, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LockRequest req) {
		rooms.setLocked(code, id(jwt), req.locked());
	}

	@PatchMapping("/api/v1/rooms/{code}/settings")
	RoomViews.RoomDetail updateSettings(@PathVariable String code, @AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody RoomSettings.Patch patch) {
		return rooms.updateSettings(code, id(jwt), patch);
	}

	@GetMapping("/api/v1/me/room")
	ResponseEntity<RoomViews.RoomDetail> myRoom(@AuthenticationPrincipal Jwt jwt) {
		return rooms.currentRoom(id(jwt)).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

	private static UUID id(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}
}
