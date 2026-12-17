# SDD-005. 배포·운영

| 항목 | 내용 |
|---|---|
| 상태 | 설계 확정, 로컬 검증 완료. 서버는 적재 전용(§5.0)부터, 외부 공개(§5.1)는 이후 |
| 작성일 | 2026-12-16 |
| 범위 | 운영 서버 구성, 앱 컨테이너 정의(Dockerfile·compose), 서버 적재 전용 실행, nginx·HTTPS 공개, 첫 배포·데이터 이관·업데이트 절차 |
| 스택 | OCI `VM.Standard.A1.Flex` (ARM aarch64, 2 OCPU, 12GB), Oracle Linux 9.8, Docker 29 + Compose v5, nginx 1.27, Let's Encrypt (certbot) |
| 상위 결정 | `docs/TRD.md` A3(서버 1대 + compose, API·batch 컨테이너 분리), A9(migrate 는 batch), A14(로컬 compose 는 DB 만) |

---

## 1. 목표 / 비목표

### 목표
- **먼저** 서버에 db·batch 만 띄워 공공데이터 수집 트래픽을 OCI 서버에서 처리하고 데이터를 쌓는다 (외부 노출 없음)
- 조회 API 를 **인터넷에 HTTPS 로 공개**해 Vercel 에 올릴 프론트엔드가 호출할 수 있게 한다
- 서버 1대에 db·batch·api 를 컨테이너로 띄운다 (TRD A3). 같은 서버의 다른 서비스(RAG)와 포트·자원이 충돌하지 않는다
- 2코어 서버를 보호한다: 무거운 중위값 집계가 반복 호출로 몰리지 않게 **응답 캐시 + IP 별 요청 제한**을 둔다
- 업데이트는 `git pull` + 명령 한 줄로 끝난다

### 비목표 (이번 범위 밖, §8 열린 이슈)
- 자체 도메인 (sslip.io 로 대신한다)
- 이미지 레지스트리·CD 자동화 (서버에서 직접 빌드)
- DB 자동 백업, 모니터링·알림
- 서버에서 공공데이터 API 백필 (첫 데이터는 로컬 DB 이관)

---

## 2. 구성

```
인터넷 (Vercel 프론트 → rewrites /api/*)
  │  https://161-33-29-65.sslip.io
  ▼
OCI Security List · firewalld : 80, 443 허용
  │  161.33.29.65 → 사설 IP 10.0.0.14
  ▼
┌─ docker compose (project: ziplog) ──────────────────────────────┐
│ nginx 10.0.0.14:80/443                                          │
│   80  : ACME 검증 + https 리다이렉트                            │
│   443 : TLS 종료 · 캐시 10분 · IP당 10r/s · /api/ 외 404        │
│   │                                                             │
│   ▼                                                             │
│ api :8080 ──────────┐                                           │
│                     ├──► db (postgres 17, 외부 포트 없음)       │
│ batch :8081 ────────┘     ▲ Flyway migrate · 수집 · 정제        │
│   └─ 공공데이터 API (매일 04:00, 1분 폴링)                      │
│ certbot : 12시간마다 인증서 갱신 확인 (볼륨을 nginx 와 공유)    │
└─────────────────────────────────────────────────────────────────┘
```

| 서버 포트 | 사용처 |
|---|---|
| 22 | ssh |
| 100.76.192.86:443 (tailnet) | RAG — `tailscale serve`, tailnet 전용 |
| 127.0.0.1:8080 | RAG web |
| **10.0.0.14:80, 10.0.0.14:443** | **ziplog nginx (인터넷 공개)** |

---

