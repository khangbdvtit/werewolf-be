# Deploy backend lên Oracle Cloud Always Free

Mô hình: **frontend trên Vercel**, **backend + Postgres + Redis + Caddy trên một VPS Oracle** (Ubuntu, ARM `VM.Standard.A1.Flex`), tên miền **DuckDNS** trỏ về VPS, Caddy tự lấy chứng chỉ HTTPS. Voice dùng **LiveKit Cloud** (không chạy LiveKit trên VPS).

Các file dùng: `Dockerfile` (gốc repo), `deploy/docker-compose.prod.yml`, `deploy/Caddyfile`, `deploy/.env.example`.

> **Backend chỉ chạy một bản.** Timer của ván, trạng thái online và broker STOMP nằm trong bộ nhớ JVM. Không chạy 2 container backend, không đặt sau load balancer nhiều node. Khởi động lại backend giữa ván: ván được khôi phục từ Redis, người chơi tự kết nối lại.

Trong hướng dẫn, thay `ten-cua-ban.duckdns.org` bằng tên miền của bạn, `ten-app.vercel.app` bằng địa chỉ Vercel.

## 1. Tạo VPS

1. Oracle Cloud Console → **Compute → Instances → Create instance**.
2. Image: **Canonical Ubuntu 24.04** (hoặc 22.04). Shape: **Ampere → VM.Standard.A1.Flex**, ví dụ 2 OCPU + 12 GB RAM (Always Free cho tới 4 OCPU/24 GB tổng). Báo "Out of capacity" thì thử lại sau hoặc đổi Availability Domain.
3. **Add SSH keys**: chọn "Generate a key pair" và tải **private key** về (hoặc dán public key có sẵn của bạn).
4. Tạo xong, ghi lại **Public IP address**. Muốn IP không đổi khi tạo lại máy: Networking → Reserved public IPs.

### Mở cổng 80/443 ở tầng mạng Oracle

Instance → Subnet → **Security List** (Default) → **Add Ingress Rules**:

| Source CIDR | Protocol | Destination port |
|---|---|---|
| `0.0.0.0/0` | TCP | `80` |
| `0.0.0.0/0` | TCP | `443` |
| `0.0.0.0/0` | UDP | `443` (HTTP/3, không bắt buộc) |

Cổng 22 (SSH) đã mở sẵn. **Không** mở 5432, 6379, 8080.

## 2. Trỏ DuckDNS về VPS

Vào duckdns.org, đăng nhập, tạo subdomain (vd. `ten-cua-ban`), điền **current ip** = Public IP của VPS → **update ip**. Kiểm tra trên máy bạn:

```powershell
Resolve-DnsName ten-cua-ban.duckdns.org
```

## 3. SSH vào máy

Trên Windows (PowerShell), với private key đã tải:

```powershell
icacls .\ssh-key.key /inheritance:r /grant:r "$($env:USERNAME):(R)"
ssh -i .\ssh-key.key ubuntu@<PUBLIC_IP>
```

Mọi lệnh bên dưới chạy **trên VPS**.

## 4. Mở cổng trong firewall của Ubuntu (Oracle chặn mặc định)

Image Ubuntu của Oracle có sẵn luật `iptables` chặn mọi cổng trừ 22, nên mở Security List thôi là chưa đủ:

```bash
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p udp --dport 443 -j ACCEPT
sudo netfilter-persistent save
```

Không dùng `ufw` song song với các luật này.

## 5. Cài Docker

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl git
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER
exit   # đăng xuất rồi SSH lại để nhóm docker có hiệu lực
```

SSH lại, kiểm tra: `docker run --rm hello-world` và `docker compose version`.

## 6. Lấy code

Repo private: tạo **deploy key** chỉ đọc (GitHub repo → Settings → Deploy keys) hoặc Personal Access Token chỉ đọc.

```bash
ssh-keygen -t ed25519 -f ~/.ssh/werewolf_deploy -N ""
cat ~/.ssh/werewolf_deploy.pub        # dán vào GitHub → Deploy keys (không tick write)
cat >> ~/.ssh/config <<'CFG'
Host github.com
  IdentityFile ~/.ssh/werewolf_deploy
CFG
git clone git@github.com:khangbdvtit/werewolf-be.git
cd werewolf-be
```

Không muốn dùng git: từ máy bạn `scp -i .\ssh-key.key -r .\werewolf-be ubuntu@<PUBLIC_IP>:~/` (bỏ thư mục `target/` và file `.env`).

## 7. Cấu hình

```bash
cd ~/werewolf-be/deploy
cp .env.example .env
nano .env
```

Điền theo chú thích trong file. Tạo chuỗi ngẫu nhiên cho `JWT_SECRET`, `DB_PASSWORD`, `REDIS_PASSWORD`:

```bash
openssl rand -base64 48
```

- `APP_CORS_ORIGINS`: đúng địa chỉ Vercel, có `https://`, không có `/` cuối. Áp dụng cho cả REST và WebSocket. Preview deploy của Vercel có địa chỉ khác, muốn dùng thì thêm vào, phân cách bằng dấu phẩy.
- `JWT_SECRET` dùng khoá **mới** cho production, không dùng lại khoá ở máy dev.
- `deploy/.env` đã nằm trong `.gitignore`. Giữ quyền đọc riêng: `chmod 600 .env`.

