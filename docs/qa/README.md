# QA — Chiến lược kiểm thử MVP Ma sói

Thư mục này do QA sở hữu. Các file:

| File | Nội dung |
|---|---|
| [README.md](README.md) | Chiến lược kiểm thử (file này) |
| [acceptance-criteria.md](acceptance-criteria.md) | Tiêu chí nghiệm thu MVP theo tính năng |
| [game-rules-test-cases.md](game-rules-test-cases.md) | Test case luật chơi: vai trò, bỏ phiếu, điều kiện thắng, mất kết nối |
| [room-lobby-test-cases.md](room-lobby-test-cases.md) | Test case phòng, mật khẩu, số lượng vai, thời gian pha, chat, khán giả, lời dẫn, luồng màn hình và lưới thẻ |
| [definition-of-done.md](definition-of-done.md) | Definition of Done + checklist review PR |

## 1. Nguyên tắc

- **Server là nguồn sự thật.** Mọi luật chơi (vai trò, phase, phiếu, thắng/thua) được kiểm ở BE. FE chỉ hiển thị; test FE không lặp lại luật.
- **Engine luật chơi là code thuần** (không Spring, không DB, không thời gian thật) để unit test nhanh và tất định. Đồng hồ và random được inject (`Clock`, `RandomGenerator` có seed).
- **Không lộ thông tin bí mật.** Mỗi test về state gửi xuống client phải kiểm rằng người chơi không nhận được vai trò/hành động đêm của người khác.
- **Kim tự tháp:** nhiều unit, vừa integration, ít E2E. Mục tiêu thời gian CI: unit < 1 phút, integration < 5 phút, E2E < 10 phút.

## 2. Các tầng kiểm thử

### 2.1 Unit (BE: JUnit 5 + AssertJ; FE: Vitest + React Testing Library)

| Đối tượng | Bao phủ |
|---|---|
| Game engine (phase machine, hành động vai trò, đếm phiếu, điều kiện thắng) | ≥ 90% line + branch. Mọi case trong `game-rules-test-cases.md` có test tương ứng, đặt tên theo ID (vd `GR_VOTE_03`). |
| Phân vai | `RandomGenerator` có seed được inject (production dùng `SecureRandom`); property test (jqwik) cho 8–20 người: số sói `floor(n/4)`, mỗi người đúng 1 vai. |
| Room service (tạo phòng, mã phòng, giới hạn người) | ≥ 80% |
| Parser ô tìm kiếm (ID hoặc link) | Bảng input/output đầy đủ (xem AC-SEARCH). Có ở cả FE và BE nếu cả hai parse. |
| FE: reducer/store state game, hook WebSocket | Kiểm các event server → UI state; không test CSS. |

### 2.2 Integration (Spring Boot Test + Testcontainers)

- Container thật: **PostgreSQL** và **Redis** (cùng major version với production). Không dùng H2.
- Dùng `@SpringBootTest(webEnvironment = RANDOM_PORT)` + một base class dùng chung container (singleton container) để tránh khởi động lại mỗi class.
- Phạm vi:
  - REST API: auth (Google token giả lập qua mock JWKS / WireMock), guest, tạo/tham gia/rời phòng, lookup mã/link. (Mời qua email: sau MVP.)
  - WebSocket/STOMP (`/ws`, `/topic/rooms/{code}`, `/user/queue/events`): nhiều client test cùng kết nối 1 phòng, chơi hết 1 ván với seed cố định, kiểm từng client chỉ nhận đúng event được phép.
  - Migration DB (Flyway/Liquibase) chạy sạch từ đầu trên DB rỗng.
  - Redis: state phòng sống sót khi một instance BE restart (nếu thiết kế có hỗ trợ), TTL phòng rỗng.
  - LiveKit: chỉ test việc **cấp token và cập nhật quyền** (publish/subscribe đúng bảng âm thanh ở GAME_RULES §5, xem GR_AUDIO). Không test media trong integration.

### 2.3 E2E (Playwright, TypeScript, nằm ở repo werewolf-fe)

- Chạy với BE thật + Postgres + Redis qua docker compose; LiveKit dùng `livekit-server --dev` trong container.
- Google login: trong môi trường test bật profile `e2e` cho phép đăng nhập bằng test-user (không gọi Google thật). Có thêm 1 smoke test thủ công với Google thật trước mỗi release.
- Nhiều người chơi = nhiều `browser.newContext()` trong cùng test (mỗi context 1 người). Ván 8 người chạy được trong 1 worker.
- Media: Chromium với `--use-fake-ui-for-media-stream --use-fake-device-for-media-stream`; chỉ kiểm có track audio kết nối (MVP không có video) và tắt mic khi chết/ban đêm, không kiểm chất lượng.
- Bộ E2E MVP (tối thiểu):
  1. Guest tạo phòng → copy link → người thứ 2 vào bằng link.
  2. Vào phòng bằng mã ID qua ô tìm kiếm; bằng link dán vào ô tìm kiếm.
  3. Đăng nhập Google (mock) → tạo phòng → sao chép mã phòng → người khác vào bằng mã.
  4. 8 người chơi hết 1 ván tới khi có phe thắng (seed cố định).
  5. 1 người reload trang giữa đêm → quay lại đúng phòng, đúng vai, đúng phase.
  6. Chủ phòng rời phòng khi đang ở lobby → quyền chủ phòng chuyển cho người khác.
  7. Host tắt `revealRoleOnDeath` → người bị loại không lộ vai; hết ván lộ toàn bộ.
  8. 1 người bấm "Rời ván" giữa ván → mọi người thấy người đó chết (`LEFT`).
