# 배포 가이드 (OCI 서버 + Vercel 프론트)

서버에 처음 올리는 것부터 프론트(FE) 연결, 운영, 문제 해결까지 **따라 하는 순서**대로 정리한 문서다.
설계 이유와 결정(D1~)은 [`docs/sdd/005-deploy.md`](sdd/005-deploy.md)에 있다. 이 문서와 다르면 SDD 를 따른다.

| 항목 | 값 |
|---|---|
| 서버 | OCI `VM.Standard.A1.Flex` (ARM, 2 OCPU, 12GB), Oracle Linux 9, Docker + Compose |
| 공인 IP | `161.33.29.65` (예약된 IP, 재시작해도 그대로) |
| 사설 IP | `10.0.0.14` (공인 IP 로 들어온 요청이 NAT 로 여기에 도착한다) |
| 도메인 | `161-33-29-65.sslip.io` (IP 가 이름에 들어 있는 무료 DNS, 등록 절차 없음) |
| API 주소 | `https://161-33-29-65.sslip.io/api/...` |
| 레포 위치 | 서버 `~/ziplog-BE` (모든 명령은 여기서 실행) |

---

## 먼저 알아 둘 것 3가지

> **1. `zc` 와 `zcp` 는 다르다.** nginx·certbot 은 compose 의 `public` 프로필에 있다.
> `zc up -d` 는 db·batch·api **3개만** 띄우고 nginx 는 만들지도 않는다. 외부 공개 관련 명령은 전부 **`zcp`** 로 한다.
>
> **2. certbot 을 돌리기 전에 80 포트가 바깥에서 열리는지 `curl` 로 먼저 확인한다.**
> Let's Encrypt 는 검증 실패가 반복되면(호스트명당 시간당 5회) 한동안 발급을 막는다. → [3.4](#34-https-인증서-발급-처음-한-번)
>
> **3. `zcp down -v` 는 DB 데이터를 지운다.** 중지할 때는 `-v` 없이.

### 처음 배포 체크리스트