## 8. Chạy

```bash
cd ~/werewolf-be/deploy
docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml ps
```

Lần đầu build mất vài phút (tải dependency Maven). Khi `backend` là `healthy`, Caddy tự xin chứng chỉ. Kiểm tra từ máy bạn:

```powershell
curl https://ten-cua-ban.duckdns.org/actuator/health
```

Kết quả `{"status":"UP",...}` là xong.

## 9. Nối frontend và Google

- **Vercel** (Project → Settings → Environment Variables): URL API và WebSocket của frontend trỏ về `https://ten-cua-ban.duckdns.org` và `wss://ten-cua-ban.duckdns.org/ws` (tên biến xem README của werewolf-fe), `VITE_GOOGLE_CLIENT_ID` = Client ID. Đổi biến xong phải **Redeploy**.
- **Google Cloud Console** → Credentials → OAuth client: thêm `https://ten-app.vercel.app` vào **Authorized JavaScript origins**. App còn ở chế độ Testing thì người chơi phải nằm trong **Test users**.
- **LiveKit Cloud**: điền `LIVEKIT_URL`, key, secret vào `deploy/.env`.

## 10. Vận hành

Mọi lệnh chạy trong `~/werewolf-be/deploy`. Đặt alias cho gọn:

```bash
echo "alias dc='docker compose -f ~/werewolf-be/deploy/docker-compose.prod.yml'" >> ~/.bashrc && source ~/.bashrc
```

| Việc | Lệnh |
|---|---|
| Xem log backend | `dc logs -f --tail=200 backend` |
| Log Caddy (lỗi chứng chỉ) | `dc logs -f caddy` |
| Trạng thái | `dc ps` |
| Khởi động lại backend | `dc restart backend` |
| Dừng tất cả (giữ dữ liệu) | `dc down` |

**Cập nhật bản mới:**

```bash
cd ~/werewolf-be && git pull
dc up -d --build backend
```

Flyway tự chạy migration khi backend khởi động. Đổi `deploy/.env` thì chạy `dc up -d` để container nhận giá trị mới.

**Backup Postgres** (tài khoản, refresh token; ván đang chơi nằm ở Redis, không cần backup):

```bash
mkdir -p ~/backups
docker compose -f ~/werewolf-be/deploy/docker-compose.prod.yml exec -T postgres \
  pg_dump -U werewolf werewolf | gzip > ~/backups/werewolf-$(date +%F).sql.gz
```

Tự động mỗi đêm lúc 3 giờ, giữ 14 bản (`crontab -e`, thêm một dòng):

```
0 3 * * * docker compose -f /home/ubuntu/werewolf-be/deploy/docker-compose.prod.yml exec -T postgres pg_dump -U werewolf werewolf | gzip > /home/ubuntu/backups/werewolf-$(date +\%F).sql.gz && ls -1t /home/ubuntu/backups/*.sql.gz | tail -n +15 | xargs -r rm
```

Backup nằm trên cùng VPS: thỉnh thoảng tải về máy bạn (`scp -i .\ssh-key.key ubuntu@<PUBLIC_IP>:~/backups/* .`).

**Khôi phục:**

```bash
gunzip -c ~/backups/werewolf-YYYY-MM-DD.sql.gz | dc exec -T postgres psql -U werewolf -d werewolf
```

(Khôi phục vào database trống: `dc down`, `docker volume rm werewolf-prod_pgdata`, `dc up -d postgres`, chạy lệnh trên, rồi `dc up -d`.)

## 11. Lỗi thường gặp

| Triệu chứng | Nguyên nhân thường gặp |
|---|---|
| `curl` tới tên miền bị timeout | Thiếu Ingress Rule ở Security List hoặc thiếu luật `iptables` (bước 1, 4) |
| Caddy log `challenge failed` | DuckDNS chưa trỏ đúng IP, hoặc cổng 80 bị chặn (Let's Encrypt cần cổng 80) |
| Trình duyệt báo lỗi CORS / WebSocket bị từ chối | `APP_CORS_ORIGINS` sai (thiếu `https://`, thừa `/`, sai tên Vercel); sửa xong `dc up -d` |
| Đăng nhập Google 401 | Log backend có dòng `Google ID token rejected: ...`; thường do Client ID ở Vercel khác `GOOGLE_CLIENT_ID`, hoặc `APP_AUTH_GOOGLE_MOCK` chưa là `false` (log `Google login mode: MOCK`) |
| `backend` mãi `unhealthy` | `dc logs backend`: sai mật khẩu DB/Redis, `JWT_SECRET` < 32 ký tự |
| Máy bị thu hồi | Tài khoản Always Free không dùng lâu có thể bị Oracle thu hồi; giữ backup ở máy bạn |