## 3. 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D1 | 운영 서버는 **이미 쓰고 있는 OCI A1.Flex 1대** 에 RAG 와 함께 올린다 | 측정(2026-12-16): 메모리 10GB 중 8.7GB 여유, 부하 0.05. ziplog 전체 실측 약 0.9GB (§7) |
| D2 | 운영 compose 는 **`deploy/compose.yaml`** 에 따로 둔다. 루트 `compose.yaml` 은 로컬 DB 전용 그대로 | TRD A14. 로컬 개발 흐름(bootRun)을 바꾸지 않는다 |
| D3 | 이미지는 **Dockerfile 하나 + build arg `MODULE`** (multi-stage: JDK 빌드 → JRE 실행). 서버에서 `--build` 로 직접 빌드, 레지스트리 없음. 이미지 빌드에서는 테스트를 건너뛴다 | 빌드 단계가 같아 api·batch 가 캐시를 공유한다. ARM 서버에서 빌드하면 아키텍처 문제가 없다. 테스트는 PR CI 가 실제 DB 로 돌린다 |
| D4 | 기동 순서 **db healthy → batch healthy → api**. batch 헬스체크는 `actuator/health` | api 는 `ddl-auto: validate` 라 마이그레이션 전에 뜨면 실패한다. 로컬 검증에서 실제로 `missing table [core.building]` 로 1회 재시작됐다. Flyway 는 컨텍스트 기동 전에 끝나므로 health UP = 스키마 준비 완료 |
| D5 | 외부 공개는 **nginx 가 80/443 을 직접 받는다**. 도메인은 **`161-33-29-65.sslip.io`**, 인증서는 Let's Encrypt | 자체 도메인이 없다. sslip.io 는 이름에 든 IP 로 응답하는 무료 DNS 라 등록 절차가 없다. 검토한 Tailscale Funnel 은 서버 부하를 덜어주지 않고(TLS 는 결국 서버의 tailscaled 가 처리) 주소가 tailnet 이름에 묶여 택하지 않았다 |
| D6 | nginx: **GET 200 응답 10분 캐시**, **IP 별 10r/s (burst 20, 초과 429)**, `/api/` 외 404, 도메인 외 이름(IP 직접 접속 등)은 연결 거부 | 데이터는 하루 한 번(04:00) 바뀐다. 부하의 대부분은 JVM 집계·Postgres 이고 nginx 자체는 약 20MB. 캐시가 api·db 까지 가는 요청을 줄인다 |
| D7 | nginx 포트는 **`PUBLIC_BIND_IP`(사설 IP 10.0.0.14)** 에만 연다 | 서버 443 은 tailscaled 가 tailnet IP 에 이미 잡고 있어 `0.0.0.0:443` 바인드가 실패한다 (실측 `Address already in use`). OCI 공인 IP 는 사설 IP 로 NAT 되므로 외부 접속은 같다 |
| D8 | 프론트는 **Vercel rewrites** 로 `/api/*` 를 백엔드에 넘긴다 → 백엔드에 CORS 설정을 두지 않는다 | 브라우저 입장에서 같은 출처라 CORS 가 필요 없다. 백엔드 주소가 바뀌어도 프론트 설정 한 곳만 고친다. 단 요청 제한의 IP 가 Vercel 서버 IP 가 된다 (O1) |
| D9 | 비밀값은 서버 레포 루트 `.env` (chmod 600). `DB_PASSWORD`·`DOMAIN` 은 **필수** (없으면 compose 가 기동을 거부). db 는 외부 포트를 열지 않는다 | 로컬 기본값 `ziplog/ziplog` 가 운영에 쓰이지 않게 한다 |
| D10 | JVM 힙 상한 api `-Xmx512m`, batch `-Xmx384m`. 앱 컨테이너는 비루트 사용자로 실행 | 같은 서버의 RAG 와 메모리를 나눠 쓴다 |
| D11 | 첫 데이터는 **로컬 DB 를 `pg_dump` → 서버 `pg_restore`** 로 옮긴다. 복원은 **batch 를 띄우기 전에** 한다 | 공공데이터 API 호출 0건. `flyway_schema_history` 도 같이 옮겨지므로 batch 는 이미 적용된 것으로 보고 넘어간다. batch 가 먼저 빈 스키마를 만들면 복원이 충돌한다 |
| D12 | 인증서는 **certbot 컨테이너(webroot 방식)**. nginx 는 기동 스크립트(`40-ziplog-site.sh`)가 인증서 유무를 보고 **bootstrap(80, ACME 검증만) / site(80→443 + API)** 설정을 고른다. 갱신은 certbot 이 12시간마다 확인, nginx 는 6시간마다 reload | 첫 발급 전에는 443 에 쓸 인증서가 없어 nginx 가 뜨지 못하는 닭-달걀 문제를 설정 전환으로 푼다. webroot 방식이라 갱신 때 nginx 를 멈추지 않는다 |
| D13 | 외부 공개용 서비스(nginx·certbot)는 compose **`public` 프로필**에 둔다. 기본 실행은 db·batch(·api)만, 공개는 `--profile public` | 첫 단계는 서버에서 적재만 한다. 공개 설정(`DOMAIN` 등)·방화벽 없이 같은 파일로 적재부터 시작하고, 공개할 때 프로필만 켠다 |
| D14 | 모든 컨테이너 로그는 **서버 journald** 로 보낸다 (`logging.driver: journald`, 태그는 컨테이너 이름). 보관 용량은 journald 의 `SystemMaxUse` 로 제한한다 (§5.5). 로그 수집 서버(Loki·ELK)는 두지 않는다 | 기본 `json-file` 은 재배포로 컨테이너가 바뀌면 이전 로그가 지워지고 용량 제한도 없다. journald 는 서버 OS 에 이미 있어 추가 프로세스·메모리가 없고 `docker compose logs` 도 그대로 쓴다. journald 가 없는 Docker Desktop 에서는 `LOG_DRIVER=json-file` 로 바꾼다 |
| D15 | **api·batch 로그는 서버 폴더 `/home/opc/ziplog/logs/backend` 에 파일로도** 남긴다. 날짜별로 나누고 **30일 지난 파일은 자동 삭제**한다. 설정은 `deploy/compose.yaml` 의 환경 변수(`LOGGING_*`)로만 준다. 앱 컨테이너는 서버 `opc` 와 같은 UID 1000 으로 실행한다 | 파일로 바로 열고 검색할 수 있다. 삭제는 Spring Boot 내장 Logback 이 날짜가 바뀔 때와 기동할 때 하므로 cron·logrotate 가 필요 없다. 로컬 bootRun 은 파일을 만들지 않는다. 두 프로세스가 같은 파일을 쓰면 날짜가 바뀔 때 깨지므로 api·batch 파일을 나누고, 수동 수집 요청(`--collect.request`)은 파일 로그를 끈다. journald(D14)는 db·nginx·certbot 로그와 앱 기동 실패 확인용으로 유지한다 |

