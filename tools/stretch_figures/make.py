"""Writes the catalog images as VectorDrawables and an HTML preview.

    python3 tools/stretch_figures/make.py --preview out.html [--res DIR] [names...]

Without --res only the preview is written.
"""
import argparse
import html
import pathlib

from figure import render
from poses import POSES


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("names", nargs="*", help="pose keys (default: all)")
    ap.add_argument("--res", help="drawable directory to write stretch_<name>.xml into")
    ap.add_argument("--preview", help="HTML preview path")
    args = ap.parse_args()

    names = args.names or list(POSES)
    cells = []
    for name in names:
        pose = POSES[name]
        cv = render(pose)
        if args.res:
            out = pathlib.Path(args.res) / f"stretch_{name}.xml"
            out.write_text(cv.vector_drawable(), encoding="utf-8")
        cells.append(
            f'<figure><div class="pair">{cv.svg()}<div class="mirror">{cv.svg()}</div></div>'
            f"<figcaption><b>{name}</b><br>{html.escape(pose.get('ref', ''))}</figcaption></figure>")

    if args.preview:
        page = ("<!DOCTYPE html><meta charset='utf-8'><title>stretch figures</title><style>"
                "body{font:13px -apple-system,sans-serif;background:#F2F2F7;margin:20px}"
                "main{display:flex;flex-wrap:wrap;gap:14px}"
                "figure{margin:0;background:#fff;border-radius:12px;padding:10px;width:510px}"
                ".pair{display:flex}.mirror svg{transform:scaleX(-1)}"
                "figcaption{color:#6C6C70;margin-top:6px}</style>"
                "<p>왼쪽: 하는 쪽 = 오른쪽(원본) · 오른쪽 칸: 왼쪽으로 할 때(좌우 반전)</p>"
                "<main>" + "".join(cells) + "</main>")
        pathlib.Path(args.preview).write_text(page, encoding="utf-8")


if __name__ == "__main__":
    main()
