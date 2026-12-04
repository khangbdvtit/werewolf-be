package com.werewolf.room;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Một lock cho mỗi phòng, dùng chung cho lobby và game (ADR-0003): mọi thay đổi của một phòng chạy tuần tự.
 * shortcut: lock trong JVM, chỉ đúng với 1 instance BE; cần lock phân tán khi scale ngang.
 */
@Component
public class RoomLocks {

	private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

	public <T> T withLock(String code, Supplier<T> action) {
		var lock = locks.computeIfAbsent(code, k -> new ReentrantLock());
		lock.lock();
		try {
			return action.get();
		} finally {
			lock.unlock();
		}
	}

	public void run(String code, Runnable action) {
		withLock(code, () -> {
			action.run();
			return null;
		});
	}

	/** Gọi khi phòng đóng (đang giữ lock); người đang chờ lock cũ sẽ thấy phòng không còn. */
	void remove(String code) {
		locks.remove(code);
	}

	boolean isHeld(String code) {
		var lock = locks.get(code);
		return lock != null && lock.isHeldByCurrentThread();
	}
}
