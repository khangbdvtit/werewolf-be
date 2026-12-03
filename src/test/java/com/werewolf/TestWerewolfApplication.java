package com.werewolf;

import org.springframework.boot.SpringApplication;

/** Chạy app local với Postgres + Redis do Testcontainers dựng sẵn (không cần docker-compose). */
public class TestWerewolfApplication {

	public static void main(String[] args) {
		SpringApplication.from(WerewolfApplication::main).with(TestcontainersConfiguration.class).run(args);
	}
}
