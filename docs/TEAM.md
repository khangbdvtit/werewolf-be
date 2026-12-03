# Team, vai trò và quyền sở hữu

## Vai trò

| Vai | Trách nhiệm chính |
|---|---|
| **Tech Lead / Architect** | Kiến trúc, ADR, hợp đồng API, luật game; review mọi PR đụng hợp đồng hoặc nhiều feature; gỡ vướng giữa các vai. |
| **Backend** | Spring Boot: auth, user, room, game engine, rtc token; migration Flyway; test đơn vị + tích hợp (Testcontainers). |
| **Frontend** | React app: màn hình, gọi REST, client STOMP, tích hợp LiveKit; test component + store. |
| **RTC / Infra** | LiveKit, TURN, docker-compose, CI/CD, môi trường; đặc tả quy tắc quyền mic cho BE hiện thực. |
| **QA** | Test plan, test case theo luật game và hợp đồng API; e2e (Playwright); kiểm thử nhiều người chơi. |
| **UI/UX Designer** | Luồng màn hình, design tokens, thành phần UI, trạng thái theo pha (đêm/ngày). |

## Agent Claude Code

Mỗi vai là một subagent (`.claude/agents/*.md`), đặt ở repo nơi vai đó làm việc chính:

| Agent | Repo | Model | Lý do chọn model |
|---|---|---|---|
| `tech-lead` | werewolf-be | opus | Quyết định kiến trúc, review cắt ngang: cần suy luận sâu nhất |
| `backend` | werewolf-be | sonnet | Viết code nhiều, cần nhanh và chính xác |
| `rtc-infra` | werewolf-be | sonnet | Cấu hình + CI, khối lượng vừa |
| `qa` | werewolf-be | sonnet | Đối chiếu luật/hợp đồng, viết test |
| `frontend` | werewolf-fe | sonnet | Viết code nhiều |
| `designer` | werewolf-fe | sonnet | Đặc tả UI, tokens |

Đổi model: sửa dòng `model:` trong file agent.

## Quyền sở hữu thư mục

Chủ sở hữu duyệt mọi thay đổi trong thư mục của mình. Người khác muốn sửa thì mở PR và tag chủ sở hữu.

### werewolf-be
| Đường dẫn | Chủ sở hữu |
|---|---|
| `docs/` (trừ `docs/qa/`) | Tech Lead |
| `docs/qa/` | QA |
| `src/main/java/**`, `src/main/resources/**`, `pom.xml`, `mvnw*`, `.mvn/`, `.env.example`, `README.md` | Backend |
| `src/main/java/**/rtc/**` | Backend viết, RTC/Infra review |
| `src/test/**` | Backend (QA đóng góp test tích hợp theo test plan) |
| `docker-compose.yml`, `infra/`, `.github/` | RTC/Infra |

### werewolf-fe
| Đường dẫn | Chủ sở hữu |
|---|---|
| `src/**` (trừ dưới) , `package.json`, cấu hình Vite/TS | Frontend |
| `src/styles/tokens*`, `docs/design/` | UI/UX Designer |
| `e2e/` | QA |
| `.github/` | RTC/Infra |

## Quy trình

- **Hợp đồng trước, code sau**: thay đổi API/sự kiện → PR sửa `docs/api/*` → Tech Lead duyệt → BE và FE cùng làm. Không merge code lệch hợp đồng.
- **Luật game**: chỉ ghi ở `docs/GAME_RULES.md`. QA viết test case từ đó; có mâu thuẫn thì hỏi Tech Lead, không tự quyết trong code.
- **Quyết định kiến trúc mới** → ADR mới trong `docs/adr/`.
- **Branch**: `feat/<feature>-<mô-tả>`, `fix/...`, `chore/...`. PR nhỏ, có mô tả và cách test. CI xanh mới merge. `main` luôn chạy được.
- **Commit**: Conventional Commits (`feat(room): add lookup endpoint`).
- **Definition of Done**: code + test + cập nhật docs liên quan + CI xanh + được chủ sở hữu duyệt.
- **Daily**: mỗi vai báo hôm qua/hôm nay/vướng gì; vướng liên vai thì Tech Lead xử lý ngay sau daily.

## Thứ tự làm MVP (gợi ý)

1. Skeleton BE + FE + docker-compose + CI (đang làm).
2. Auth (Google + guest) end-to-end.
3. Room: tạo, lookup, join/leave, lobby realtime qua STOMP.
4. Game engine thuần + test (BE), store + màn hình pha (FE) song song theo hợp đồng.
5. LiveKit: vào phòng voice, rồi quyền theo pha.
6. Mời qua email, hoàn thiện, test nhiều người.