---

## 4. 파일

| 파일 | 내용 |
|---|---|
| `deploy/Dockerfile` | `eclipse-temurin:21-jdk` 에서 두 모듈 bootJar → `eclipse-temurin:21-jre` 에 `MODULE` jar 만 복사. 빌드 스크립트를 먼저 복사해 의존성 층을 캐시 |
| `deploy/compose.yaml` | `db`·`batch`·`api` + `public` 프로필의 `nginx`·`certbot`. 레포 루트에서 `--env-file .env` 로 실행. 앱의 `DB_URL` 은 compose 가 `db:5432` 로 덮어쓴다. 로그 설정은 `x-logging` (D14), `x-app-log-*` (D15) |
| `deploy/nginx/base.conf` | http 공통: 요청 제한 zone, 캐시 경로, 로그 형식(`cache=HIT/MISS`) |
| `deploy/nginx/api.locations` | `/api/` 프록시·캐시·제한, HSTS, 나머지 404 |
| `deploy/nginx/site.conf.template` | 인증서 있을 때: 80(ACME + 리다이렉트), 443(TLS + `api.locations`), 기본 서버(연결 거부) |
| `deploy/nginx/bootstrap.conf.template` | 인증서 없을 때: 80 에서 ACME 검증만, 나머지 503 |
| `deploy/nginx/40-ziplog-site.sh` | 위 둘 중 하나를 `${DOMAIN}` 치환해 `conf.d` 에 쓰고, 6시간 reload 루프 시작 |
| `.dockerignore` | `.git`, `.env`, `build`, `docs` 등 제외 |
| `.env.sample` | 운영 전용 변수 `DB_PASSWORD`·`DOMAIN`·`PUBLIC_BIND_IP`·`LOG_DIR` 설명 |

---

## 5. 절차

모든 명령은 서버의 레포 루트(`~/ziplog-BE`)에서 실행한다. 반복 입력을 줄이려고 아래 별칭을 쓴다.

```bash
alias zc='docker compose -f deploy/compose.yaml --env-file .env'
alias zcp='zc --profile public'      # 외부 공개 포함
```

### 5.0 적재 전용 (D13)

먼저 §5.5 의 journald 설정과 로그 폴더 생성을 한 번 해 둔다. 방화벽·도메인 없이 db·batch 만 띄워 서버에서 수집한다. `.env` 에는 API 키 6개와 `DB_PASSWORD` 만 있으면 된다.

