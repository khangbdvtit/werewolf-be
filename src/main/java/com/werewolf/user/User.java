package com.werewolf.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	public enum Kind { GOOGLE, GUEST }

	@Id
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Kind kind;

	private String googleSub;
	private String email;

	@Column(nullable = false)
	private String displayName;

	private String avatarUrl;

	@Column(nullable = false)
	private Instant createdAt;

	User(Kind kind, String displayName) {
		this.id = UUID.randomUUID();
		this.kind = kind;
		this.displayName = displayName;
		this.createdAt = Instant.now();
	}
}
