# Hạ tầng (RTC / Infra)

Chủ sở hữu: RTC/Infra. Liên quan: [ADR-0006](../docs/adr/0006-livekit-sfu-turn.md), [GAME_RULES §5](../docs/GAME_RULES.md).

## 1. Dev local

```bash
docker compose up -d
docker compose ps        # postgres, redis healthy; livekit running
```

| Dịch vụ | Cổng host | Ghi chú |
|---|---|---|
| PostgreSQL 16 | 5432 | db/user/pass: `werewolf` |
| Redis 7 | 6379 | AOF bật |
| LiveKit | 7880 (HTTP + WS signaling) | `LIVEKIT_URL=ws://localhost:7880` |
| LiveKit | 7881/tcp, 7882/udp | Media WebRTC |
| BE (ngoài compose) | 8080 | `./mvnw spring-boot:run` |
| FE (ngoài compose) | 5173 | `npm run dev` |

Khoá LiveKit dev nằm trong `infra/livekit.yaml` (`devkey` / secret) và phải khớp `.env.example`. Xoá dữ liệu: `docker compose down -v`.

## 2. Ánh xạ phòng game ↔ LiveKit

Mỗi phòng game có **hai** LiveKit room. Mọi quyền do BE đặt qua LiveKit server API (`RoomService.UpdateParticipant`, `RemoveParticipant`); client không tự quyết, nên client bị sửa cũng không nghe lén được.

| LiveKit room | Ai có token | Mục đích |
|---|---|---|
| `room-{code}` | Mọi thành viên phòng | Kênh chung (ngày, lobby) |
| `room-{code}-wolves` | Sói và quản trò là người, cấp khi ván bắt đầu | Kênh Sói ban đêm |

- `identity` = `userId`, `name` = `displayName`. Token hạn 6 giờ, grant `roomJoin` cho đúng một room.
- `canPublishData = false` ở mọi room (chat đi qua STOMP).
- Token kênh Sói trả về trong `POST /rooms/{code}/rtc-token` (`wolfRoom`, chỉ khi người gọi là Sói và đang trong ván). FE Sói mở hai `Room` của `livekit-client`.

### Quyền theo pha (BE `rtc` lắng nghe `PhaseChangedEvent`)

`pub` = `canPublish`, `sub` = `canSubscribe`.

| Pha | `room-{code}`: người sống | `room-{code}`: người chết / khán giả | `room-{code}-wolves`: Sói sống | Sói chết |
|---|---|---|---|---|
| LOBBY | pub+sub | — | (chưa có) | — |
| ROLE_REVEAL | pub+sub | — | không pub, không sub | — |
| NIGHT | **không pub, không sub** | không pub, không sub | **pub+sub** | xoá khỏi room |
| DAY_ANNOUNCE, DAY_DISCUSSION, DAY_VOTE, VOTE_RESULT | pub+sub (người bị Pháp sư câm: **chỉ sub**) | sub | không pub, không sub | xoá khỏi room |
| ENDED | pub+sub (mọi người) | pub+sub | xoá room | — |

Quản trò là người: pub+sub ở `room-{code}` mọi pha (ban đêm người khác bị khoá sub nên không ai nghe được quản trò ở kênh chung), và có token `room-{code}-wolves` với pub+sub mọi pha. Chỉ audio: token cấp `canPublishSources = [MICROPHONE]`.

Hành vi cần xác nhận khi hiện thực (QA + RTC kiểm thử): thu hồi `canPublish` làm LiveKit gỡ track đang phát; thu hồi `canSubscribe` dừng forward media ngay. Nếu không đúng như mong đợi, BE gọi thêm `MutePublishedTrack` cho từng track.

Thứ tự khi vào `NIGHT`: khoá `room-{code}` trước, rồi mới mở kênh Sói, để không có khoảng thời gian Sói nói mà dân còn nghe.

FE tự tắt mic UI theo `PHASE_CHANGED` chỉ để trải nghiệm mượt; nguồn sự thật vẫn là quyền server.

## 3. TURN và production

Dev không cần TURN (cùng máy). Production:

- LiveKit trên VM có IP public (hoặc host network), `rtc.use_external_ip: true`, mở UDP `50000–60000` (hoặc `udp_port` mux) và TCP `7881`.
- Bật **TURN tích hợp của LiveKit** (khuyến nghị, ít vận hành hơn coturn):
  ```yaml
  turn:
    enabled: true
    domain: turn.<domain>
    tls_port: 5349        # hoặc 443 nếu có IP riêng cho TURN; xuyên được firewall công ty
    udp_port: 3478
    cert_file / key_file  # hoặc TLS terminate ở load balancer L4
  ```
- Signaling qua `wss://livekit.<domain>` sau reverse proxy có TLS (Caddy/Nginx), HTTP/1.1 Upgrade.
- Khoá API production lấy từ secret manager, không commit. Khi chạy nhiều node LiveKit cần Redis riêng cho LiveKit.
- Ước lượng: 20 người, chỉ audio (Opus ~32 kbps) ≈ 20 × 19 luồng xuống/phòng ≈ 12 Mbps/phòng; một VM 4 vCPU chịu vài chục phòng như vậy. Đo thật trước khi chọn cấu hình.

## 4. CI

- `werewolf-be/.github/workflows/ci.yml`: JDK 21, `./mvnw verify` (Testcontainers chạy được trên runner Ubuntu có Docker), kiểm tra `docker compose config`.
- `werewolf-fe/.github/workflows/ci.yml`: Node 22, `npm ci`, lint, format check, typecheck, test, build.
- Chưa có CD: bổ sung khi chọn nơi deploy.
