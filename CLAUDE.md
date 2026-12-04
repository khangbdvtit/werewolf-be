# werewolf-be

Backend game Ma Sói. Trả lời người dùng bằng tiếng Việt.

## Lệnh

```powershell
docker compose up -d postgres redis   # cần Docker Desktop đang chạy
.\mvnw.cmd spring-boot:run            # http://127.0.0.1:8080/actuator/health
.\mvnw.cmd verify                     # test; *IntegrationTest cần Docker (Testcontainers), không có Docker thì bị skip
```

Máy này hay lỗi `Unable to establish loopback connection` khi chạy app/test: đặt `JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/khong-ton-tai` rồi chạy lại.

## Quy ước bắt buộc

- Hợp đồng trước, code sau: đổi API/sự kiện thì sửa `docs/api/*` trong cùng thay đổi.
- Luật game chỉ ghi ở `docs/GAME_RULES.md`; code lệch luật là bug, luật chưa rõ thì hỏi, không tự quyết.
- `GameEngine` thuần (không Spring/Redis); mọi thay đổi trạng thái một phòng chạy trong `RoomLocks`.
- `room` không import `game`; gọi sang game qua `GameHooks`.
- Không bao giờ gửi vai người khác qua `/topic`; thông tin riêng đi `/user/queue/events`.
- Flyway: chỉ thêm file migration mới, không sửa file đã merge.
- Lỗi REST trả ProblemDetail có `code` ổn định (bảng mã ở `docs/api/REST.md`).
- Conventional Commits. Hiện tại (Kam, 04/12) làm và commit thẳng trên `main` cho tới khi có lệnh mới. Push chỉ khi được bảo.
- Thư mục của vai khác (xem `docs/TEAM.md`): `docs/qa/` thuộc QA, `infra/`, `docker-compose.yml`, `.github/` thuộc RTC/Infra.

## Việc nào đọc gì

| Việc | Đọc |
|---|---|
| Luật chơi, vai, pha, thắng thua | `docs/GAME_RULES.md` |
| Endpoint REST, mã lỗi, kiểu dữ liệu | `docs/api/REST.md` |
| Sự kiện/hành động STOMP, snapshot | `docs/api/WEBSOCKET.md` |
| Package, phụ thuộc, bảo mật | `docs/ARCHITECTURE.md` |
| Vì sao chọn công nghệ X | `docs/adr/` |
| Ai sở hữu thư mục nào, quy trình | `docs/TEAM.md` |
| LiveKit, TURN, cổng, CI | `infra/README.md` |
| Test case theo luật | `docs/qa/` |
