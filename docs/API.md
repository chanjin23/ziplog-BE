# API 명세서. ziplog API (v1)

| 항목 | 내용 |
|---|---|
| 상태 | Draft |
| 작성일 | 2026-12-08 |
| 범위 | `ziplog-api` 의 API 전체. **화면 / 설정 / 배치 실행** 세 영역 |
| 기준 | 화면 API 는 FE 데모(`ziplog-FE/demo/index.html`) 화면 기준 |
| Base URL | `/api` (관리자 API 는 `/api/admin`) |
| 형식 | `application/json; charset=UTF-8` |
| 관련 문서 | 화면 요구사항 `docs/PRD.md`, 아키텍처 `docs/TRD.md`, DB `docs/sdd/002-housing-type-expansion.md`, 조회 API 구현 설계 `docs/sdd/004-query-api.md`, 코딩 컨벤션 `docs/conventions/coding-style.md` |

## 목차

1. [API 목록](#1-api-목록)
2. [공통 규칙](#2-공통-규칙)
3. [공통 객체](#3-공통-객체)
4. [화면 API](#4-화면-api)
5. [설정 API](#5-설정-api)
6. [배치 실행 API](#6-배치-실행-api)
7. [오류 코드](#7-오류-코드)
8. [집계 방식](#8-집계-방식)
9. [결정 기록](#9-결정-기록)
10. [열린 이슈](#10-열린-이슈)

---

## 1. API 목록

### 1.1 영역 구분

| 영역 | 용도 | 사용자 | 인증 | 개발 단계 |
|---|---|---|---|---|
| **화면** | 지도·목록·상세·예산으로 찾기 조회 | 일반 사용자 (FE) | 없음 | MVP |
| **설정** | 설정값 조회 / 변경 | 조회: FE, 변경: 관리자 | 조회 없음, 변경 필수 | 조회 MVP, 변경 **2차** |
| **배치 실행** | 재수집 요청, 수집 현황 확인 | 관리자 | 필수 | **2차** |

관리자 페이지(화면)는 만들지 않는다. 관리자 기능은 **API 로만** 제공한다 (API14).
관리자 API 는 인증이 필요하므로 **인증과 함께 2차 개발**에서 구현한다 (API15). 그 전까지는 §6.0 의 방법으로 운영한다.

### 1.2 전체 목록

| No | 영역 | Method | URL | 설명 | 단계 |
|---|---|---|---|---|---|
| 4.1 | 화면 | GET | `/api/regions/search` | 동 이름 검색 | MVP |
| 4.2 | 화면 | GET | `/api/regions/seoul` | 서울 전체 요약 조회 | MVP |
| 4.3 | 화면 | GET | `/api/regions/gus` | 구별 지표 목록 조회 | MVP |
| 4.4 | 화면 | GET | `/api/regions/gus/{sggCd}` | 구 상세 조회 | MVP |
| 4.5 | 화면 | GET | `/api/regions/dongs` | 동별 지표 목록 조회 | MVP |
| 4.6 | 화면 | GET | `/api/regions/dongs/{bjdCd}` | 동 상세 조회 | MVP |
| 4.7 | 화면 | GET | `/api/regions/dongs/{bjdCd}/monthly-costs` | 동 월 부담액 추정 조회 | MVP |
| 4.8 | 화면 | GET | `/api/buildings` | 동의 건물 목록 조회 | MVP |
| 4.9 | 화면 | GET | `/api/buildings/{buildingId}` | 건물 상세 조회 | MVP |
| 4.10 | 화면 | GET | `/api/buildings/{buildingId}/monthly-costs` | 건물 월 부담액 추정 조회 | MVP |
| 4.11 | 화면 | GET | `/api/buildings/{buildingId}/trades` | 건물 개별 실거래 내역 조회 | MVP |
| 4.12 | 화면 | GET | `/api/budget-recommendations` | 예산으로 동 찾기 | MVP |
| 5.1 | 설정 | GET | `/api/meta` | 설정값·데이터 기준일 조회 | MVP |
| 5.2 | 설정 | PATCH | `/api/admin/settings` | 설정값 변경 | 2차 |
| 6.1 | 배치 실행 | POST | `/api/admin/collect-requests` | 재수집 요청 | 2차 |
| 6.2 | 배치 실행 | GET | `/api/admin/collect-requests` | 재수집 요청 목록 조회 | 2차 |
| 6.3 | 배치 실행 | GET | `/api/admin/collect-requests/{requestId}` | 재수집 요청 상세 조회 | 2차 |
| 6.4 | 배치 실행 | GET | `/api/admin/collect-jobs` | 수집 현황 조회 | 2차 |

### 1.3 화면별 호출

| 화면 (FE 경로) | 호출 API | 비고 |
|---|---|---|
| 앱 시작 | 5.1 | 세션 동안 캐시 |
| 공통 필터 바 | 4.2 | `deal=wolse` 일 때만. 보증금 칩 옆 건수 |
| 랜딩 `#/` | 4.2, 4.3, 4.5 ×2, 4.1 | 4.3 은 거래 유형 토글마다, 4.1 은 입력 중 debounce |
| 시세 지도 `#/map` | 4.3 | |
| 구 상세 `#/gu/{sggCd}` | 4.4, 4.5 | 4.5 는 `sggCd` 지정 |
| 동 상세 `#/dong/{bjdCd}` | 4.6, 4.7, 4.8 | 금리 입력 시 4.7 만 재호출 |
| 건물 상세 `#/building/{id}` | 4.9, 4.10, 4.11 | 거래 탭·더 보기 시 4.11 만 재호출 |
| 예산으로 찾기 `#/budget` | 4.12 | 입력 기본값은 5.1 `budgetDefaults` |

### 1.4 API 가 아닌 것

| 항목 | 제공 방식 |
|---|---|
| 구·동 경계 GeoJSON | **FE 정적 파일**. 각 도형 속성에 `sggCd` / `bjdCd` 를 넣어 화면 API 응답과 코드로 연결한다 (PRD P-O5, API12) |
| 구 타일 배치, 네이버부동산 검색 링크 | FE 에서 이름으로 만든다 (PRD P11) |
| 면책 문구, 데이터 원칙 안내 | FE 고정 문구 |
| 헬스 체크 | `GET /actuator/health`. 배포 TRD 에서 다룬다 |

---

## 2. 공통 규칙

### 2.1 공통 필터 파라미터 (화면 API)

**FE URL 쿼리 키·값과 똑같다** (API2). FE 는 URL 쿼리를 그대로 붙여 호출한다. 각 API 의 "공통 필터" 행은 이 표를 가리킨다.

| 파라미터 | 타입 | 기본값 | 허용 값 | 설명 |
|---|---|---|---|---|
| `house` | String | 전체 | `apt`, `villa`, `officetel` (콤마 구분) | 주거 유형, 다중 선택 |
| `size` | String | `all` | `all`, `r1`, `r15`, `r2`, `r3` | 크기 구간 (전용면적 추정, PRD §7.2) |
| `period` | Integer | `12` | `6`, `12` | 중위값·거래 수 집계 기간(개월). 추이는 항상 24개월 |
| `renew` | String | 미포함 | `1` | `1` 이면 갱신 계약 포함. 매매에는 영향 없음 |
| `deal` | String | `jeonse` | `sale`, `jeonse`, `wolse` | 지도·순위 기준 거래 유형 (4.3, 4.5 만) |
| `dep` | String | 아래 참고 | `d1`, `d2`, `d3` | 월세 보증금 구간 |

- 보증금 구간은 **항상 하나가 선택된 상태**다. `dep` 를 생략하면 서버가 **같은 필터(`house, size, period, renew`)로 서울 전체에서 월세 거래가 가장 많은 구간**을 적용하고 응답에 돌려준다 (PRD F1-4, API7, API21). 구·동 목록(`dep`), 상세 카드 추이(`wolse.trendDep`), 건물 목록(`content[].wolse.dep`), 월 부담액(`wolse.dep`)이 모두 이 같은 구간을 쓴다. 동·건물별 최다 구간은 쓰지 않는다.
- `renew` 미포함이면 **갱신 계약만 뺀다.** 계약구분이 빈 거래는 신규로 본다 (API20).
- 매매 **해제 거래는 모든 집계와 내역에서 뺀다** (API19).
- 허용 값 밖(`size=r9`, `period=3`)은 `400 COMMON-001`.
- `house` 에 모르는 값이 섞이면 무시하고, 남는 값이 없으면 전체로 본다 (데모 `readFilters` 동작).

### 2.2 페이징 파라미터

| 파라미터 | 타입 | 기본값 | 설명 |
|---|---|---|---|
| `page` | Integer | `0` | 0부터 시작 |
| `pageSize` | Integer | `30` | 최대 100 |

`size` 가 크기 필터 이름이라 Spring `Pageable` 기본 바인딩(`page`, `size`)을 쓰지 않는다 (API3). `page < 0`, `pageSize` 가 1~100 밖이거나 숫자가 아니면 `400 COMMON-001`.

### 2.3 값 표현

| 항목 | 규칙 |
|---|---|
| 금액 | **만원 단위 정수** (`Long`). 중위값이 소수면 반올림 (0.5 는 올림) |
| 면적 | ㎡, 소수 둘째 자리 (`33.12`) |
| 비율 | 소수 둘째 자리 (`0.74`). 퍼센트 표시는 FE |
| 날짜 / 월 / 시각 | `yyyy-MM-dd` / `yyyy-MM` / ISO-8601 오프셋 포함 (`2026-12-08T03:00:12+09:00`) |
| 거래 없음 | `count: 0`, `median: null` |
| 코드값 | 화면·설정 API 는 **소문자 코드** (`villa`, `caution`), 한글 라벨은 5.1 에서 받는다 (API8). 배치 실행 API 는 **DB 코드 그대로** (`APT_TRADE`, `PENDING`) (API16) |
| JSON 키 | camelCase. 코드 이름은 DB 와 맞춘다 (`sggCd`, `bjdCd`) |

### 2.4 응답 형식

| 구분 | 형식 |
|---|---|
| 성공 | 본문 그대로 (감싸지 않음, 컨벤션 §10). 조회 `200 OK`, 재수집 요청 `202 Accepted` |
| 실패 | `{"success": false, "code": "REGION-002", "message": "해당 동을 찾을 수 없습니다."}` (컨벤션 §9) |

### 2.5 캐시 (화면·설정 조회)

**MVP 는 응답 캐시와 `ETag` 를 두지 않는다** (API18). 백필 후 무거운 호출(4.2, 4.3, 4.12)의 응답 시간을 재서(API-O4) 도입을 정한다.

도입하면: 데이터는 배치가 core 에 반영할 때만 바뀌므로 **기준 시각(`max(core_applied_at)`) + 요청 쿼리**를 키로 응답을 캐시하고 `ETag` 에 기준 시각을 넣는다. 기준 시각이 바뀌거나 설정이 바뀌면(5.2) 캐시를 비운다.

### 2.6 인증 (관리자 API, 2차)

| 항목 | 내용 |
|---|---|
| 대상 | `/api/admin/**` 전체 |
| 방식 | 2차 개발에서 확정 (API-O10). 제안: 요청 헤더 `X-Admin-Key` + `.env` 의 관리자 키 비교. 관리자가 1명이라 계정·토큰 발급은 두지 않는다 |
| 실패 | `401 AUTH-001` |
| 노출 | 관리자 API 는 외부 리버스 프록시에서 막고 내부망으로만 연다 (배포 TRD) |

---

## 3. 공통 객체

여러 API 응답에 같은 모양으로 들어간다. 각 API 의 응답 표에서 `Period`, `Stat` 처럼 이름으로 가리킨다.

### 3.1 Period — 집계 기간

끝 달은 **기준일이 속한 달의 전달**이다 (PRD §7.5, API-O6).

| 필드 | 타입 | 설명 |
|---|---|---|
| `months` | Integer | 6 또는 12 |
| `from` | String | 시작 월 `yyyy-MM` |
| `to` | String | 끝 월 `yyyy-MM` |

```json
{ "months": 12, "from": "2025-11", "to": "2026-10" }
```

### 3.2 Stat — 중위값

| 필드 | 타입 | 설명 |
|---|---|---|
| `median` | Long \| null | 중위값 (만원). 거래 없으면 `null` |
| `count` | Integer | 거래 수 |
| `sampleShortage` | Boolean | `count < minSample` 이면 `true` (PRD §7.6) |

### 3.3 TrendPoint — 월별 추이 한 점

추이 배열은 항상 **24개, 오래된 달부터**. 기간 필터와 무관하고 나머지 필터는 적용된다.

| 필드 | 타입 | 설명 |
|---|---|---|
| `ym` | String | 월 `yyyy-MM` |
| `median` | Long \| null | 그 달 중위값 (만원) |
| `count` | Integer | 그 달 거래 수 |
| `reporting` | Boolean | 마지막 달만 `true` (신고 진행 중) |

### 3.4 DealCards — 매매·전세·월세 카드 3개

구·동·건물 상세가 같은 모양을 쓴다 (PRD F2-2~F2-4, API1). 응답 최상위에 `sale`, `jeonse`, `wolse` 세 필드로 들어간다.

| 필드 | 타입 | 설명 |
|---|---|---|
| `sale` | Stat + `trend` | 매매가 중위값 |
| `sale.trend` | TrendPoint[24] | |
| `jeonse` | Stat + `trend` | 전세 보증금 중위값 |
| `jeonse.trend` | TrendPoint[24] | |
| `wolse.bands` | Object[] | 보증금 구간별 월세 중위값. `depositBands` 순서 |
| `wolse.bands[].dep` | String | 보증금 구간 코드 |
| `wolse.bands[].median` / `count` / `sampleShortage` | Stat | 월세 중위값 (만원) |
| `wolse.trendDep` | String | 추이 구간. 요청 `dep`, 없으면 서울 전체 최다 구간 (§2.1, API21) |
| `wolse.trend` | TrendPoint[24] | `trendDep` 구간의 월세 추이 |

```json
{
  "sale":   { "median": 98500, "count": 212, "sampleShortage": false, "trend": [] },
  "jeonse": { "median": 41000, "count": 388, "sampleShortage": false, "trend": [] },
  "wolse": {
    "bands": [
      { "dep": "d1", "median": 75,  "count": 96, "sampleShortage": false },
      { "dep": "d2", "median": 68,  "count": 41, "sampleShortage": false },
      { "dep": "d3", "median": 120, "count": 3,  "sampleShortage": true }
    ],
    "trendDep": "d1",
    "trend": []
  }
}
```

### 3.5 JeonseRatio — 전세가율

전세가율 = 전세 보증금 중위값 ÷ 매매 중위값. 같은 주거 유형·크기 구간끼리 계산한다 (PRD F4).

| 필드 | 타입 | 설명 |
|---|---|---|
| `houseType` | String | 주거 유형 |
| `size` | String | 계산한 크기 구간. 요청 `size=all` 이면 그 유형·계산 단위에서 전세 거래가 가장 많은 구간 (API22). 같으면 매매가 많은 구간, 그다음 앞 구간. 건물은 건물 거래로 고르고 동으로 대체할 때도 같은 구간을 쓴다 |
| `ratio` | Decimal \| null | 전세가율. 매매·전세 중 하나라도 없으면 `null` |
| `level` | String \| null | `normal`(caution 미만) / `caution` / `high`(high 이상). 기준은 설정 `jeonseRatio`. 반올림한 `ratio` 로 판정 |
| `basis` | String | `building` / `dong`. 건물 표본이 `minSampleBuilding` 미만이면 동 × 유형 × 크기로 대신 (F4-2). 법정동 매칭에 실패한 건물은 대신할 동이 없어 `building` |
| `saleCount` | Integer | 계산에 쓴 매매 건수 |
| `jeonseCount` | Integer | 계산에 쓴 전세 건수 |
| `sampleShortage` | Boolean | 둘 중 하나라도 `minSample` 미만 |

```json
{ "houseType": "villa", "size": "r2", "ratio": 0.78, "level": "caution", "basis": "building",
  "saleCount": 14, "jeonseCount": 37, "sampleShortage": false }
```

### 3.6 PageResponse — 페이징 응답

| 필드 | 타입 | 설명 |
|---|---|---|
| `content` | Object[] | 목록 |
| `page` | Integer | 현재 페이지 (0부터) |
| `pageSize` | Integer | 페이지 크기 |
| `totalElements` | Long | 전체 건수 |
| `hasNext` | Boolean | 다음 페이지 여부 |

---

## 4. 화면 API

일반 사용자용 조회 API. 전부 `GET`, 인증 없음, MVP.

### 4.1 동 이름 검색

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/search` |
| 설명 | `"{구} {동}"` 문자열 부분 일치. 서울 **활성 법정동**만. 최근 24개월 전체 거래 수가 많은 순. 필터와 무관 |
| 데모 출처 | `DongSearch` |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `q` | String | O | | 검색어. 공백이면 빈 배열 |
| `limit` | Integer | | `8` | 최대 20 |

**Response** — 배열

| 필드 | 타입 | 설명 |
|---|---|---|
| `[].sggCd` | String | 시군구코드 5자리 |
| `[].guName` | String | 구 이름 |
| `[].bjdCd` | String | 법정동코드 10자리 |
| `[].dongName` | String | 동 이름 |
| `[].tradeCount` | Integer | 최근 24개월 전체 거래 수 |

**Example** — `GET /api/regions/search?q=역삼`

```json
[
  { "sggCd": "11680", "guName": "강남구", "bjdCd": "1168010100", "dongName": "역삼동", "tradeCount": 1843 }
]
```

---

### 4.2 서울 전체 요약 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/seoul` |
| 설명 | 랜딩 "지금 서울은" 타일, 필터 바 보증금 칩 건수. 서울 전체라 **추이는 넣지 않는다** |
| 데모 출처 | 랜딩 `kpi`, `wolseCounts` |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `house`, `size`, `period`, `renew` | | | | 공통 필터 (§2.1) |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `period` | Period | |
| `tradeCount` | Integer | 매매 + 전세 + 월세 거래 수 |
| `sale` | Stat | 매매가 중위값 |
| `jeonse` | Stat | 전세 보증금 중위값 |
| `wolse.bands[]` | Object[] | `{dep, median, count, sampleShortage}` 보증금 구간별 월세 |

**Example**

```json
{
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "tradeCount": 84213,
  "sale":   { "median": 61000, "count": 9120,  "sampleShortage": false },
  "jeonse": { "median": 26500, "count": 31877, "sampleShortage": false },
  "wolse": {
    "bands": [
      { "dep": "d1", "median": 62,  "count": 25110, "sampleShortage": false },
      { "dep": "d2", "median": 58,  "count": 12034, "sampleShortage": false },
      { "dep": "d3", "median": 135, "count": 6072,  "sampleShortage": false }
    ]
  }
}
```

---

### 4.3 구별 지표 목록 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/gus` |
| 설명 | 서울 25개 구 **전부**를 `sggCd` 순으로 준다. 정렬·지도 색 구간은 FE (API4) |
| 데모 출처 | `MapPage`, 랜딩 지도 미리보기 (`deal=wolse` 면 `dep=d1` 고정) |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `house`, `size`, `period`, `renew`, `deal`, `dep` | | | | 공통 필터 (§2.1) |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `period` | Period | |
| `deal` | String | 적용된 거래 유형 |
| `dep` | String \| null | 적용된 보증금 구간. `deal=wolse` 일 때만 |
| `items[].sggCd` | String | 시군구코드 |
| `items[].name` | String | 구 이름 |
| `items[].median` / `count` / `sampleShortage` | Stat | `deal` 기준 중위값 (매매가 / 전세 보증금 / `dep` 구간 월세) |

**Example** — `GET /api/regions/gus?deal=wolse`

```json
{
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "deal": "wolse",
  "dep": "d1",
  "items": [
    { "sggCd": "11110", "name": "종로구", "median": 68, "count": 412, "sampleShortage": false },
    { "sggCd": "11140", "name": "중구",   "median": 71, "count": 388, "sampleShortage": false }
  ]
}
```

---

### 4.4 구 상세 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/gus/{sggCd}` |
| 설명 | 구 머리글 + 매매·전세·월세 카드 3개 |
| 데모 출처 | `GuPage` |

**Path Variables**

| 파라미터 | 타입 | 설명 |
|---|---|---|
| `sggCd` | String | 시군구코드 5자리 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `house`, `size`, `period`, `renew`, `dep` | | | | 공통 필터 (§2.1). `dep` 는 월세 추이 구간 |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `sggCd` | String | 시군구코드 |
| `name` | String | 구 이름 |
| `dongCount` | Integer | 활성 법정동 수 |
| `tradeCount24m` | Integer | 최근 24개월 전체 거래 수 (머리글용, 필터 무관) |
| `period` | Period | |
| `sale`, `jeonse`, `wolse` | DealCards | |

**Example**

```json
{
  "sggCd": "11680",
  "name": "강남구",
  "dongCount": 14,
  "tradeCount24m": 31877,
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "sale":   { "median": 185000, "count": 2210, "sampleShortage": false, "trend": [] },
  "jeonse": { "median": 72000,  "count": 5120, "sampleShortage": false, "trend": [] },
  "wolse":  { "bands": [], "trendDep": "d3", "trend": [] }
}
```

**Error** — `REGION-001`

---

### 4.5 동별 지표 목록 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/dongs` |
| 설명 | `sggCd` 가 있으면 그 구의 **활성 법정동 전체**(거래 없는 동 포함, `bjdCd` 순). 없으면 서울 전체에서 **기간 안 거래가 있는 동**만 정렬·상위 N (같으면 `bjdCd` 순). 폐지된 동(`is_active=false`)은 넣지 않는다 |
| 데모 출처 | `GuPage` 지도·목록, 랜딩 TOP 5 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `sggCd` | String | | | 구 지정 |
| `house`, `size`, `period`, `renew`, `deal`, `dep` | | | | 공통 필터 (§2.1) |
| `minCount` | Integer | | `0` | 이 건수 미만인 동 제외 |
| `sort` | String | `sggCd` 없으면 O | | `high` / `low` / `count` |
| `limit` | Integer | `sggCd` 없으면 O | | 최대 50 |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `period` | Period | |
| `deal` | String | 적용된 거래 유형 |
| `dep` | String \| null | 적용된 보증금 구간 |
| `items[].bjdCd` | String | 법정동코드 |
| `items[].name` | String | 동 이름 |
| `items[].sggCd` | String | 시군구코드 |
| `items[].guName` | String | 구 이름 |
| `items[].median` / `count` / `sampleShortage` | Stat | `deal` 기준 중위값 |

**Example** — 랜딩 "투룸 전세가 낮은 동 TOP 5"
`GET /api/regions/dongs?deal=jeonse&size=r2&sort=low&minCount=5&limit=5`

```json
{
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "deal": "jeonse",
  "dep": null,
  "items": [
    { "bjdCd": "1132010700", "name": "창동", "sggCd": "11320", "guName": "도봉구",
      "median": 14500, "count": 31, "sampleShortage": false }
  ]
}
```

**Error** — `REGION-001`, `COMMON-001` (`sggCd` 없이 `sort`·`limit` 누락)

---

### 4.6 동 상세 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/dongs/{bjdCd}` |
| 설명 | 동 머리글 + 매매·전세·월세 카드 3개 + 주거 유형별 전세가율. `tradeCount24m=0` 이면 FE 는 "거래 없음" 화면을 그린다 |
| 데모 출처 | `DongPage` |

**Path Variables**

| 파라미터 | 타입 | 설명 |
|---|---|---|
| `bjdCd` | String | 법정동코드 10자리 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `house`, `size`, `period`, `renew`, `dep` | | | | 공통 필터 (§2.1) |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `bjdCd` | String | 법정동코드 |
| `name` | String | 동 이름 |
| `sggCd` | String | 시군구코드 |
| `guName` | String | 구 이름 |
| `buildingCount` | Integer | 최근 24개월 거래가 있는 건물 수 |
| `tradeCount24m` | Integer | 최근 24개월 전체 거래 수 (필터 무관) |
| `period` | Period | |
| `sale`, `jeonse`, `wolse` | DealCards | |
| `jeonseRatios[]` | JeonseRatio[] | `house` 필터의 유형마다 1개. `basis` 는 항상 `dong` |

**Example**

```json
{
  "bjdCd": "1168010100",
  "name": "역삼동",
  "sggCd": "11680",
  "guName": "강남구",
  "buildingCount": 27,
  "tradeCount24m": 1843,
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "sale":   { "median": 98500, "count": 212, "sampleShortage": false, "trend": [] },
  "jeonse": { "median": 41000, "count": 388, "sampleShortage": false, "trend": [] },
  "wolse":  { "bands": [], "trendDep": "d1", "trend": [] },
  "jeonseRatios": [
    { "houseType": "apt", "size": "r3", "ratio": 0.55, "level": "normal", "basis": "dong",
      "saleCount": 88, "jeonseCount": 140, "sampleShortage": false },
    { "houseType": "villa", "size": "r2", "ratio": 0.78, "level": "caution", "basis": "dong",
      "saleCount": 14, "jeonseCount": 37, "sampleShortage": false }
  ]
}
```

**Error** — `REGION-002`

---

### 4.7 동 월 부담액 추정 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/regions/dongs/{bjdCd}/monthly-costs` |
| 설명 | 월 부담액 = 월세 + 보증금 × 금리 ÷ 12 (전세는 월세 0). **거래마다 계산한 뒤 중위값**, 만원 단위로 반올림 (PRD F4-5, API6). 월세는 `dep` 구간 안 거래만 |
| 데모 출처 | `RefInfo` |

**Path Variables**

| 파라미터 | 타입 | 설명 |
|---|---|---|
| `bjdCd` | String | 법정동코드 10자리 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `rate` | Decimal | | 설정 `defaultRate` | 금리(%). 0~20, 밖이거나 숫자가 아니면 `400 COMMON-001` |
| `house`, `size`, `period`, `renew`, `dep` | | | | 공통 필터 (§2.1) |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `rate` | Decimal | 적용 금리 (%) |
| `jeonse.median` | Long \| null | 전세 월 부담액 중위값 (만원/월) |
| `jeonse.count` | Integer | 전세 거래 수 |
| `wolse.dep` | String | 적용 보증금 구간. 요청 `dep`, 없으면 서울 전체 최다 구간 (§2.1, API21) |
| `wolse.median` | Long \| null | 월세 월 부담액 중위값 (만원/월) |
| `wolse.count` | Integer | 월세 거래 수 |

**Example** — `GET /api/regions/dongs/1168010100/monthly-costs?rate=4.0`

```json
{
  "rate": 4.0,
  "jeonse": { "median": 137, "count": 388 },
  "wolse":  { "dep": "d1", "median": 79, "count": 96 }
}
```

**Error** — `REGION-002`, `COMMON-001` (`rate` 범위 밖)

---

### 4.8 동의 건물 목록 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/buildings` |
| 설명 | 동 상세의 건물(단지) 목록. 건물마다 거래 유형별 중위값·거래 수와 전세가율 (PRD F2-5). 기간 안 거래(매매 + 전세 + `dep` 구간 월세)가 0건인 건물은 제외 |
| 데모 출처 | `DongPage` 건물 표 |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `bjdCd` | String | O | | 법정동코드 |
| `house`, `size`, `period`, `renew`, `dep` | | | | 공통 필터 (§2.1). `dep` 없으면 서울 전체 최다 구간 (API21) |
| `sort` | String | | `count` | `count`(매매·전세·월세 거래 수 합계 많은 순) / `name`(건물명 순). 같으면 `buildingId` 순. 그 밖의 값은 `400 COMMON-001` |
| `page`, `pageSize` | | | `0`, `30` | 페이징 (§2.2) |

**Response** — PageResponse

| 필드 | 타입 | 설명 |
|---|---|---|
| `content[].buildingId` | Long | 건물 ID |
| `content[].name` | String | 건물명 |
| `content[].houseType` | String | 주거 유형 |
| `content[].jibun` | String | 지번 |
| `content[].sale` | Stat | 매매 |
| `content[].jeonse` | Stat | 전세 |
| `content[].wolse` | Stat + `dep` | 월세 (`dep` 구간) |
| `content[].jeonseRatio` | JeonseRatio | 건물 우선, 부족하면 동 기준 |
| `page`, `pageSize`, `totalElements`, `hasNext` | | §3.6 |

**Example** — `GET /api/buildings?bjdCd=1168010100&house=villa`

```json
{
  "content": [
    {
      "buildingId": 10231,
      "name": "역삼그린빌",
      "houseType": "villa",
      "jibun": "736-12",
      "sale":   { "median": 52000, "count": 2, "sampleShortage": true },
      "jeonse": { "median": 31000, "count": 7, "sampleShortage": false },
      "wolse":  { "dep": "d1", "median": 72, "count": 5, "sampleShortage": false },
      "jeonseRatio": { "houseType": "villa", "size": "r2", "ratio": 0.81, "level": "high", "basis": "dong",
                       "saleCount": 14, "jeonseCount": 37, "sampleShortage": false }
    }
  ],
  "page": 0,
  "pageSize": 30,
  "totalElements": 27,
  "hasNext": false
}
```

**Error** — `REGION-002`, `COMMON-001` (`bjdCd` 누락, `sort`·페이징 값 오류)

---

### 4.9 건물 상세 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/buildings/{buildingId}` |
| 설명 | 건물 머리글 + 매매·전세·월세 카드 3개 + 전세가율 |
| 데모 출처 | `BuildingPage` |

**Path Variables**

| 파라미터 | 타입 | 설명 |
|---|---|---|
| `buildingId` | Long | 건물 ID |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `house`, `size`, `period`, `renew`, `dep` | | | | 공통 필터 (§2.1) |

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `buildingId` | Long | 건물 ID |
| `name` | String | 건물명 |
| `houseType` | String | 주거 유형 |
| `sggCd`, `guName` | String | 구 |
| `bjdCd`, `dongName` | String \| null | 동. 법정동 매칭에 실패한 건물은 `null` (구 이름은 `core.region` 에서) |
| `jibun` | String | 지번 |
| `tradeCount24m` | Integer | 최근 24개월 전체 거래 수 (필터 무관) |
| `areas[]` | Decimal[] | 최근 24개월 거래된 전용면적 (필터 무관, 해제 제외). 중복 제거, 오름차순 |
| `period` | Period | |
| `sale`, `jeonse`, `wolse` | DealCards | |
| `jeonseRatio` | JeonseRatio | 건물 우선, 부족하면 동 × 유형 × 크기 |

`house` 필터에 이 건물 유형이 없으면 카드는 모두 `count: 0`. 안내 문구는 FE 가 `houseType` 으로 판단한다.

**Example**

```json
{
  "buildingId": 10231,
  "name": "역삼그린빌",
  "houseType": "villa",
  "sggCd": "11680",
  "guName": "강남구",
  "bjdCd": "1168010100",
  "dongName": "역삼동",
  "jibun": "736-12",
  "tradeCount24m": 41,
  "areas": [29.6, 38.5, 44.2],
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "sale":   { "median": 52000, "count": 2, "sampleShortage": true,  "trend": [] },
  "jeonse": { "median": 31000, "count": 7, "sampleShortage": false, "trend": [] },
  "wolse":  { "bands": [], "trendDep": "d1", "trend": [] },
  "jeonseRatio": { "houseType": "villa", "size": "r2", "ratio": 0.81, "level": "high", "basis": "dong",
                   "saleCount": 14, "jeonseCount": 37, "sampleShortage": false }
}
```

**Error** — `BUILDING-001`

---

### 4.10 건물 월 부담액 추정 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/buildings/{buildingId}/monthly-costs` |
| 설명 | 4.7 과 같은 계산을 건물 거래로 한다 |
| 데모 출처 | `RefInfo` |

**Path Variables** — `buildingId` (Long)

**Query Parameters / Response** — 4.7 과 같다. `wolse.dep` 기본값도 서울 전체 최다 구간 (API21).

**Error** — `BUILDING-001`, `COMMON-001`

---

### 4.11 건물 개별 실거래 내역 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/buildings/{buildingId}/trades` |
| 설명 | 계약일 최신순 (같은 날은 나중에 적재된 순). 해제 거래 제외 (API19). **기간은 항상 최근 24개월** (PRD F2-6) |
| 데모 출처 | `BuildingPage` 거래 표 |

**Path Variables** — `buildingId` (Long)

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `type` | String | | `all` | `all` / `sale` / `jeonse` / `wolse`. 화면의 거래 탭. 필터 `deal` 과 겹치지 않게 이름을 다르게 둔다. 그 밖의 값은 `400 COMMON-001` |
| `house`, `size`, `renew` | | | | 공통 필터 (§2.1). `period` 는 적용하지 않는다 |
| `page`, `pageSize` | | | `0`, `30` | 페이징 (§2.2) |

**Response** — PageResponse

| 필드 | 타입 | 설명 |
|---|---|---|
| `content[].dealDate` | String | 계약일 `yyyy-MM-dd` |
| `content[].dealType` | String | `sale` / `jeonse` / `wolse` |
| `content[].floor` | Integer \| null | 층 |
| `content[].area` | Decimal | 전용면적 (㎡) |
| `content[].price` | Long \| null | 매매가 (만원). 매매만 |
| `content[].deposit` | Long \| null | 보증금 (만원). 전세·월세만 |
| `content[].monthlyRent` | Long \| null | 월세 (만원). 전세는 0, 매매는 `null` |
| `content[].contractType` | String \| null | `new` / `renewal`. 매매이거나 원천 값이 비면 `null` |
| `content[].reporting` | Boolean | 최근 1개월(신고 진행 중) 거래. 계약월이 집계 마지막 달(`periodEndYm`)이면 `true` |
| `page`, `pageSize`, `totalElements`, `hasNext` | | §3.6 |

**Example** — `GET /api/buildings/10231/trades?type=all&page=0&pageSize=30`

```json
{
  "content": [
    { "dealDate": "2026-10-12", "dealType": "wolse", "floor": 3, "area": 33.12,
      "price": null, "deposit": 1000, "monthlyRent": 55, "contractType": "new", "reporting": true },
    { "dealDate": "2026-09-03", "dealType": "sale", "floor": 2, "area": 44.20,
      "price": 52000, "deposit": null, "monthlyRent": null, "contractType": null, "reporting": false }
  ],
  "page": 0,
  "pageSize": 30,
  "totalElements": 41,
  "hasNext": true
}
```

**Error** — `BUILDING-001`

---

### 4.12 예산으로 동 찾기

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/budget-recommendations` |
| 설명 | 조건과 예산을 모두 만족하는 실거래가 많은 동 순위 (PRD F3). 전세가율은 표시만, 순위에 반영하지 않는다 (P9) |
| 데모 출처 | `BudgetPage` |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `deal` | String | O | | `sale` / `jeonse` / `wolse` |
| `maxPrice` | Long | `deal=sale` 이면 O | | 매매가 상한 (만원) |
| `maxDeposit` | Long | 전세·월세면 O | | 보증금 상한 (만원) |
| `maxRent` | Long | `deal=wolse` 면 O | | 월세 상한 (만원) |
| `house`, `size`, `period`, `renew` | | | | 공통 필터 (§2.1). 월세 보증금 구간(`dep`)은 쓰지 않는다 (보증금은 `maxDeposit` 으로 제한) |
| `sort` | String | | `count` | `count`(예산 안 거래 많은 순, P8) / `low`(중위값 낮은 순, 같으면 거래 많은 순). 마지막은 `bjdCd` 순 |
| `limit` | Integer | | `50` | 1~100 |

- FE URL 의 화면 전용 키는 이름을 바꿔 호출한다: `bt` → `deal`, `maxDep` → `maxDeposit`, `bsort` → `sort`.
- 입력 칸의 처음 값은 설정 `budgetDefaults`(5.1)를 쓴다.

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `period` | Period | |
| `deal` | String | 거래 유형 |
| `totalCount` | Integer | 조건을 만족하는 동 수 (`limit` 무관). 법정동 매칭에 실패한 거래는 동 순위에서 빠지고 `gus` 건수에만 들어간다 |
| `items[].rank` | Integer | 순위 |
| `items[].bjdCd`, `dongName` | String | 동 |
| `items[].sggCd`, `guName` | String | 구 |
| `items[].count` | Integer | 예산 안 실거래 수 |
| `items[].median` | Long | 예산 안 거래의 중위값 (만원). 월세면 월세 |
| `items[].sampleShortage` | Boolean | `count < minSample` (F3-5, 순위에서 빼지 않는다) |
| `items[].mainHouseType` | String | 예산 안 거래가 가장 많은 유형. 같으면 apt → villa → officetel |
| `items[].jeonseRatio` | JeonseRatio \| null | `mainHouseType` 의 동 기준 전세가율 (참고) |
| `gus[]` | Object[] | 25개 구 전부. `{sggCd, name, count}` 구별 예산 안 거래 수 (지도용) |

지도 강조(상위 10개 동이 있는 구)는 FE 가 `items` 에서 고른다.

**Example** — `GET /api/budget-recommendations?deal=wolse&maxDeposit=3000&maxRent=60&size=r15`

```json
{
  "period": { "months": 12, "from": "2025-11", "to": "2026-10" },
  "deal": "wolse",
  "totalCount": 132,
  "items": [
    {
      "rank": 1,
      "bjdCd": "1121510500", "dongName": "화양동",
      "sggCd": "11215", "guName": "광진구",
      "count": 214,
      "median": 52,
      "sampleShortage": false,
      "mainHouseType": "villa",
      "jeonseRatio": { "houseType": "villa", "size": "r15", "ratio": 0.72, "level": "caution", "basis": "dong",
                       "saleCount": 21, "jeonseCount": 66, "sampleShortage": false }
    }
  ],
  "gus": [
    { "sggCd": "11215", "name": "광진구", "count": 1032 }
  ]
}
```

**Error** — `BUDGET-001` (거래 유형별 필수 상한 누락), `COMMON-001` (`deal` 누락, 음수 상한, `sort`·`limit` 값 오류)

---

## 5. 설정 API

PRD §9 의 설정값(크기 구간, 보증금 구간, 전세가율 기준, 기본 금리, 표본 부족 기준)과 예산 입력 기본값.

| 단계 | 설정 저장 위치 | 변경 방법 |
|---|---|---|
| MVP | `application.yml` (`ziplog.settings.*`) | 파일 수정 후 API 재배포 |
| 2차 | DB 설정 테이블 (API-O11) | 5.2 호출. 재배포 없이 바로 반영 |

### 5.1 설정값·기준일 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/meta` |
| 설명 | 설정값, 코드별 한글 라벨, 데이터 기준일. 데모 `CONFIG` 를 대체한다 |
| 인증 / 단계 | 없음 / MVP |

**Request** — 없음

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `dataDate` | String | 데이터 기준일 (core 반영 최신 시각의 KST 날짜, API17) `yyyy-MM-dd`. 반영 이력이 없으면 `null` |
| `periodEndYm` | String | 집계 마지막 달 `yyyy-MM` |
| `trendMonths` | Integer | 추이 개월 수 (24) |
| `houseTypes[]` | Object[] | `{code, label}` 주거 유형 |
| `dealTypes[]` | Object[] | `{code, label}` 거래 유형 |
| `contractTypes[]` | Object[] | `{code, label}` 전월세 계약구분 (`new` 신규 / `renewal` 갱신, 4.11) |
| `jeonseRatioLevels[]` | Object[] | `{code, label}` 전세가율 등급 (`normal` 일반 / `caution` 주의 / `high` 높음) |
| `ratioBases[]` | Object[] | `{code, label}` 전세가율 계산 단위 (`building` 건물 기준 / `dong` 동 평균 기준, F4-2) |
| `sizeBands[]` | Object[] | `{code, label, minArea, maxArea}` 크기 구간. 하한 초과·상한 이하, `null` 은 제한 없음 |
| `depositBands[]` | Object[] | `{code, label, min, max}` 월세 보증금 구간 (만원) |
| `jeonseRatio.caution` | Decimal | 주의 기준 (0.7) |
| `jeonseRatio.high` | Decimal | 높음 기준 (0.8) |
| `defaultRate` | Decimal | 월 부담액 기본 금리 (%) |
| `minSample` | Integer | 표본 부족 기준 (5) |
| `minSampleBuilding` | Integer | 건물 단위 전세가율 최소 표본 (3) |
| `budgetDefaults.maxPrice` | Long | 예산 입력 기본값: 매매가 상한 (만원) |
| `budgetDefaults.jeonseMaxDeposit` | Long | 예산 입력 기본값: 전세 보증금 상한 (만원) |
| `budgetDefaults.wolseMaxDeposit` | Long | 예산 입력 기본값: 월세 보증금 상한 (만원) |
| `budgetDefaults.maxRent` | Long | 예산 입력 기본값: 월세 상한 (만원) |

**Example**

```json
{
  "dataDate": "2026-11-28",
  "periodEndYm": "2026-10",
  "trendMonths": 24,
  "houseTypes": [
    { "code": "apt", "label": "아파트" },
    { "code": "villa", "label": "빌라" },
    { "code": "officetel", "label": "오피스텔" }
  ],
  "dealTypes": [
    { "code": "sale", "label": "매매" },
    { "code": "jeonse", "label": "전세" },
    { "code": "wolse", "label": "월세" }
  ],
  "sizeBands": [
    { "code": "r1",  "label": "원룸",        "minArea": null, "maxArea": 26 },
    { "code": "r15", "label": "1.5룸",       "minArea": 26,   "maxArea": 36 },
    { "code": "r2",  "label": "투룸",        "minArea": 36,   "maxArea": 50 },
    { "code": "r3",  "label": "쓰리룸 이상", "minArea": 50,   "maxArea": null }
  ],
  "depositBands": [
    { "code": "d1", "label": "1천만 이하", "min": null, "max": 1000 },
    { "code": "d2", "label": "1천~5천만",  "min": 1000, "max": 5000 },
    { "code": "d3", "label": "5천만 초과", "min": 5000, "max": null }
  ],
  "jeonseRatio": { "caution": 0.7, "high": 0.8 },
  "defaultRate": 4.0,
  "minSample": 5,
  "minSampleBuilding": 3,
  "budgetDefaults": { "maxPrice": 60000, "jeonseMaxDeposit": 25000, "wolseMaxDeposit": 3000, "maxRent": 60 }
}
```

---

### 5.2 설정값 변경

| 항목 | 내용 |
|---|---|
| Method | `PATCH` |
| URL | `/api/admin/settings` |
| 설명 | 보낸 항목만 바꾼다. 바꾸면 화면·설정 조회 캐시를 비운다 |
| 인증 / 단계 | **필수 / 2차** |

**Request Body** — 모든 필드 선택. 보낸 것만 바뀐다.

| 필드 | 타입 | 설명 |
|---|---|---|
| `sizeBands[]` | Object[] | `{code, label, minArea, maxArea}`. **코드는 바꿀 수 없다** (FE URL 키). 경계·라벨만 변경 |
| `depositBands[]` | Object[] | `{code, label, min, max}`. 코드 변경 불가 |
| `jeonseRatio` | Object | `{caution, high}` |
| `defaultRate` | Decimal | 0~20 |
| `minSample` | Integer | 1 이상 |
| `minSampleBuilding` | Integer | 1 이상 |
| `budgetDefaults` | Object | 5.1 과 같은 모양 |

검증 (실패 시 `400 SETTING-001`)
- 구간 배열은 기존 코드를 모두, 같은 순서로 담는다. 경계는 오름차순으로 끊김 없이 이어지고, 첫 하한·마지막 상한은 `null`
- `jeonseRatio.caution < jeonseRatio.high`

**Example**

```http
PATCH /api/admin/settings
X-Admin-Key: ****
Content-Type: application/json

{ "defaultRate": 3.8, "jeonseRatio": { "caution": 0.7, "high": 0.85 } }
```

**Response** — 바뀐 뒤의 5.1 응답 전체

**Error** — `AUTH-001`, `SETTING-001`

---

## 6. 배치 실행 API

관리자가 재수집을 요청하고 수집 상태를 확인하는 API. **전부 인증 필수, 2차 개발.**
API 는 요청 테이블에 넣기만 하고, 실제 수집은 `ziplog-batch` 가 1분마다 가져가 실행한다 (TRD A4~A6).

### 6.0 2차 전까지의 운영 방법

| 할 일 | 방법 |
|---|---|
| 정기 수집 | batch `@Scheduled` 가 자동으로 요청을 만든다 (TRD A10) |
| 수동 재수집 | 서버에서 one-shot 실행 (`docker compose run …`, TRD §1.3) |
| 수집 현황 확인 | DB 에서 `raw.collect_job` 조회 |

### 6.1 재수집 요청

| 항목 | 내용 |
|---|---|
| Method | `POST` |
| URL | `/api/admin/collect-requests` |
| 설명 | `(데이터 종류 × 구 × 월)` 범위를 재수집 요청한다. 요청은 `PENDING` 으로 저장되고 batch 가 처리한다 |
| 인증 / 단계 | **필수 / 2차** |

**Request Body**

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `dataTypes[]` | String[] | O | `APT_TRADE`, `APT_RENT`, `RH_TRADE`, `RH_RENT`, `OFFI_TRADE`, `OFFI_RENT` (SDD-002 D2). `raw.collect_job.api_type` 과 같은 코드 |
| `sggCds[]` | String[] | | 시군구코드. 비우면 수집 대상 구 전체 (`core.region.collect_enabled`) |
| `fromYm` | String | O | 시작 월 `yyyy-MM` |
| `toYm` | String | O | 끝 월 `yyyy-MM`. 이번 달까지 가능 |
| `reason` | String | | 요청 사유 (최대 200자) |

검증
- `fromYm ≤ toYm`. 시작 월은 제공 시작월 이후 (매매 2006-01, 전월세 2011-01) → 아니면 `COMMON-001`
- 수집 단위 수(종류 × 구 × 월)가 한도(설정, 기본 1,000)를 넘으면 `COLLECT-002`. 공공데이터 일일 한도(API 당 10,000건)를 지키기 위해서다
- 같은 단위가 이미 `PENDING` / `RUNNING` 인 요청에 들어 있으면 `COLLECT-003`

**Response** — `202 Accepted`

| 필드 | 타입 | 설명 |
|---|---|---|
| `requestId` | Long | 요청 ID (`raw.collect_request.collect_request_id`) |
| `status` | String | `PENDING` |
| `unitCount` | Integer | 수집 단위 수 (종류 × 구 × 월) |
| `requestedAt` | String | 요청 시각 |

**Example**

```http
POST /api/admin/collect-requests
X-Admin-Key: ****
Content-Type: application/json

{ "dataTypes": ["APT_TRADE", "APT_RENT"], "sggCds": ["11680"], "fromYm": "2026-09", "toYm": "2026-10",
  "reason": "9~10월 해제 거래 반영" }
```

```json
{ "requestId": 57, "status": "PENDING", "unitCount": 4, "requestedAt": "2026-12-08T10:12:03+09:00" }
```

**Error** — `AUTH-001`, `COMMON-001`, `COLLECT-002`, `COLLECT-003`

---

### 6.2 재수집 요청 목록 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/admin/collect-requests` |
| 설명 | 최신 요청순. 수동 요청과 정기 수집 요청을 함께 보여 준다 |
| 인증 / 단계 | **필수 / 2차** |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `status` | String | | 전체 | `PENDING` / `RUNNING` / `DONE` / `FAILED` |
| `source` | String | | 전체 | `MANUAL`(6.1) / `SCHEDULED`(정기 수집) |
| `page`, `pageSize` | | | `0`, `30` | 페이징 (§2.2) |

**Response** — PageResponse

| 필드 | 타입 | 설명 |
|---|---|---|
| `content[].requestId` | Long | 요청 ID |
| `content[].source` | String | `MANUAL` / `SCHEDULED` |
| `content[].status` | String | 요청 상태 |
| `content[].dataTypes[]` | String[] | 데이터 종류 |
| `content[].sggCount` | Integer | 대상 구 수 |
| `content[].fromYm`, `toYm` | String | 대상 기간 |
| `content[].unitCount` | Integer | 전체 단위 수 |
| `content[].successCount` | Integer | 성공 단위 수 |
| `content[].failedCount` | Integer | 실패 단위 수 |
| `content[].requestedAt` | String | 요청 시각 |
| `content[].finishedAt` | String \| null | 완료 시각 |

**Error** — `AUTH-001`

---

### 6.3 재수집 요청 상세 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/admin/collect-requests/{requestId}` |
| 설명 | 요청 하나의 상태와 단위별 수집 결과(`raw.collect_job`) |
| 인증 / 단계 | **필수 / 2차** |

**Path Variables** — `requestId` (Long)

**Response**

| 필드 | 타입 | 설명 |
|---|---|---|
| `requestId` | Long | 요청 ID |
| `source` | String | `MANUAL` / `SCHEDULED` |
| `status` | String | `PENDING` / `RUNNING` / `DONE` / `FAILED` |
| `dataTypes[]`, `sggCds[]`, `fromYm`, `toYm`, `reason` | | 요청 내용 |
| `unitCount`, `successCount`, `failedCount` | Integer | 단위 수 |
| `requestedAt`, `startedAt`, `finishedAt` | String \| null | 시각 |
| `batchJobExecutionId` | Long \| null | Spring Batch 실행 ID |
| `errorMessage` | String \| null | 요청 단위 실패 사유 |
| `jobs[]` | Object[] | 단위별 결과. 필드는 6.4 `content[]` 와 같다 |

**Example**

```json
{
  "requestId": 57,
  "source": "MANUAL",
  "status": "FAILED",
  "dataTypes": ["APT_TRADE", "APT_RENT"],
  "sggCds": ["11680"],
  "fromYm": "2026-09",
  "toYm": "2026-10",
  "reason": "9~10월 해제 거래 반영",
  "unitCount": 4,
  "successCount": 3,
  "failedCount": 1,
  "requestedAt": "2026-12-08T10:12:03+09:00",
  "startedAt": "2026-12-08T10:13:00+09:00",
  "finishedAt": "2026-12-08T10:16:41+09:00",
  "batchJobExecutionId": 812,
  "errorMessage": null,
  "jobs": [
    { "collectJobId": 9031, "dataType": "APT_RENT", "sggCd": "11680", "dealYm": "2026-10", "status": "FAILED",
      "totalCount": 1532, "loadedCount": 1000, "resultCode": "000", "errorMessage": "2페이지 응답 시간 초과",
      "startedAt": "2026-12-08T10:15:10+09:00", "finishedAt": "2026-12-08T10:16:41+09:00", "coreAppliedAt": null }
  ]
}
```

**Error** — `AUTH-001`, `COLLECT-001`

---

### 6.4 수집 현황 조회

| 항목 | 내용 |
|---|---|
| Method | `GET` |
| URL | `/api/admin/collect-jobs` |
| 설명 | `raw.collect_job` 조회. 기본은 **단위별 마지막 결과**만 보여 줘서, 실패한 구·월을 찾아 6.1 로 재수집할 수 있게 한다 |
| 인증 / 단계 | **필수 / 2차** |

**Query Parameters**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---|---|---|---|---|
| `dataType` | String | | 전체 | `APT_TRADE` / `APT_RENT` … |
| `sggCd` | String | | 전체 | 시군구코드 |
| `fromYm`, `toYm` | String | | 최근 24개월 | 대상 월 범위 `yyyy-MM` |
| `status` | String | | 전체 | `RUNNING` / `SUCCESS` / `FAILED` |
| `latestOnly` | Boolean | | `true` | `true` 면 단위 `(종류, 구, 월)` 마다 마지막 job 하나만 |
| `page`, `pageSize` | | | `0`, `30` | 페이징 (§2.2) |

**Response** — PageResponse

| 필드 | 타입 | 설명 |
|---|---|---|
| `content[].collectJobId` | Long | |
| `content[].dataType` | String | `api_type` |
| `content[].sggCd` | String | `lawd_cd` |
| `content[].dealYm` | String | `deal_ymd` → `yyyy-MM` |
| `content[].status` | String | `RUNNING` / `SUCCESS` / `FAILED` |
| `content[].totalCount` | Integer \| null | API `totalCount` |
| `content[].loadedCount` | Integer \| null | 적재 행 수 |
| `content[].resultCode` | String \| null | API `resultCode` |
| `content[].errorMessage` | String \| null | 실패 사유 |
| `content[].startedAt`, `finishedAt` | String \| null | 시각 |
| `content[].coreAppliedAt` | String \| null | core 반영 시각. `null` 이면 미반영 |
| `page`, `pageSize`, `totalElements`, `hasNext` | | §3.6 |

**Example** — 실패한 단위만: `GET /api/admin/collect-jobs?status=FAILED`

**Error** — `AUTH-001`, `COMMON-001`

---

## 7. 오류 코드

컨벤션 §9 형식 `{"success": false, "code": "…", "message": "…"}`.

| 코드 | HTTP | 메시지 | 영역 | 발생 조건 |
|---|---|---|---|---|
| `COMMON-001` | 400 | 잘못된 요청 파라미터입니다. | 공통 | 허용 값·범위 밖, 필수 파라미터 누락 |
| `AUTH-001` | 401 | 관리자 인증이 필요합니다. | 설정·배치 | `/api/admin/**` 인증 실패 |
| `REGION-001` | 404 | 해당 구를 찾을 수 없습니다. | 화면 | `core.region` 에 없는 `sggCd` (4.4, 4.5) |
| `REGION-002` | 404 | 해당 동을 찾을 수 없습니다. | 화면 | 서울 활성 법정동이 아닌 `bjdCd` (4.6, 4.7, 4.8) |
| `BUILDING-001` | 404 | 해당 건물을 찾을 수 없습니다. | 화면 | 없는 `buildingId` (4.9, 4.10, 4.11) |
| `BUDGET-001` | 400 | 거래 유형에 맞는 예산을 입력해 주세요. | 화면 | 4.12 에서 `deal` 별 필수 상한 누락 |
| `SETTING-001` | 400 | 설정값이 올바르지 않습니다. | 설정 | 5.2 검증 실패 |
| `COLLECT-001` | 404 | 해당 수집 요청을 찾을 수 없습니다. | 배치 | 없는 `requestId` (6.3) |
| `COLLECT-002` | 400 | 한 번에 요청할 수 있는 수집 범위를 넘었습니다. | 배치 | 6.1 단위 수 한도 초과 |
| `COLLECT-003` | 409 | 이미 진행 중인 수집 요청과 범위가 겹칩니다. | 배치 | 6.1 같은 단위가 `PENDING`/`RUNNING` |

---

## 8. 집계 방식

**SDD-001 mart 로는 화면 API 를 만들 수 없다.** mart 에 화면의 필터 축이 없다.

| 화면에 필요한 축 | SDD-001 mart | 비고 |
|---|---|---|
| 주거 유형 다중 선택 (apt / villa / officetel) | 아파트만 | SDD-002 유형 통합 core 로 해결 |
| 크기 구간 `r1~r3` (~26 / 36 / 50㎡) | `area_band` (`~40`, `40~60` …) | 구간 경계가 다르다 (PRD §7.2) |
| 신규 / 갱신 | 없음 (`renewal_count` 만) | PRD §11 `contract_type` 축 |
| 월세 보증금 구간 | 없음 | |
| **6·12개월 중위값** | 월별 중위값 | **월별 중위값을 합쳐 기간 중위값을 낼 수 없다** |
| 월 부담액 (금리 입력) | 없음 | 거래별 계산이 필요 |

그래서 1차 구현은 **core 를 `percentile_cont` 로 직접 집계**한다 (API11). 캐시는 측정 후 도입한다 (API18). 구현 설계는 [SDD-004](sdd/004-query-api.md).

- 범위 조건은 `(sgg_cd, deal_date)`, `(bjd_cd, deal_date)`, `(building_id, deal_date)` 인덱스를 탄다 (SDD-002 D8)
- 크기·보증금 구간은 **조회 시점에 설정값으로 판정**한다. core 에 구간 컬럼을 저장하면 5.2 로 경계를 바꿀 때 재계산이 필요해진다 (API-O12)
- 가장 무거운 호출은 4.2(서울 전체), 4.3(구 25개 group by), 4.12(서울 전체 동 group by). 실데이터 적재 후 응답 시간을 재고, 느리면 집계용 mart 를 추가한다 (API-O4)

---

## 9. 결정 기록

| ID | 결정 | 근거 |
|---|---|---|
| API1 | 화면 API 는 **리소스 중심** 경로 + 구·동·건물이 **같은 응답 모양**(`DealCards`)을 쓴다. 화면별 BFF 엔드포인트는 만들지 않는다 | 데모에서 구·동·건물 카드가 같은 컴포넌트다. 랜딩 타일·칩 건수도 서울 요약 하나로 재사용된다 |
| API2 | 공통 필터 파라미터는 **FE URL 쿼리 키·값과 똑같이** 둔다 | FE 가 URL 쿼리를 그대로 전달한다. 변환 코드와 불일치 버그가 없다 |
| API3 | 페이징은 `page` / `pageSize`. Spring `Pageable` 기본 바인딩을 쓰지 않는다 | `size` 가 크기 필터 이름이다 |
| API4 | 구 25개·구 안 동 목록은 전체를 내려주고 **정렬·색 구간은 FE** 가 한다. 서버 정렬은 서울 전체 동·건물·예산만 | 수십 건이라 정렬마다 재호출할 이유가 없다. 지도와 목록이 같은 응답을 쓴다 |
| API5 | 중위값, 표본 부족, 전세가율 등급·계산 단위는 **서버가 계산**한다. FE 는 표시만 | 기준값이 바뀌어도 화면마다 판정이 갈라지지 않는다 |
| API6 | 월 부담액은 `rate` 를 받는 **별도 엔드포인트** | 금리 입력이 카드 재조회를 일으키지 않는다. 월세 월 부담액 중위값은 거래별 계산이라 FE 가 만들 수 없다 |
| API7 | `deal=wolse` 이고 `dep` 가 없으면 서버가 서울 전체 최다 구간을 적용하고 응답에 돌려준다 | FE 가 기본 구간을 알려고 먼저 한 번 더 호출하지 않아도 된다 |
| API8 | 화면·설정 API 응답 코드값은 **소문자 코드**, 한글 라벨은 `/api/meta` | 코드가 URL 에 들어가 안정된 키가 필요하다. 컨벤션 §5 를 이에 맞춰 갱신했다 (SDD-004 D6) |
| API9 | 성공 응답은 감싸지 않는다. 오류만 `ErrorResponse` | 컨벤션 §9·§10 |
| API10 | 건물은 `/api/buildings` + 숫자 `buildingId`. 아파트 단지도 같은 리소스 | 화면은 주거 유형과 무관하게 "건물"로 다룬다. 식별 방식은 API-O1 |
| API11 | 1차 집계는 **core 직접 집계**. 캐시(API18)·mart 추가는 측정 후 | §8 |
| API12 | 경계 GeoJSON 은 **FE 정적 파일**, 네이버 검색 링크·구 타일 배치도 FE. API 에 두지 않는다 | 정적이거나 이름으로 만들 수 있다 (PRD P11, §9). GeoJSON 은 `sggCd`/`bjdCd` 속성으로 API 응답과 연결 |
| API13 | API 를 **화면 / 설정 / 배치 실행** 세 영역으로 나눈다. 관리자용(설정 변경·배치 실행)은 `/api/admin/**` 아래에 둔다 | 사용자와 인증 여부가 영역별로 다르다. 경로 접두어 하나로 인증·프록시 차단 규칙을 걸 수 있다 |
| API14 | **관리자 페이지(화면)는 만들지 않고** 관리자 기능은 API 로만 제공한다 | 관리자가 1명이다. 화면·로그인 UI 를 만드는 비용에 비해 얻는 게 적다 |
| API15 | 관리자 API 는 **인증과 함께 2차 개발**. MVP 는 화면 API + 설정 조회만 연다 | 인증 없이 재수집을 열면 누구나 공공데이터 일일 한도를 소진시킬 수 있다. 2차 전까지는 §6.0 방식으로 운영 |
| API16 | 배치 실행 API 의 코드값은 **DB 코드 그대로** (`APT_TRADE`, `PENDING`) | 관리자 API 는 DB 상태를 그대로 보는 용도라 변환하지 않는다. URL 공유도 없다 |
| API17 | 데이터 기준일 `dataDate` = `max(raw.collect_job.core_applied_at)` 의 KST 날짜. 집계 마지막 달은 그 전달 | core 가 실제로 바뀐 시점이라 화면 숫자와 기준일이 어긋나지 않는다 (API-O6, SDD-004 D5) |
| API18 | MVP 는 응답 캐시·`ETag` 를 두지 않는다 | 측정 없이 넣으면 무효화 버그만 는다. 백필 후 API-O4 측정으로 정한다 (SDD-004 D4) |
| API19 | 매매 해제 거래(`is_canceled`)는 모든 집계·내역에서 뺀다 | 성사되지 않은 가격이다 (SDD-004 D8) |
| API20 | `renew` 미포함 = 갱신(`RENEWAL`)만 제외. 계약구분이 빈 거래는 신규로 본다 | 모르는 건을 버리지 않고, 계약구분이 없던 옛 기간이 비지 않는다 (API-O3, SDD-004 D7) |
| API21 | `dep` 기본값은 모든 API 에서 **서울 전체 최다 구간** 하나 (구·동 목록, 상세 추이, 건물 목록, 월 부담액) | 화면 어디서든 처음 선택된 보증금 구간이 같다 (API-O2, SDD-004 D9) |
| API22 | 전세가율은 `size=all` 이면 그 유형·계산 단위에서 전세 거래가 가장 많은 크기 구간으로 계산한다 | 같은 크기끼리 나눠야 의미가 있다 (API-O8, PRD F4-7, SDD-004 D10) |
| API23 | 크기·보증금 구간은 조회할 때 설정값 경계로 판정한다. core 에 구간 컬럼을 두지 않는다 | 경계를 바꿔도 재계산이 없다 (API-O12, SDD-002 D7, SDD-004 D11) |

---

## 10. 열린 이슈

| ID | 이슈 | 제안 / 확인 방법 |
|---|---|---|
| API-O1 | `buildingId` 가 무엇을 가리키나. 아파트는 `core.apt_complex.complex_id`, 빌라·오피스텔은 아직 테이블이 없다. 유형별 테이블이면 id 가 겹친다 | **해소** (SDD-002 D3·D5): 유형 통합 `core.building`, `buildingId = building_id` |
| API-O2 | 건물 목록 월세 열: 데모는 `dep` 가 없으면 **보증금 구간을 섞어** 중위값을 낸다. PRD P4 와 어긋난다 | **해소** (API21): 서울 전체 최다 구간을 적용하고 `wolse.dep` 로 돌려준다 |
| API-O3 | `contract_type` 이 빈 거래(실측 4.5%)를 `renew` 미포함일 때 넣을지 | **해소** (API20): 신규로 보고 넣는다. 백필 후 연도별 NULL 비율로 재확인 (PRD P-O2) |
| API-O4 | core 직접 집계 성능 (특히 4.2, 4.3, 4.12) | 실데이터 적재 후 p95 측정. 목표 예: 캐시 미스 500ms 이하 |
| API-O5 | 동 검색을 서버에서 할지, 서울 법정동 전체(약 470개)를 받아 FE 에서 할지 | 서버 검색으로 시작. 거래 수 정렬에 서버 데이터가 필요하다 |
| API-O6 | 집계 마지막 달을 서버 시계로 정할지 기준일로 정할지 | **해소** (API17): 기준일 기준. 기준일 = `max(core_applied_at)` |
| API-O7 | 패키지 배치. 컨벤션 도메인은 `region / complex / trade / rent` 인데 API 는 `regions / buildings / budget-recommendations / meta / admin` | **해소** (SDD-004 D1): `region, building, budget, meta, stat(공용 집계), common`. 2차에 `setting`, `collect`. `CLAUDE.md`·컨벤션·TRD A12 갱신 |
| API-O8 | `size=all` 일 때 전세가율 크기 구간. 데모는 "그 유형의 전세 거래가 가장 많은 구간" | **해소** (API22): 데모 규칙 유지 + 응답 `size` 로 표시. PRD F4-7 추가 |
| API-O9 | 빌라가 많은 동은 건물이 수백 개다 | 4.8 페이징(기본 30) + 거래 수 순 |
| API-O10 | 관리자 인증 방식 (2차) | 제안: `X-Admin-Key` 헤더 + `.env` 관리자 키, 외부 프록시에서 `/api/admin/**` 차단. Spring Security 도입 범위는 2차에서 결정 |
| API-O11 | 설정을 DB 에 두면 API 가 쓰는 테이블이 **재수집 요청 테이블 외에 하나 더** 생긴다. TRD A4("API 는 요청 테이블에만 쓴다")와 어긋난다 | 2차에서 설정 테이블 추가 시 TRD A4 를 "요청·설정 테이블" 로 갱신. 스키마는 SDD 에 추가 |
| API-O12 | 크기·보증금 구간을 조회 시점에 판정하면 인덱스를 못 탈 수 있다. core 에 구간 컬럼을 두면 경계 변경 시 재계산이 필요하다 | **해소** (API23): 조회 시점 판정. 느리면 API-O4 측정 결과로 다시 본다 |
| API-O13 | 재수집 요청 테이블 스키마와 `raw.collect_job` 연결 방법 (6.2·6.3 의 `source`, 단위 수 집계 근거) | **해소** (SDD-003 §4): `raw.collect_request` (`requestId = collect_request_id`), `raw.collect_job.collect_request_id` 로 단위 결과 연결 |
