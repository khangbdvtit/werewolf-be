# 0002 — PostgreSQL + Flyway

Trạng thái: Accepted · 2026-12-03

## Bối cảnh
Cần lưu user, refresh token, metadata phòng và lịch sử ván, có quan hệ và ràng buộc rõ.

## Quyết định
PostgreSQL 16, truy cập bằng Spring Data JPA. Schema quản lý duy nhất bằng Flyway (`src/main/resources/db/migration/V{n}__mo_ta.sql`); `spring.jpa.hibernate.ddl-auto=validate`. Khoá chính UUID. Test tích hợp dùng Testcontainers.

## Hệ quả
- Migration chỉ thêm, không sửa file đã merge.
- Không lưu trạng thái ván đang chơi trong Postgres (xem 0003); chỉ ghi khi ván kết thúc.

## Phương án đã cân nhắc
- MySQL: tương đương, team chọn Postgres vì JSONB và tính năng phong phú hơn.
- Liquibase: mạnh hơn nhưng SQL thuần với Flyway dễ đọc hơn.
