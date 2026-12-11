"""Writes the catalog images as VectorDrawables and an HTML preview.

    python3 tools/stretch_figures/make.py --preview out.html [--res DIR] [--excluded] [prefixes...]

Without --res only the preview is written. Prefixes (e.g. c02) limit the output.
--excluded draws only the exercises taken out of the catalog (excluded/poses_excluded.py),
for --res tools/stretch_figures/excluded/drawable.
"""
import argparse
import html
import pathlib
import sys
from collections import defaultdict

from figure import render
from poses import POSES


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("prefixes", nargs="*", help="only poses whose key starts with one of these")
    ap.add_argument("--res", help="drawable directory to write stretch_<name>.xml into")
    ap.add_argument("--preview", help="HTML preview path")
    ap.add_argument("--excluded", action="store_true", help="draw the excluded exercises instead")
    args = ap.parse_args()

    kept = set(POSES)
    if args.excluded:
        sys.path.insert(0, str(pathlib.Path(__file__).parent / "excluded"))
        import poses_excluded  # noqa: F401  (adds the excluded poses to POSES)
    names = [n for n in POSES if (n not in kept) == args.excluded
             and (not args.prefixes or n.startswith(tuple(args.prefixes)))]
    rows = defaultdict(lambda: defaultdict(list))
    for name in names:
        pose = POSES[name]
        cv = render(pose)
        if args.res:
            out = pathlib.Path(args.res) / f"stretch_{name}.xml"
            out.write_text(cv.vector_drawable(), encoding="utf-8")
        ex, level, _ = name.split("_")
        rows[ex][level].append((cv.svg(150), pose.get("ref", "")))

    if args.preview:
        body = []
        for ex, levels in rows.items():
            cells = []
            for level in ("low", "medium", "high"):
                frames = levels.get(level, [])
                imgs = "".join(svg for svg, _ in frames)
                ref = html.escape(frames[0][1]) if frames else ""
                cells.append(f"<td><div class='lv'>{level}</div><div class='imgs'>{imgs}</div>"
                             f"<div class='ref'>{ref}</div></td>")
            body.append(f"<tr><th>{ex.upper()}</th>{''.join(cells)}</tr>")
        page = ("<!DOCTYPE html><meta charset='utf-8'><title>stretch figures</title><style>"
                "body{font:12px -apple-system,sans-serif;background:#F2F2F7;margin:16px}"
                "table{border-collapse:separate;border-spacing:6px}"
                "td{background:#fff;border-radius:10px;padding:6px;vertical-align:top;width:310px}"
                "th{vertical-align:top;padding-top:10px}.imgs{display:flex}"
                ".lv{color:#8E8E93}.ref{color:#6C6C70}</style>"
                "<p>하는 쪽 = 오른쪽. 왼쪽은 앱에서 좌우 반전. 동적 동작은 시작·끝 두 장.</p>"
                "<table>" + "".join(body) + "</table>")
        pathlib.Path(args.preview).write_text(page, encoding="utf-8")
    print(f"{len(names)} images")


if __name__ == "__main__":
    main()
