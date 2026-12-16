"""docs/diagrams/*.html 안의 <svg> 를 docs/diagrams/svg/{id}.svg 로 뽑는다.

HTML 은 브라우저로 여는 원본, SVG 는 마크다운(GitHub)에 이미지로 넣기 위한 사본이다.
HTML 을 고친 뒤 다시 실행한다: python scripts/export_diagrams.py
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "docs" / "diagrams"
OUT = SRC / "svg"

SVG_RE = re.compile(r"<svg\b.*?</svg>", re.S)
ID_RE = re.compile(r'aria-labelledby="([\w-]+)-title')
VIEWBOX_RE = re.compile(r'viewBox="0 0 (\d+) (\d+)"')


def main() -> None:
    OUT.mkdir(exist_ok=True)
    for html in sorted(SRC.glob("*.html")):
        for svg in SVG_RE.findall(html.read_text(encoding="utf-8")):
            slug = ID_RE.search(svg).group(1)
            width, height = VIEWBOX_RE.search(svg).groups()
            # 단독 파일은 페이지 CSS 가 없으므로 크기를 속성으로 준다
            svg = re.sub(r'\sstyle="min-width:\d+px"', f' width="{width}" height="{height}"', svg, count=1)
            (OUT / f"{slug}.svg").write_text(svg + "\n", encoding="utf-8")
            print(f"{html.name} -> svg/{slug}.svg")


if __name__ == "__main__":
    main()
