# 그림으로 보는 ziplog-BE

설계 문서(SDD)의 흐름을 그림으로 옮긴 것. **원본은 HTML** 이고, 아래 SVG 는 GitHub 에서 보이도록 뽑은 사본이다.

| 페이지 | 원문 | 브라우저로 열기 (설명 포함) |
|---|---|---|
| 수집 배치는 이렇게 돈다 | [SDD-003](../sdd/003-collect-pipeline.md) | [`batch-pipeline.html`](batch-pipeline.html) |
| 조회 API 는 이렇게 응답한다 | [SDD-004](../sdd/004-query-api.md) | [`api-request-flow.html`](api-request-flow.html) |
| 수집 배치, 왜 이렇게 만들었나 (설계 결정·트레이드오프, 면접 대비) | SDD-001·003, TRD | [`batch-deep-dive.html`](batch-deep-dive.html) |
| CollectUnitTasklet 은 이렇게 돈다 (collectStep 코드 따라가기) | SDD-003 D3·D4·D9 | [`collect-unit-tasklet.html`](collect-unit-tasklet.html) |
| 서버는 이렇게 떠 있다 (운영 서버 구성·기동 순서) | [SDD-005](../sdd/005-deploy.md) | [`server-architecture.html`](server-architecture.html) |

- HTML 은 파일을 더블클릭해 브라우저로 연다. 그림마다 짧은 설명이 붙어 있다
- 그림을 고칠 때는 HTML 을 고친 뒤 `python scripts/export_diagrams.py` 로 `svg/` 를 다시 만든다
- 스타일은 [diagram-design](https://github.com/cathrynlavery/diagram-design) 규칙을 따른다 (4px 그리드, 직각 연결선, 강조색 `#bf4520` 은 그림당 2곳까지)

---

## 수집 배치 (SDD-003)

### ① 한눈에 보기

수동·정기 요청이 대기열에 쌓이고, 폴러가 1분마다 1건씩 `collectJob` 을 실행한다. Job 은 **수집(API → raw) → 정제(raw → core)** 두 Step 을 차례로 돈다.

![수집 배치 전체 흐름](svg/batch-overview.svg)

### ② 단위 하나의 처리 순서

단위 = (종류, 구, 월). 순서는 종류 → 구 코드 오름차순 → 오래된 달부터. 정제는 단위 하나가 트랜잭션 하나다.

![단위 하나의 수집·정제 순서](svg/batch-unit.svg)

### ③ 상태 변화

![수집 요청과 단위 기록의 상태](svg/batch-state.svg)

### ④ CollectUnitTasklet 따라가기

`execute()` 한 번에 단위 하나. 진행 위치는 `ExecutionContext` 의 `unitIndex`, 쓰기는 전부 `REQUIRES_NEW` 로 바로 커밋한다.

![CollectUnitTasklet 의 반복 루프](svg/tasklet-loop.svg)

![수집 요청을 단위 12개로 펼친 예](svg/tasklet-units.svg)

![단위 하나를 수집하는 호출 순서](svg/tasklet-sequence.svg)

![execute() 한 번의 트랜잭션 경계](svg/tasklet-tx.svg)

![단위 수집 결과에 따른 처리](svg/tasklet-failure.svg)

---

## 조회 API (SDD-004)

### ① 요청이 지나가는 층

화면 패키지(region · building · budget · meta)가 공용 집계 `stat` 을 부른다. 존재 확인만 Repository 를 직접 조회한다.

![조회 API 의 계층 구조](svg/api-layers.svg)

### ② 화면별로 부르는 API

![화면별 호출 API](svg/api-screens.svg)

### ③ 동 상세 한 번의 호출 순서

구 상세(4.4)·건물 상세(4.9)도 같은 순서이고, 집계 SQL 의 지역 조건만 다르다.

![동 상세 조회 시퀀스](svg/api-sequence.svg)

---

## 서버 배포 (SDD-005)

### ① 서버 구성

OCI 서버 한 대의 docker compose 에 db · batch · api · nginx · certbot. 지금은 **db · batch 만 띄워 서버에서 수집**하고, 외부 공개는 `--profile public` 으로 더한다. 밖에서 들어오는 길은 nginx 하나다.

![운영 서버 구성](svg/deploy-overview.svg)

### ② 실행 모드와 기동 순서

앞 컨테이너가 healthy 가 되어야 다음이 뜬다. api 는 batch 의 Flyway 가 끝난 뒤에 뜬다.

![실행 모드와 기동 순서](svg/deploy-startup.svg)