- Chạy trên Chromium mỗi PR; Firefox + WebKit + viewport mobile mỗi đêm (nightly).

### 2.4 Load test (k6, hoặc Gatling nếu BE muốn giữ trong JVM)

Mục tiêu: chứng minh BE chịu được **phòng 20 người** và nhiều phòng song song.

| Kịch bản | Tải | Ngưỡng đạt |
|---|---|---|
| L1 — Một phòng đầy | 20 client WebSocket chơi hết 1 ván bằng bot | 0 lỗi; p95 độ trễ broadcast event < 200 ms |
| L2 — Nhiều phòng | 50 phòng × 20 người = 1.000 kết nối WS, chạy 15 phút | p95 broadcast < 300 ms, lỗi < 0,1%, CPU BE < 70%, không rò rỉ bộ nhớ (heap ổn định sau GC) |
| L3 — Dồn vào phòng | 20 người join cùng lúc 1 phòng | Đúng 20 người vào, người 21 bị từ chối rõ ràng, không vượt giới hạn |
| L4 — Bão reconnect | 30% client ngắt và nối lại cùng lúc | Tất cả nhận lại đúng state trong < 3 s |
| L5 — Media (tách riêng) | 1 phòng LiveKit 20 người, bot publish audio (LiveKit `lk load-test`) | Theo dõi CPU/băng thông SFU; ghi số liệu làm baseline, chưa chặn release |

- Bot chơi dùng chung client protocol với FE (hoặc gọi trực tiếp STOMP); đặt trong `load-tests/` (BE quyết định vị trí cuối cùng).
- L1 chạy mỗi PR đụng tới WebSocket/game engine; L2–L4 chạy nightly hoặc trước release.

### 2.5 Kiểm thử thủ công / thăm dò (trước mỗi demo)

- 1 buổi chơi thật 8+ người trên thiết bị khác nhau (laptop, Android, iPhone Safari), mạng 4G.
- Checklist: tiếng/hình, chuyển phase rõ ràng, người chết không nói được, màn hình kết quả.

## 3. Môi trường & dữ liệu

| Môi trường | Dùng cho |
|---|---|
| Local (docker compose) | Dev + integration + E2E |
| CI (GitHub Actions) | Unit + integration + E2E Chromium + L1 |
| Staging | Nightly đa trình duyệt, L2–L5, smoke Google login thật |

- Dữ liệu test: tạo qua API/fixture trong từng test, không phụ thuộc thứ tự test. Không dùng dữ liệu người dùng thật.
- Mọi random trong game nhận seed từ config để tái hiện lỗi; log seed khi test thất bại.

## 4. Quản lý lỗi

| Mức | Định nghĩa | Xử lý |
|---|---|---|
| S1 | Ván không thể tiếp tục, lộ vai trò, mất dữ liệu, lỗ hổng bảo mật | Chặn merge/release, sửa ngay |
| S2 | Luật chơi sai, tính năng MVP hỏng nhưng có cách vòng | Sửa trước release |
| S3 | Lỗi hiển thị, trải nghiệm | Đưa vào backlog |

Mỗi bug luật chơi khi sửa phải kèm 1 test tái hiện (regression test) có ID trong `game-rules-test-cases.md`.

## 5. Tài liệu nguồn

- Luật chơi & state machine: [`docs/GAME_RULES.md`](../GAME_RULES.md). Vai: Dân, Sói, Sói nguyền, Tiên tri, Bảo vệ, Phù thủy, Thợ săn, Pháp sư câm lặng. Có chế độ quản trò (Tự động / người / bốc thăm).
- Kiến trúc & giao thức: [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md), [`docs/api/`](../api/) — STOMP over WebSocket (ADR-0004), mã phòng (ADR-0009).
- Phòng 8–20 người; thời gian mỗi pha cấu hình được (`nightSeconds`, `discussionSeconds`, `voteSeconds`). Môi trường test cần cho phép hạ số người tối thiểu để chạy nhanh.

Trạng thái luật (xem đầu `game-rules-test-cases.md`):
- Luật đồng bộ tới commit 0589f58. Không còn điểm ❔ mở. Người bị câm không được bỏ phiếu (Kam chốt).
