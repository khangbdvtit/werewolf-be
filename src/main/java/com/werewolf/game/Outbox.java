package com.werewolf.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sự kiện engine muốn gửi; GameService quyết định gửi thế nào. */
final class Outbox {

	/** VIEWERS = quản trò là người + khán giả; GHOSTS = người chết + khán giả + quản trò là người. */
	enum To { PUBLIC, USERS, VIEWERS, GHOSTS }

	record Out(To to, List<UUID> users, String type, Object payload) {}

	record NarratorMessage(UUID id, String text, String key, Map<String, Object> params) {}

	final List<Out> items = new ArrayList<>();

	void pub(String type, Object payload) {
		items.add(new Out(To.PUBLIC, List.of(), type, payload));
	}

	void user(UUID id, String type, Object payload) {
		items.add(new Out(To.USERS, List.of(id), type, payload));
	}

	void users(Collection<UUID> ids, String type, Object payload) {
		if (!ids.isEmpty()) items.add(new Out(To.USERS, List.copyOf(ids), type, payload));
	}

	void viewers(String type, Object payload) {
		items.add(new Out(To.VIEWERS, List.of(), type, payload));
	}

	void ghosts(String type, Object payload) {
		items.add(new Out(To.GHOSTS, List.of(), type, payload));
	}

	/** Lời dẫn riêng cho {@code ids} (+ quản trò là người và khán giả nếu {@code alsoViewers}). */
	void narrateTo(Collection<UUID> ids, boolean alsoViewers, String key, String text, Map<String, Object> params) {
		var m = new NarratorMessage(UUID.randomUUID(), text, key, params);
		users(ids, "NARRATOR_MESSAGE", m);
		if (alsoViewers) viewers("NARRATOR_MESSAGE", m);
	}

	void narrateViewers(String key, String text, Map<String, Object> params) {
		viewers("NARRATOR_MESSAGE", new NarratorMessage(UUID.randomUUID(), text, key, params));
	}

	void narrate(String key, String text, Map<String, Object> params) {
		pub("NARRATOR_MESSAGE", new NarratorMessage(UUID.randomUUID(), text, key, params));
	}
}
