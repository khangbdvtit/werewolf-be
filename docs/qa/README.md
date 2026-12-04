# QA — Chiến lược kiểm thử MVP Ma sói

| File | Nội dung |
|---|---|
| [acceptance-criteria.md](acceptance-criteria.md) | Tiêu chí nghiệm thu theo tính năng (`AC-*`) |
| [game-rules-test-cases.md](game-rules-test-cases.md) | Luật chơi: chia vai, quản trò, vai trò, bỏ phiếu, thắng thua, mất kết nối, âm thanh, bảo mật (`GR_*`) |
| [room-lobby-test-cases.md](room-lobby-test-cases.md) | Phòng, mật khẩu, số lượng vai, thời gian pha, chat, khán giả, lời dẫn, luồng màn hình, lưới thẻ |
| [definition-of-done.md](definition-of-done.md) | Definition of Done + checklist review PR |

Nguồn luật: `../GAME_RULES.md`, `../api/`. Test đặt tên theo ID case (vd `GR_VOTE_03_...`). Bug luật chơi khi sửa phải kèm regression test có ID.

## 1. Nguyên tắc

- **Server là nguồn sự thật.** Luật chơi chỉ kiểm ở BE; test FE không lặp lại luật.
- **Engine thuần, tất định:** không Spring/DB/thời gian thật; `Clock` và `RandomGenerator` có seed được inject. Log seed khi test fail.
- **Không lộ thông tin bí mật:** mọi test về dữ liệu gửi xuống client kiểm cả việc người chơi không nhận thứ không được biết.
- **Kim tự tháp:** CI unit < 1 phút, integration < 5 phút, E2E < 10 phút.

## 2. Các tầng kiểm thử

| Tầng | Công cụ | Phạm vi |
|---|---|---|
| Unit BE | JUnit 5, AssertJ, jqwik | Game engine ≥ 90% line + branch (mọi case `GR_*`); chia vai (property test 8–20 người, đúng `roleCounts`); room service ≥ 80%; parser ô tìm kiếm |
| Unit FE | Vitest, React Testing Library | Store/reducer theo event server, hook WebSocket, parser ô tìm kiếm |
| Integration | Spring Boot Test + Testcontainers (PostgreSQL, Redis thật, không H2; singleton container) | REST (auth mock Google, khách, phòng, lookup); STOMP nhiều client chơi hết 1 ván, kiểm từng client chỉ nhận event được phép; Flyway chạy sạch trên DB rỗng; TTL Redis; cấp token/quyền LiveKit (không test media) |
| E2E | Playwright (repo werewolf-fe), BE + Postgres + Redis qua docker compose, `livekit-server --dev` | Mỗi người chơi 1 `browser.newContext()`; Chromium fake media (chỉ kiểm có track audio và tắt mic đúng lúc) |
| Load | k6 (hoặc Gatling) | Bảng §2.2 |
| Thủ công | Thiết bị thật, 4G | Trước mỗi demo: ván 8+ người trên laptop, Android, iPhone Safari; tiếng, chuyển pha, người chết/câm không nói được, TURN |

### 2.1 Bộ E2E tối thiểu

1. Khách tạo phòng → copy link → người thứ 2 vào bằng link.
2. Vào bằng mã và bằng link dán vào ô tìm kiếm; phòng có mật khẩu.
3. Google (mock) tạo phòng, đặt số lượng vai → 8 người lật thẻ (`PICK`) → chơi tới khi có phe thắng (seed cố định) → về lobby.
4. Reload giữa đêm → đúng phòng, vai, pha.
5. Chủ phòng rời lobby → chuyển quyền chủ phòng.
6. Tắt `revealRoleOnDeath` → người bị loại không lộ vai; hết ván lộ toàn bộ.
7. Rời ván giữa chừng → mọi người thấy người đó chết; vào lại thành khán giả.
8. Lưới thẻ ở 320 / 768 / 1440 px (1 → 4 cột).

Chromium mỗi PR; Firefox, WebKit, viewport mobile mỗi đêm.

### 2.2 Load test

| Kịch bản | Tải | Ngưỡng |
|---|---|---|
| L1 Một phòng đầy | 20 client WS chơi hết 1 ván bằng bot | 0 lỗi; p95 broadcast < 200 ms |
| L2 Nhiều phòng | 50 × 20 = 1.000 kết nối, 15 phút | p95 < 300 ms, lỗi < 0,1%, CPU < 70%, heap ổn định |
| L3 Dồn vào phòng | Vượt `maxPlayers` cùng lúc | Đúng số người vào, người thừa nhận `ROOM_FULL` |
| L4 Bão reconnect | 30% client ngắt và nối lại cùng lúc | Nhận lại đúng state < 3 s |
| L5 Media | 1 phòng LiveKit 20 người (`lk load-test`) | Ghi baseline CPU/băng thông, chưa chặn release |

L1 chạy mỗi PR đụng WebSocket/engine; L2–L5 nightly hoặc trước release. Bot dùng cùng protocol STOMP với FE.

## 3. Môi trường

| Môi trường | Dùng cho |
|---|---|
| Local (docker compose) | Dev, integration, E2E |
| CI (GitHub Actions) | Unit, integration, E2E Chromium, L1 |
| Staging | Nightly đa trình duyệt, L2–L5, smoke Google login thật |

Dữ liệu test tạo trong từng test qua API/fixture, không phụ thuộc thứ tự, không dùng dữ liệu thật. Môi trường test cho phép hạ số người tối thiểu để chạy nhanh.

## 4. Mức lỗi

| Mức | Định nghĩa | Xử lý |
|---|---|---|
| S1 | Ván không tiếp tục được, lộ vai, mất dữ liệu, lỗ hổng bảo mật | Chặn merge/release |
| S2 | Luật sai, tính năng MVP hỏng nhưng có cách vòng | Sửa trước release |
| S3 | Hiển thị, trải nghiệm | Backlog |