```bash
git clone https://github.com/chanjin23/ziplog-BE.git && cd ziplog-BE
cp .env.sample .env && vi .env && chmod 600 .env
zc up -d --build db batch

# 백필 요청 (한 요청 1,000단위 한도 → 종류별로 나눈다. 25개 구 × 36개월 = 900단위)
zc run --rm batch --collect.request=APT_TRADE:ALL:2023-12:2026-11 --collect.reason=초기백필
# APT_RENT, RH_TRADE, RH_RENT, OFFI_TRADE, OFFI_RENT 도 같은 형식

# 진행 확인
zc exec db psql -U ziplog -d ziplog -c "select status, count(*) from raw.collect_job group by 1"
```

나중에 공개할 때는 §5.1 의 0)·2)(DOMAIN·PUBLIC_BIND_IP 추가)·4)~6) 만 하면 된다.

### 5.1 첫 배포 (외부 공개 포함)

```bash
# 0) 방화벽 (한 번만)
#    OCI 콘솔: VCN → 서브넷 → Security List → Ingress 규칙 추가
#      Source 0.0.0.0/0, TCP, 대상 포트 80 / 443 (규칙 2개)
sudo firewall-cmd --permanent --zone=public --add-service=http --add-service=https
sudo firewall-cmd --reload
#    journald 설정·로그 폴더 생성: §5.5 (한 번만)

# 1) 코드
git clone https://github.com/chanjin23/ziplog-BE.git && cd ziplog-BE

# 2) 비밀값: API 키 6개 + DB_PASSWORD, DOMAIN=161-33-29-65.sslip.io, PUBLIC_BIND_IP=10.0.0.14
cp .env.sample .env && vi .env && chmod 600 .env

# 3) DB 만 먼저 띄우고 로컬 덤프 복원 (§5.2) — 데이터 없이 시작하려면 건너뛴다
zc up -d db

# 4) 전체 기동 (ARM 2코어에서 첫 빌드 수 분). nginx 는 인증서가 없어 bootstrap 으로 뜬다
zcp up -d --build
zc logs -f batch        # Flyway 적용(또는 "up to date") → Started 확인

# 5) 인증서 첫 발급 → nginx 재시작하면 site 설정(443)으로 바뀐다
zcp run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
  -d 161-33-29-65.sslip.io --agree-tos --no-eff-email --register-unsafely-without-email
zcp restart nginx

# 6) 확인 (PC 에서)
curl -I https://161-33-29-65.sslip.io/api/meta
```

### 5.2 로컬 데이터 이관 (D11)

```bash
# PC (Git Bash). PowerShell 의 > 리다이렉트는 바이너리를 깨뜨리므로 docker cp 로 꺼낸다
docker exec ziplog-db pg_dump -U ziplog -d ziplog -Fc -f /tmp/ziplog.dump
docker cp ziplog-db:/tmp/ziplog.dump ./ziplog.dump
scp -i <키> ziplog.dump opc@161.33.29.65:~/ziplog-BE/

# 서버 (db 만 떠 있는 상태)
zc cp ziplog.dump db:/tmp/ziplog.dump
zc exec db pg_restore -U ziplog -d ziplog --no-owner /tmp/ziplog.dump
rm ziplog.dump
```

### 5.3 업데이트

```bash
git pull && zcp up -d --build      # 적재 전용이면 zc up -d --build db batch
```

- 새 마이그레이션은 batch 가 기동하며 적용하고, api 는 batch 가 healthy 가 된 뒤 다시 뜬다 (D4)
- nginx 설정만 바꿨으면 `zcp restart nginx`. 캐시를 비우려면 `zcp exec nginx sh -c 'rm -rf /var/cache/nginx/ziplog/*'`

### 5.4 운영 명령

| 목적 | 명령 |
|---|---|
| 상태 | `zc ps` |
| 로그 | `zc logs -f --tail 100 api` (nginx 로그의 `cache=` 로 캐시 적중 확인). 현재 컨테이너의 로그만 나온다 |
| 앱 로그 파일 | `tail -f ~/ziplog/logs/backend/batch.log` (§5.5) |
| 재배포 이전 로그 (db·nginx 등) | `sudo journalctl CONTAINER_NAME=ziplog-nginx-1 --since "2 days ago"` (§5.5) |
| DB 접속 | `zc exec db psql -U ziplog -d ziplog` |
| 인증서 만료일 | `zcp exec certbot certbot certificates` |
| 수동 수집 요청 | `zc run --rm batch --collect.request=ALL:11680:2024-10:2024-10` (등록 후 종료, 상주 batch 가 1분 안에 처리). 대량 호출은 먼저 범위·호출 수를 확인한다 |
| 자원 | `docker stats --no-stream` |

