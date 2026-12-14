"""
DB 메타데이터로 Mermaid ERD 생성 -> docs/erd/

사용: python scripts/gen_erd.py   (ziplog-db 컨테이너 실행 + 마이그레이션 적용 상태에서)
- 컬럼/타입/PK/FK/UK/주석, 실제 FK 관계는 DB 에서 읽는다
- FK 가 없는 논리 참조(raw -> core 출처)는 아래 LOGICAL_REL 에서 관리한다
- 결과는 docs/erd/README.md 하나 (mermaid 를 md 안에 넣는다. .mmd 파일은 만들지 않는다)
"""
import collections
import pathlib
import re
import subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "erd"
SCHEMAS = ("raw", "core", "mart")
LAYER = {"raw": "원천", "core": "정제", "mart": "집계"}

# (부모, 카디널리티, 자식, 라벨) — 점선(..) = FK 미설정 논리 참조
LOGICAL_REL = [
    ("raw.molit_apt_trade_raw", "||..o|", "core.trade", "raw_id (APT)"),
    ("raw.molit_rh_trade_raw", "||..o|", "core.trade", "raw_id (VILLA)"),
    ("raw.molit_offi_trade_raw", "||..o|", "core.trade", "raw_id (OFFICETEL)"),
    ("raw.molit_apt_rent_raw", "||..o|", "core.rent", "raw_id (APT)"),
    ("raw.molit_rh_rent_raw", "||..o|", "core.rent", "raw_id (VILLA)"),
    ("raw.molit_offi_rent_raw", "||..o|", "core.rent", "raw_id (OFFICETEL)"),
]

SQL_COLUMNS = f"""
SELECT c.table_schema, c.table_name, c.column_name, c.udt_name, coalesce(c.character_maximum_length::text, ''),
       c.is_nullable, coalesce(col_description(t.oid, c.ordinal_position), ''),
       EXISTS (SELECT 1 FROM pg_constraint k JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = ANY (k.conkey)
               WHERE k.conrelid = t.oid AND k.contype = 'p' AND a.attname = c.column_name),
       EXISTS (SELECT 1 FROM pg_constraint k JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = ANY (k.conkey)
               WHERE k.conrelid = t.oid AND k.contype = 'f' AND a.attname = c.column_name),
       EXISTS (SELECT 1 FROM pg_constraint k JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = ANY (k.conkey)
               WHERE k.conrelid = t.oid AND k.contype = 'u' AND a.attname = c.column_name),
       coalesce(obj_description(t.oid, 'pg_class'), '')
FROM information_schema.columns c
JOIN pg_class t ON t.relname = c.table_name
JOIN pg_namespace n ON n.oid = t.relnamespace AND n.nspname = c.table_schema
WHERE c.table_schema IN {SCHEMAS}
ORDER BY c.table_schema, c.table_name, c.ordinal_position
"""

SQL_FKS = f"""
SELECT k.conrelid::regclass::text, k.confrelid::regclass::text, string_agg(a.attname, ',' ORDER BY a.attnum),
       bool_and(EXISTS (SELECT 1 FROM pg_constraint u WHERE u.conrelid = k.conrelid AND u.contype IN ('p','u') AND u.conkey = k.conkey))
FROM pg_constraint k JOIN pg_attribute a ON a.attrelid = k.conrelid AND a.attnum = ANY (k.conkey)
WHERE k.contype = 'f' AND k.connamespace IN (SELECT oid FROM pg_namespace WHERE nspname IN {SCHEMAS})
GROUP BY k.oid, k.conrelid, k.confrelid
ORDER BY 2, 1
"""


def query(sql):
    out = subprocess.run(
        ["docker", "exec", "-i", "ziplog-db", "psql", "-U", "ziplog", "-d", "ziplog", "-At", "-F", "\t", "-v", "ON_ERROR_STOP=1"],
        input=sql.encode("utf-8"), capture_output=True, check=True).stdout.decode("utf-8")
    return [line.split("\t") for line in out.splitlines() if line]


TYPE = {"int8": "bigint", "int4": "integer", "int2": "smallint", "bool": "boolean"}