| # | 할 일 | 절 |
|---|---|---|
| 1 | OCI 보안 목록에 80·443 수신 규칙 추가 | [1.1](#11-oci-네트워크) |
| 2 | 로그 폴더 생성, journald 설정 | [1.3](#13-로그-폴더와-journald) |
| 3 | 레포 clone, `.env` 작성 (`DOMAIN`·`PUBLIC_BIND_IP` 주석 해제 포함) | [1.4](#14-코드와-환경-변수) |
| 4 | `zc`/`zcp` 별칭 등록 | [1.5](#15-별칭-zc--zcp) |
| 5 | db·batch 기동, 백필 | [2](#2-1단계-적재-전용-db--batch) |
| 6 | firewalld 80·443 열기 | [3.1](#31-방화벽-열기) |
| 7 | `zcp up -d --build` → 5개 컨테이너 Up 확인 | [3.3](#33-전체-기동) |
| 8 | 바깥에서 80 응답(503) 확인 → certbot 발급 → nginx 재시작 | [3.4](#34-https-인증서-발급-처음-한-번) |
| 9 | PC 에서 `https://…/api/meta` 200 확인 | [3.5](#35-확인-pc-에서) |
| 10 | Vercel rewrites 설정 | [4](#4-프론트fe-연결) |

---

## 0. 전체 그림

```
브라우저
  │  https://<프론트>.vercel.app/api/meta
  ▼
Vercel (FE) ── rewrites /api/* ──┐
                                 ▼
             https://161-33-29-65.sslip.io/api/*
                                 │
  OCI: Internet Gateway → Route Table → Security List(80·443)
                                 │  161.33.29.65 → 10.0.0.14 (NAT)
  서버: firewalld(http·https)    ▼
┌─ docker compose (project: ziplog) ─────────────────────────┐
│ nginx 10.0.0.14:80/443  TLS · 캐시 10분 · IP당 10r/s       │  ┐
│   └─► api :8080 ─┐                                         │  │ public 프로필
│                  ├─► db (postgres 17, 외부 포트 없음)      │  │ (nginx·certbot)
│ batch :8081 ─────┘   Flyway migrate · 수집 · 정제          │  │
│   └─► 공공데이터 API (매일 04:00, 1분 폴링)                │  │
│ certbot  인증서 자동 갱신                                  │  ┘
└────────────────────────────────────────────────────────────┘
```

배포는 두 단계로 나뉜다.

| 단계 | 띄우는 것 | 명령 | 필요한 네트워크 | 목적 |
|---|---|---|---|---|
| **1. 적재 전용** | db, batch | `zc up -d --build db batch` | 아웃바운드만 | 공공데이터 수집·백필 |
| **2. 외부 공개** | + api, nginx, certbot | `zcp up -d --build` | 인바운드 80·443 | FE 연결 |

기동 순서는 compose 가 지킨다: **db healthy → batch healthy(마이그레이션 완료) → api → nginx**.
그래서 batch 가 healthy 가 되지 못하면 api·nginx 도 뜨지 않는다.

---

## 1. 서버 준비 (처음 한 번)

### 1.1 OCI 네트워크

외부와 통신하려면 아래 네 군데가 **모두** 열려 있어야 한다. 하나라도 막히면 접속이 안 된다.

```
인터넷 ⇄ ① Internet Gateway ⇄ ② Route Table ⇄ ③ Security List ⇄ ④ firewalld ⇄ 컨테이너
```

| # | 위치 (OCI 콘솔) | 확인할 것 |
|---|---|---|
| ① | 네트워킹 → VCN → 인터넷 게이트웨이 | 게이트웨이가 있다 |
| ② | VCN → 라우트 테이블 → `Default Route Table for vcn-…` | 대상 `0.0.0.0/0` → 인터넷 게이트웨이 |
| ③ | VCN → 서브넷 → 보안 목록 → `Default Security List` | 아래 표 |
| — | 인스턴스 → 연결된 VNIC → IPv4 주소 | 퍼블릭 IP `161.33.29.65`(예약됨), 프라이빗 IP `10.0.0.14` |

**③ 보안 목록 규칙**

| 방향 | 소스/대상 | 프로토콜 | 포트 | 용도 | 필요한 단계 |
|---|---|---|---|---|---|
| 수신 | `0.0.0.0/0` | TCP | 22 | SSH | 항상 (기본으로 있음) |
| 수신 | `0.0.0.0/0` | TCP | 80 | 인증서 발급(HTTP 검증), https 리다이렉트 | 2단계 |
| 수신 | `0.0.0.0/0` | TCP | 443 | HTTPS API | 2단계 |
| 송신 | `0.0.0.0/0` | 모든 프로토콜 | 전체 | 공공데이터 API, 이미지 pull | 항상 (기본으로 있음) |

- 수신 규칙은 **Stateless 체크 해제**, 소스 포트는 비워 둔다(전체)
- 80 은 API 를 http 로 열려는 게 아니다. Let's Encrypt 가 인증서를 내주기 전에 `http://도메인/.well-known/acme-challenge/…` 로 접속해 서버 소유를 확인하기 때문에 필요하다. 인증서 갱신(약 60일마다) 때도 쓰이므로 **계속 열어 둔다**

**④ firewalld** 는 2단계(외부 공개)에서 연다 → [3.1](#31-방화벽-열기)

### 1.2 Docker 확인

```bash
docker --version && docker compose version
sudo systemctl is-enabled docker   # enabled 여야 서버 재부팅 후 컨테이너가 자동으로 다시 뜬다
id -u                              # 1000 이어야 한다 (앱 컨테이너가 UID 1000 으로 로그 파일을 쓴다)
```

`is-enabled` 가 `disabled` 면 `sudo systemctl enable docker`. 컨테이너는 `restart: unless-stopped` 라 Docker 만 뜨면 따라 뜬다 (직접 `stop` 한 컨테이너는 제외).

### 1.3 로그 폴더와 journald

자세한 내용은 SDD-005 §5.5.

```bash
# 앱 로그 폴더. sudo 를 쓰지 않는다 (root 소유가 되면 앱이 쓰지 못한다). 없으면 compose 가 api·batch 기동을 거부한다
mkdir -p /home/opc/ziplog/logs/backend

# journald 영구 저장 + 용량 제한 (서버 전체 로그에 적용)
sudo mkdir -p /etc/systemd/journald.conf.d
sudo tee /etc/systemd/journald.conf.d/ziplog.conf <<'CONF'
[Journal]
Storage=persistent
SystemMaxUse=1G
CONF
sudo systemctl restart systemd-journald && sudo journalctl --flush
```

| 로그 | 위치 | 보관 |
|---|---|---|
| api·batch 앱 로그 | `~/ziplog/logs/backend/{api,batch}.log` (날짜별 파일) | 30일 |
| 모든 컨테이너 표준 출력 (db·nginx·certbot 포함) | journald | `SystemMaxUse=1G` 까지 |

### 1.4 코드와 환경 변수

```bash
git clone https://github.com/chanjin23/ziplog-BE.git ~/ziplog-BE && cd ~/ziplog-BE
cp .env.sample .env && vi .env && chmod 600 .env
```

| 변수 | 1단계 | 2단계 | 값 |
|---|---|---|---|
| `DATA_GO_KR_*_SERVICE_KEY` (6개) | 필수 | 필수 | 공공데이터포털 **Encoding** 키 그대로 |
| `DB_PASSWORD` | 필수 | 필수 | 운영 DB 비밀번호 (새로 정한다) |
| `DOMAIN` | — | 필수 | `161-33-29-65.sslip.io` |
| `PUBLIC_BIND_IP` | — | 필수 | `10.0.0.14` |
| `LOG_DIR` | 선택 | 선택 | 비우면 `/home/opc/ziplog/logs/backend` |

- `.env.sample` 에서 `DB_PASSWORD`·`DOMAIN`·`PUBLIC_BIND_IP` 는 **주석(`#`)으로 되어 있다. 앞의 `#` 를 지워야** 적용된다
- 값 뒤에 주석을 붙이지 않는다 (Spring 이 주석까지 값으로 읽는다)
- `.env` 는 절대 커밋하지 않는다

작성 후 확인:

```bash
grep -E '^(DB_PASSWORD|DOMAIN|PUBLIC_BIND_IP)=' .env | sed 's/=.*/=…/'   # 2단계라면 세 줄 다 나와야 한다
```

### 1.5 별칭 (zc / zcp)

```bash
cat >> ~/.bashrc <<'EOF'
alias zc='docker compose -f deploy/compose.yaml --env-file .env'
alias zcp='zc --profile public'      # 외부 공개(nginx·certbot) 포함
EOF
source ~/.bashrc
type zc zcp                          # 두 별칭이 보이면 OK
```

- 경로가 상대 경로라 **레포 루트(`~/ziplog-BE`)에서만** 동작한다
- 어느 걸 쓸지 헷갈리면 **`zcp`** 를 쓴다. `zcp` 는 db·batch·api 도 모두 포함한다

| 대상 | 쓸 별칭 |
|---|---|
| db·batch·api 만 다룰 때 (1단계, 로그·DB 접속) | `zc` 또는 `zcp` |
| nginx·certbot 이 들어가는 모든 명령 (`up`, `ps`, `logs nginx`, `restart nginx`, `down`) | **`zcp`** |

---

## 2. 1단계: 적재 전용 (db + batch)

```bash
cd ~/ziplog-BE
zc up -d --build db batch            # ARM 2코어에서 첫 빌드는 몇 분 걸린다
zc logs -f batch                     # Flyway 적용 → "Started ..." 확인 후 Ctrl+C
zc ps                                # db·batch 둘 다 (healthy)
```

아웃바운드 확인:

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://apis.data.go.kr/1613000   # 숫자가 나오면 연결은 된다 (000 이면 차단)
```

### 2.1 백필 (최근 36개월)

> 공공데이터 API 대량 호출이다. 실행 전에 범위·호출 수를 확인한다 (CLAUDE.md).

- 범위: 6종 × 서울 25개 구 × 36개월 = **5,400단위** (단위 = 종류 × 구 × 월 하나)
- 요청 하나는 **1,000단위까지**(`max-units-per-request`) → **종류별로 6건**(각 900단위) 등록한다
- 예상 호출: 종류마다 약 900~2,000회. 일일 한도는 API(키)마다 10,000회라 하루에 끝난다
- 등록 명령은 요청을 DB 에 넣고 **바로 종료**한다. 실제 수집은 상주 batch 가 1분 안에 가져가 **오래된 요청부터 하나씩** 처리한다
- 끝월은 **지난달**까지 (이번 달은 아직 거래 신고가 다 들어오지 않았다). 아래는 2026-12 기준

```bash
for t in APT_TRADE APT_RENT RH_TRADE RH_RENT OFFI_TRADE OFFI_RENT; do
  zc run --rm batch --collect.request=$t:ALL:2023-12:2026-11 --collect.reason=초기백필
done
```

`ALL:ALL:…` 한 건으로 넣으면 5,400단위라 한도 초과로 거절된다. 한도를 올려(`--ziplog.collect.max-units-per-request=5400`) 한 건으로 넣을 수도 있지만, 한 종류가 일일 한도에 걸리면 **요청 전체가 멈춰** 나머지 종류도 수집되지 않는다. 종류별로 나누는 것을 권한다.

**진행 확인**

```bash
# 요청 단위 (PENDING → RUNNING → DONE / FAILED)
zc exec db psql -U ziplog -d ziplog -c \
  "select collect_request_id, data_types, status, unit_count, started_at, finished_at, error_message
     from raw.collect_request order by 1 desc limit 10"

# 수집 단위 (RUNNING / SUCCESS / FAILED)
zc exec db psql -U ziplog -d ziplog -c "select status, count(*) from raw.collect_job group by 1"

# 실시간 로그
tail -f ~/ziplog/logs/backend/batch.log
```

FAILED 가 나오면 `error_message` 를 보고 같은 범위를 다시 등록한다. 재수집은 해당 `(종류, 구, 월)` 을 새 스냅샷으로 교체하므로 중복되지 않는다. 단, **아직 PENDING·RUNNING 인 요청과 범위가 겹치면 등록이 거절**된다 (COLLECT-003).

### 2.2 (선택) 로컬 DB 를 그대로 옮기기

API 를 호출하지 않고 로컬에 쌓은 데이터를 쓰려면 **batch 를 띄우기 전에** 복원한다 (SDD-005 D11). batch 가 먼저 뜨면 빈 스키마를 만들어 복원이 충돌한다.

```bash
# PC (Git Bash). PowerShell 의 > 는 바이너리를 깨뜨리므로 docker cp 로 꺼낸다
docker exec ziplog-db pg_dump -U ziplog -d ziplog -Fc -f /tmp/ziplog.dump
docker cp ziplog-db:/tmp/ziplog.dump ./ziplog.dump
scp -i <키> ziplog.dump opc@161.33.29.65:~/ziplog-BE/

# 서버 (db 만 떠 있는 상태: zc up -d db)
zc cp ziplog.dump db:/tmp/ziplog.dump
zc exec db pg_restore -U ziplog -d ziplog --no-owner /tmp/ziplog.dump
rm ziplog.dump
zc up -d --build db batch
```

---

## 3. 2단계: 외부 공개 (api + nginx + HTTPS)

### 3.1 방화벽 열기

[1.1](#11-oci-네트워크) ③ 의 수신 80·443 규칙을 추가한 뒤, 서버 firewalld 도 연다.

```bash
sudo firewall-cmd --permanent --zone=public --add-service=http --add-service=https
sudo firewall-cmd --reload
sudo firewall-cmd --list-services    # http https 가 보이면 OK
```

### 3.2 환경 변수 확인

```bash
grep -E '^(DOMAIN|PUBLIC_BIND_IP)=' .env
# DOMAIN=161-33-29-65.sslip.io
# PUBLIC_BIND_IP=10.0.0.14
```

- `DOMAIN` 이 비면 nginx 기동 스크립트가 기동을 거부한다
- `PUBLIC_BIND_IP` 가 비면 nginx 가 `0.0.0.0:443` 을 잡으려다 실패한다. 서버 443 은 tailscaled(RAG)가 이미 쓰고 있다 (SDD-005 D7)
- `ip -4 addr show enp0s6` 의 주소가 `10.0.0.14` 인지도 본다

### 3.3 전체 기동

```bash
zcp up -d --build                    # 반드시 zcp (zc 로 하면 nginx 가 안 만들어진다)
zcp ps                               # 아래 5개가 보여야 한다
```

```
NAME               STATUS          PORTS
ziplog-db-1        Up (healthy)
ziplog-batch-1     Up (healthy)
ziplog-api-1       Up
ziplog-nginx-1     Up              10.0.0.14:80->80/tcp, 10.0.0.14:443->443/tcp
ziplog-certbot-1   Up
```

nginx 포트가 `0.0.0.0:…` 이 아니라 `10.0.0.14:…` 로 보여야 한다.

인증서가 아직 없으므로 nginx 는 **bootstrap 모드**(80 포트만, 인증서 발급용 경로만 응답, 나머지는 503)로 뜬다.

```bash
zcp logs nginx | grep 40-ziplog-site   # "인증서 없음 → bootstrap(80, ACME 검증만)" 이 보이면 정상
sudo ss -tlnp | grep -E ':(80|443) '   # 10.0.0.14:80, 10.0.0.14:443 에 docker-proxy 가 보여야 한다
```

### 3.4 HTTPS 인증서 발급 (처음 한 번)

**① 바깥에서 80 이 열리는지 먼저 확인 (PC 에서)**

```bash
curl -I http://161-33-29-65.sslip.io/                 # HTTP/1.1 503 이면 OK (bootstrap 상태)
```

`Connection refused`·timeout 이면 certbot 을 돌리지 말고 [7.1](#71-연결) 부터 해결한다.

**② 검증 경로까지 확인 (선택, 권장)** — certbot 이 쓰는 폴더에 파일을 하나 넣고 바깥에서 읽어 본다.

```bash
# 서버
zcp run --rm --entrypoint sh certbot -c \
  'mkdir -p /var/www/certbot/.well-known/acme-challenge && echo ok > /var/www/certbot/.well-known/acme-challenge/ping'
# PC
curl http://161-33-29-65.sslip.io/.well-known/acme-challenge/ping   # ok
```

**③ 연습 발급 → 실제 발급**

`--dry-run` 은 Let's Encrypt 테스트 서버로 똑같이 검증만 해 본다. 실제 발급 한도를 쓰지 않는다.

```bash
zcp run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
  -d 161-33-29-65.sslip.io --agree-tos --no-eff-email --register-unsafely-without-email --dry-run
# "The dry run was successful." 을 확인한 뒤 --dry-run 만 빼고 다시 실행
zcp run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
  -d 161-33-29-65.sslip.io --agree-tos --no-eff-email --register-unsafely-without-email
```

**④ nginx 재시작 → site 모드로 전환**

```bash
zcp restart nginx
zcp logs --tail 20 nginx             # "인증서 없음" 문구가 더 이상 안 나오면 site 모드
```

이후 갱신은 자동이다. certbot 컨테이너가 12시간마다 확인해 만료 30일 전에 갱신하고, nginx 는 6시간마다 reload 해 새 인증서를 읽는다.

### 3.5 확인 (PC 에서)

서버 안에서 자기 공인 IP 로 부르면 결과가 실제와 다를 수 있다. 반드시 바깥에서 확인한다.

```bash
curl -I https://161-33-29-65.sslip.io/api/meta     # 200
curl -I http://161-33-29-65.sslip.io/api/meta      # 301 → https
curl -sI https://161-33-29-65.sslip.io/api/regions/gus | grep -i x-cache-status   # 두 번째 호출부터 HIT
```

nginx 는 `/api/` 만 열어 둔다. 그 외 경로는 404, IP 로 직접 접속하면 연결을 끊는다.

---

## 4. 프론트(FE) 연결

백엔드에 CORS 를 열지 않고, **Vercel 이 `/api/*` 를 백엔드로 넘기게(rewrites)** 한다 (SDD-005 D8). 브라우저 입장에서는 프론트와 같은 주소라 CORS 문제가 없다.

### 4.1 배포 (Vercel)

**Next.js** — `next.config.js`

```js
module.exports = {
  async rewrites() {
    return [
      { source: '/api/:path*', destination: 'https://161-33-29-65.sslip.io/api/:path*' },
    ];
  },
};
```

**그 외 (Vite·CRA 등 정적 사이트)** — 프론트 레포 루트 `vercel.json`

```json
{
  "rewrites": [
    { "source": "/api/:path*", "destination": "https://161-33-29-65.sslip.io/api/:path*" }
  ]
}
```

SPA 라우팅용 rewrite(`/(.*)` → `/index.html`)도 쓰고 있다면 `/api/:path*` 규칙을 **앞에** 둔다.

### 4.2 프론트 코드

호스트를 붙이지 않고 **상대 경로**로 부른다.

```js
const res = await fetch('/api/meta');
```

### 4.3 로컬 개발

로컬 api(`./gradlew :ziplog-api:bootRun`, `localhost:8080`)로 넘긴다.

```js
// vite.config.js
export default {
  server: { proxy: { '/api': 'http://localhost:8080' } },
};
```

운영 데이터로 개발하려면 대상을 `https://161-33-29-65.sslip.io` 로 바꾸고 `changeOrigin: true` 를 준다.

Next.js 는 `rewrites()` 의 대상을 환경 변수로 바꾼다 (예: `process.env.API_ORIGIN ?? 'http://localhost:8080'`).

### 4.4 알아 둘 점

- rewrites 를 쓰면 nginx 가 보는 IP 가 **Vercel 서버 IP** 다. IP당 10r/s 제한이 여러 사용자에게 한꺼번에 걸릴 수 있다. 연결 후 nginx 로그의 429 를 보고 판단한다 (SDD-005 O1)
- 응답은 nginx 에서 10분 캐시된다. 수집 직후 값이 바로 안 바뀌면 캐시를 비운다 ([6](#6-운영-명령))

---

## 5. 업데이트와 백업

### 5.1 새 코드 배포

```bash
cd ~/ziplog-BE

# 1) 수집이 돌고 있지 않은지 확인 (RUNNING 이 있으면 끝난 뒤에)
zc exec db psql -U ziplog -d ziplog -c "select count(*) from raw.collect_request where status = 'RUNNING'"

# 2) 마이그레이션이 들어간 배포라면 먼저 백업 (5.2)

# 3) 배포
git pull
zcp up -d --build                    # 적재 전용이면: zc up -d --build db batch
zcp ps                               # 모두 Up 인지
```

- 바뀐 서비스만 다시 만든다. 새 마이그레이션은 batch 가 뜨면서 적용하고, api 는 batch 가 healthy 가 된 뒤 다시 뜬다
- nginx 설정만 바꿨으면 `zcp restart nginx`
- 04:00 정기 수집 시간대는 피한다

### 5.2 DB 수동 백업

자동 백업은 아직 없다 (SDD-005 O2). 마이그레이션 배포 전이나 큰 작업 전에 수동으로 받아 둔다.

```bash
mkdir -p ~/ziplog/backup
zc exec db pg_dump -U ziplog -d ziplog -Fc -f /tmp/ziplog.dump
zc cp db:/tmp/ziplog.dump ~/ziplog/backup/ziplog-$(date +%F).dump
zc exec db rm /tmp/ziplog.dump
ls -lh ~/ziplog/backup
```

백업 파일은 서버 디스크에만 있다. 서버가 망가지는 경우에 대비하려면 PC 로도 받아 둔다 (`scp -i <키> opc@161.33.29.65:~/ziplog/backup/<파일> .`).

**복원** (이미 데이터가 있는 DB 를 백업 시점으로 되돌린다)

```bash
zcp stop nginx api batch             # DB 를 쓰는 앱을 먼저 멈춘다
zc cp ~/ziplog/backup/<파일>.dump db:/tmp/ziplog.dump
zc exec db pg_restore -U ziplog -d ziplog --no-owner --clean --if-exists /tmp/ziplog.dump
zcp up -d
```

---

## 6. 운영 명령

| 목적 | 명령 |
|---|---|
| 상태 (5개 전부) | `zcp ps` |
| 자원 | `docker stats --no-stream` |
| 컨테이너 로그 | `zc logs -f --tail 100 api` / `zcp logs -f --tail 100 nginx` |
| 앱 로그 파일 | `tail -f ~/ziplog/logs/backend/batch.log` / `api.log` (30일 보관) |
| 재배포 이전 로그 | `sudo journalctl CONTAINER_NAME=ziplog-nginx-1 --since "2 days ago"` |
| DB 접속 | `zc exec db psql -U ziplog -d ziplog` |
| batch 헬스 | `zc exec batch curl -fs localhost:8081/actuator/health` |
| 수동 수집 요청 | `zc run --rm batch --collect.request=ALL:11680:2024-10:2024-10` |
| 수집 현황 | `zc exec db psql -U ziplog -d ziplog -c "select status, count(*) from raw.collect_request group by 1"` |
| 캐시 비우기 | `zcp exec nginx sh -c 'rm -rf /var/cache/nginx/ziplog/*'` |
| 인증서 만료일 | `zcp exec certbot certbot certificates` |
| 전체 재시작 | `zcp restart` |
| 전체 중지 | `zcp down` (**`-v` 를 붙이면 DB 데이터가 지워진다**) |

수동 수집 요청 형식: `--collect.request={종류,…|ALL}:{구코드,…|ALL}:{시작 yyyy-MM}:{끝 yyyy-MM} [--collect.reason=사유]`
종류: `APT_TRADE` `APT_RENT` `RH_TRADE` `RH_RENT` `OFFI_TRADE` `OFFI_RENT`

---

## 7. 문제 해결

### 7.1 연결

PC 에서 `curl -v http://161-33-29-65.sslip.io/` 를 실행해 에러 메시지로 어디서 막혔는지 판단한다.

| 증상 | 의미 | 확인·해결 |
|---|---|---|
| `Connection timed out` (한참 멈춘 뒤 실패) | 패킷이 서버에 닿지 않음 | OCI 보안 목록 수신 80·443, 라우트 테이블 ([1.1](#11-oci-네트워크)) |
| `No route to host` | 서버 firewalld 가 거부 | [3.1](#31-방화벽-열기) |
| `Connection refused` (바로 실패) | 방화벽은 통과, **80/443 을 듣는 프로세스가 없음** = nginx 가 안 떠 있음 | 아래 "nginx 가 안 뜰 때" |
| http 는 503, https 는 연결 실패 | 인증서 미발급 (bootstrap 상태) | [3.4](#34-https-인증서-발급-처음-한-번) |
| `404` | `/api/` 가 아닌 경로 | 경로 확인 |
| `429` | IP당 요청 제한 초과 | 잠시 후 재시도. 반복되면 SDD-005 O1 |
| `502` / `503` (https 에서) | api 가 죽었거나 기동 중 | `zc logs --tail 200 api` |
| 공공데이터 API 호출 timeout | 아웃바운드 차단 | 보안 목록 송신 규칙 `0.0.0.0/0` 확인 |

**nginx 가 안 뜰 때** — 위에서부터 차례로 본다.

```bash
zcp ps -a                            # ① nginx 줄이 아예 없다 → zc 로 올렸다. zcp up -d
                                     # ② api 가 없거나 batch 가 healthy 가 아니다 → 7.2 의 batch·api 항목
                                     # ③ nginx 가 Exited / Restarting → 아래 로그
zcp logs --tail 50 nginx
zcp up -d nginx                      # 포트 바인드 에러는 로그가 아니라 이 출력에만 나올 수 있다
```

### 7.2 기동

| 증상 | 원인 / 해결 |
|---|---|
| `zc up -d` 결과에 db·batch·api 3개만 나온다 | 정상 동작이다. nginx·certbot 은 `public` 프로필 → `zcp up -d` |
| `DB_PASSWORD 를 설정하세요` | `.env` 에 `DB_PASSWORD` 없음 (또는 `#` 주석 상태) |
| nginx 가 바로 종료, 로그에 `DOMAIN 환경 변수가 필요합니다` | `.env` 에 `DOMAIN` 없음 (또는 `#` 주석 상태) |
| nginx `bind ... :443: address already in use` | `PUBLIC_BIND_IP` 가 비어 `0.0.0.0` 으로 열려 함 (tailscaled 가 443 사용 중) → `PUBLIC_BIND_IP=10.0.0.14` |
| nginx `cannot assign requested address` | `PUBLIC_BIND_IP` 가 서버 IP 와 다름 → `ip -4 addr` 로 확인 |
| api·batch 기동 거부, `bind source path does not exist` | 로그 폴더 미생성 ([1.3](#13-로그-폴더와-journald)) |
| batch `Permission denied` (`/app/logs`) | 로그 폴더가 root 소유 → `sudo chown -R opc:opc /home/opc/ziplog` |
| batch 가 healthy 가 안 됨 | `zc logs --tail 200 batch`. DB 접속 실패·Flyway 오류가 흔하다 |
| api `Schema-validation: missing table` | batch 가 마이그레이션 전. `zc logs batch` 로 Flyway 확인 |

### 7.3 인증서 (certbot)

| certbot 메시지 | 원인 / 해결 |
|---|---|
| `Connection refused` (`Fetching http://…/.well-known/acme-challenge/…`) | nginx 가 80 을 안 듣고 있다 → [7.1](#71-연결) "nginx 가 안 뜰 때" |
| `Timeout during connect` | 바깥에서 80 이 막혀 있다 → OCI 보안 목록·firewalld |
| `404` / `Invalid response` | nginx 가 site/bootstrap 이 아닌 설정이거나 볼륨이 다르다 → `zcp logs nginx`, [3.4](#34-https-인증서-발급-처음-한-번) ② |
| `too many failed authorizations` | 검증 실패 한도 (호스트명당 시간당 5회). 1시간 기다린 뒤 원인을 고치고 `--dry-run` 부터 |
| `too many certificates` | sslip.io 공용 도메인 발급 한도. 자체 도메인을 사서 `DOMAIN` 만 바꾼다 (SDD-005 O5) |
| 발급은 됐는데 https 가 안 된다 | `zcp restart nginx` 를 안 했다 |

### 7.4 수집

| 증상 | 원인 / 해결 |
|---|---|
| `SERVICE_KEY_IS_NOT_REGISTERED_ERROR` | `.env` 에 Decoding 키를 넣었거나 키를 다시 인코딩함 → **Encoding 키** 그대로 |
| `실거래가 API 인증키가 설정되지 않았습니다` (MOLIT-004) | 해당 종류의 `DATA_GO_KR_*_SERVICE_KEY` 가 비어 있음 → `.env` 수정 후 `zc up -d batch` |
| 연립다세대 매매만 403 | 경로 끝 `2` (`RTMSDataSvcRHTrade2`) — 코드에 반영돼 있음. 포털에서 해당 API 활용 신청 여부 확인 |
| 요청이 FAILED, `일일 호출 한도를 넘었습니다` (MOLIT-003) | 일일 한도(API당 10,000회) 초과 → 다음 날 같은 범위 재등록 |
| 등록 시 `한 번에 요청할 수 있는 수집 범위를 넘었습니다` (COLLECT-002) | 1,000단위 초과 → 종류·기간을 나눠 등록 |
| 등록 시 `이미 진행 중인 수집 요청과 범위가 겹칩니다` (COLLECT-003) | PENDING·RUNNING 요청과 범위가 겹침 → 끝난 뒤 등록 |
| 요청이 계속 PENDING | 상주 batch 가 안 떠 있음 → `zc ps`, `zc up -d batch` |