### 5.5 로그 보관 (D14·D15)

#### 앱 로그 파일 (D15)

배포 전에 `opc` 계정으로 폴더를 한 번 만든다. 폴더가 없으면 compose 가 api·batch 기동을 거부하고, 쓰기 권한이 없으면 앱이 기동에 실패한다.

```bash
id -u                                        # 1000 이어야 한다
mkdir -p /home/opc/ziplog/logs/backend       # sudo 를 쓰지 않는다 (root 소유가 되면 앱이 쓰지 못한다)
```

| 파일 | 내용 |
|---|---|
| `api.log`, `batch.log` | 오늘 로그 |
| `api-2026-12-17.0.log`, `batch-2026-12-17.0.log` | 지난 날짜 로그. 하루치가 100MB 를 넘으면 `.1`, `.2` 로 이어진다 |

- 날짜가 바뀐 뒤 **첫 로그가 찍힐 때** 전날 파일로 넘어가고, 이때와 앱 기동 때 30일 지난 파일을 지운다. 다른 이름의 파일은 건드리지 않는다
- 보관 일수·파일 크기는 `deploy/compose.yaml` 의 `x-app-log-env`, 폴더는 `.env` 의 `LOG_DIR` 로 바꾼다
- 수동 수집 요청(`zc run --rm batch --collect.request=…`)의 로그는 터미널에만 나온다. 실제 수집 로그는 상주 batch 가 `batch.log` 에 남긴다

#### journald (D14)

서버에서 한 번만 설정한다. `/var/log/journal` 이 없으면 journald 는 로그를 메모리에만 두어 재부팅하면 사라지므로 영구 저장을 명시한다. 이 설정은 ziplog 만이 아니라 **서버 전체 로그**(RAG·OS 포함)에 적용된다.

```bash
ls -d /var/log/journal; journalctl --disk-usage; df -h /var/log     # 현재 상태 확인

sudo mkdir -p /etc/systemd/journald.conf.d
sudo tee /etc/systemd/journald.conf.d/ziplog.conf <<'CONF'
[Journal]
Storage=persistent
SystemMaxUse=1G
CONF
sudo systemctl restart systemd-journald && sudo journalctl --flush
```

- `SystemMaxUse` 를 넘으면 오래된 로그부터 지워진다. 1G 는 임시값이고 실제 쌓이는 양을 보고 조정한다
- 로그 드라이버는 컨테이너를 새로 만들 때 적용된다. 이미 떠 있는 서버에 처음 적용하면 §5.3 명령으로 **db 를 포함한 모든 컨테이너가 재생성**된다 (데이터는 볼륨에 있어 유지). 그전까지의 `json-file` 로그는 지워지므로 필요하면 먼저 `zc logs --no-color > ~/ziplog-before.log` 로 받아 둔다
- 수집이 도는 중에는 재생성하지 않는다

```bash
docker inspect -f '{{.HostConfig.LogConfig.Type}}' ziplog-batch-1            # journald 확인
sudo journalctl CONTAINER_NAME=ziplog-batch-1 -f                             # 실시간
sudo journalctl CONTAINER_NAME=ziplog-batch-1 --since today -o cat           # 앱 로그 원문만
```

---

## 6. 프론트엔드 연결 (D8)

```json
// vercel.json (프론트 레포)
{
  "rewrites": [
    { "source": "/api/:path*", "destination": "https://161-33-29-65.sslip.io/api/:path*" }
  ]
}
```

프론트 코드는 `fetch('/api/meta')` 처럼 상대 경로로 호출한다.

---

## 7. 검증

### 7.1 로컬 (2026-12-16, Windows Docker Desktop amd64)

`DOMAIN=localhost`, `PUBLIC_BIND_IP=127.0.0.1` 로 `docker compose -p ziplog-deploy-test -f deploy/compose.yaml --env-file <테스트 env> up -d --build`. 인증서는 자체 서명으로 대신했다.