def col_type(udt, ln):
    if udt == "varchar":
        return f"varchar({ln})" if ln else "varchar"
    return TYPE.get(udt, udt)


def short_name(comment):
    """테이블 COMMENT 첫 문장에서 괄호·출처기관을 뺀 한글 이름 (다이어그램 라벨용)"""
    first = comment.split(". ")[0]
    return re.sub(r"\s*\([^)]*\)", "", first).removeprefix("국토교통부 ").strip()


def main():
    tables, tcomment = collections.OrderedDict(), {}
    for sch, tb, col, udt, ln, nul, cmt, pk, fk, uk, tcmt in query(SQL_COLUMNS):
        key = f"{sch}.{tb}"
        tcomment[key] = tcmt
        tables.setdefault(key, []).append(dict(col=col, type=col_type(udt, ln), nullable=nul == "YES", cmt=cmt,
                                               pk=pk == "t", fk=fk == "t", uk=uk == "t"))
    order = sorted(tables, key=lambda k: (SCHEMAS.index(k.split(".")[0]), k))
    rels = [(parent, "||--o|" if one_to_one == "t" else "||--o{", child, cols)
            for child, parent, cols, one_to_one in query(SQL_FKS)]
    rels += [r for r in LOGICAL_REL if r[0] in tables and r[2] in tables]
    alias = lambda k: k.replace(".", "_")

    def diagram(full):
        lines = ["erDiagram"]
        lines += [f'    {alias(a)} {card} {alias(b)} : "{label}"' for a, card, b, label in rels]
        lines.append("")
        for k in order:
            kor = short_name(tcomment[k])
            lines.append(f'    {alias(k)}["{k}' + (f" ({kor})" if kor else "") + '"] {')
            for c in tables[k]:
                keys = ",".join(name for name, on in (("PK", c["pk"]), ("FK", c["fk"]), ("UK", c["uk"] and not c["pk"])) if on)
                if not full and not keys:
                    continue
                desc = c["cmt"].replace('"', "'")
                if full and not c["nullable"] and not c["pk"]:
                    desc = f"NOT NULL. {desc}"
                lines.append(f"        {c['type']} {c['col']}" + (f" {keys}" if keys else "") + (f' "{desc}"' if full and desc else ""))
            lines.append("    }")
        return "\n".join(lines)

    overview, full = diagram(False), diagram(True)
    OUT.mkdir(parents=True, exist_ok=True)
    rows = "\n".join(f"| {LAYER[k.split('.')[0]]} | `{k}` | {len(tables[k])} | {tcomment[k]} |" for k in order)
    (OUT / "README.md").write_text(f"""# ziplog ERD

> 이 문서와 다이어그램은 **실제 DB 메타데이터에서 자동 생성**했다 (`python scripts/gen_erd.py`). 직접 수정하지 말 것.
> 컬럼 설명은 각 마이그레이션의 `COMMENT` 와 같다. 설계 배경은 [SDD-001](../sdd/001-db-modeling.md)(raw·법정동), [SDD-002](../sdd/002-housing-type-expansion.md)(유형 통합 core) 참고.

## 범례
- **실선** (`──`): 실제 FK 제약
- **점선** (`┄┄`): 논리 참조 (FK 미설정). raw → core 는 출처 추적용 `raw_id` (원본 테이블은 수집 job 의 `api_type` 으로 결정)
- `PK` 기본키 / `FK` 외래키 / `UK` 유니크
- Spring Batch 메타 테이블(`public.batch_*`)과 `flyway_schema_history` 는 제외
- `mart` 스키마는 있지만 MVP 에서는 테이블이 없다 (SDD-002 D9)

## 테이블 목록

| 계층 | 테이블 | 컬럼 수 | 설명 |
|---|---|---|---|
{rows}

## 1. 개요 (키 컬럼만)

```mermaid
{overview}
```

## 2. 전체 (모든 컬럼 + 설명)

```mermaid
{full}
```
""", encoding="utf-8", newline="\n")
    print(f"tables={len(tables)} columns={sum(map(len, tables.values()))} relations={len(rels)} -> {OUT}")


if __name__ == "__main__":
    main()