| 항목 | 결과 |
|---|---|
| `./gradlew build` | 성공 |
| 이미지 빌드 (api·batch) | 성공, 2분 15초 |
| 빈 DB 기동 순서 | db Healthy → batch Healthy (V1~V22 적용) → api Started, api 재시작 0회 (D4 적용 전에는 1회) |
| bootstrap (인증서 없음) | `http://localhost/` 503, `/.well-known/acme-challenge/t1` 은 certbot 볼륨의 파일 응답 |
| site (인증서 넣고 `restart nginx`) | `http://…/api/meta` → 301 https, `https://…/api/meta` 200 |
| 캐시 | `/api/regions/gus` 1회차 `X-Cache-Status: MISS`, 2회차 `HIT` |
| 요청 제한 | 서로 다른 URL 40건 동시 → 200 29건, 429 11건 |
| HSTS | `Strict-Transport-Security: max-age=31536000` (처음엔 location 의 `add_header` 때문에 빠져 있어 `api.locations` 로 옮김) |
| `/actuator/health` (nginx 경유) | 404 |
| IP 로 직접 접속 (`https://127.0.0.1`, `http://127.0.0.1`) | TLS 핸드셰이크 거부 / 응답 없이 연결 종료 (444) |
| certbot 갱신 루프 | `certbot renew` 실행 확인 (관리 인증서 없음 → "No renewals were attempted") |
| nginx reload 루프 | 컨테이너 안에 `sleep 6h` 프로세스 확인 |
| 메모리 | nginx 20MB, api 403MB, batch 419MB, db 82MB, certbot 4MB |

**앱 로그 파일 (D15, 2026-12-17)**: DB 없이 api·batch jar 를 직접 실행하고 compose 와 같은 `LOGGING_*` 환경 변수를 줬다 (컨테이너 아님).

| 항목 | 결과 |
|---|---|
| 어제 수정된 `batch.log`·`api.log` 가 있는 상태로 기동 | 어제 날짜 파일로 옮겨지고 새 파일에 기록 |
| 29·30·31·32·40·60일 전 파일 | 29·30일 전만 남고 나머지 삭제 |
| 수동 등록 모드 (`--collect.request`) | 로그 파일을 만들지 않음, 콘솔 출력은 유지 |

### 7.2 서버 사전 확인 (2026-12-16)

| 항목 | 결과 |
|---|---|
| `0.0.0.0:80` 바인드 | 가능 |
| `0.0.0.0:443` 바인드 | **실패** (`Address already in use`, tailscaled) → D7 |
| 사설 IP | `enp0s6` 10.0.0.14 |
| `161-33-29-65.sslip.io` | 161.33.29.65 로 해석됨 |

### 7.3 서버 배포
- 미검증: ARM 빌드, 방화벽 개방, journald 로그(D14: 드라이버 적용·재배포 후 조회·재부팅 후 유지), 앱 로그 파일(D15: 컨테이너에서 서버 폴더 쓰기 권한), Let's Encrypt 발급, 데이터 이관, 외부 접속, 실제 클라이언트 IP 기록

---

## 8. 열린 이슈

| ID | 내용 |
|---|---|
| O1 | Vercel rewrites 를 쓰면 nginx 가 보는 IP 가 Vercel 서버 IP 라 요청 제한이 여러 사용자에게 함께 걸린다. 프론트 연결 후 로그로 확인하고, 문제가 되면 ① 제한값을 올리거나 ② 브라우저가 API 를 직접 호출하게 바꾸고 CORS 를 연다 |
| O2 | DB 백업: `pg_dump` cron + OCI Object Storage 보관 주기 |
| O3 | 모니터링: 수집 실패(`collect_job` FAILED)·컨테이너 재시작·인증서 만료 알림 |
| O4 | 캐시 시간: 10분은 임시값. 응답 시간 측정(SDD-004 O1) 후 04:00 수집에 맞춘 만료로 늘릴지 정한다 |
| O5 | sslip.io 는 여러 사용자가 같이 쓰는 도메인이라 Let's Encrypt 발급 한도에 걸릴 수 있다. 발급이 거부되면 자체 도메인을 사서 `DOMAIN` 만 바꾼다 (nginx·certbot 설정은 그대로) |
| O6 | 배포 자동화 (main 머지 → 서버 `git pull && up --build`) |
