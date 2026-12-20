#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把「伊莫图鉴」小程序的 2048px 雪碧图按 S0.frames 切成单个 webp 图标，
并把下载好的伊莫立绘 PNG 自动裁掉透明边距、缩放后导出为 WebP。

由 scripts/extract-aniimo.mjs 生成 manifest 后自动调用，也可单独执行：
    python -X utf8 scripts/slice-aniimo-assets.py work/aniimo_extract/manifest.json
"""
import json
import sys
from pathlib import Path
from PIL import Image


def save_webp_atomic(image: Image.Image, out: Path, quality: int) -> None:
    """先写同目录临时文件再原子替换，避免进程中断留下 0 字节损坏的 webp。"""
    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".tmp.webp")
    image.save(tmp, "WEBP", quality=quality, method=4)
    tmp.replace(out)


def slice_icons(manifest: dict) -> tuple[int, int]:
    atlas_paths = [Path(p) for p in manifest["atlases"]]
    pages = [Image.open(p).convert("RGBA") for p in atlas_paths]
    edge = manifest["edge"]
    sliced = 0
    for item in manifest["icons"]:
        out = Path(item["out"])
        out.parent.mkdir(parents=True, exist_ok=True)
        if out.exists() and out.stat().st_size > 100:
            continue
        frame = manifest["frames"][item["frame"]]
        crop = pages[frame["page"]].crop(
            (frame["x"], frame["y"], frame["x"] + frame["width"], frame["y"] + frame["height"])
        )
        canvas = Image.new("RGBA", (frame["side"], frame["side"]), (0, 0, 0, 0))
        canvas.paste(crop, (frame.get("dx", 0), frame.get("dy", 0)))
        # 等比缩放到目标边长（通常是 96），避免 200px 大图占体积
        target = item.get("size", 96)
        if canvas.width > target or canvas.height > target:
            canvas.thumbnail((target, target), Image.Resampling.LANCZOS)
        save_webp_atomic(canvas, out, 90)
        sliced += 1

    converted = 0
    for item in manifest["images"]:
        out = Path(item["out"])
        out.parent.mkdir(parents=True, exist_ok=True)
        if out.exists() and out.stat().st_size > 100:
            continue
        with Image.open(item["src"]) as im:
            rgba = im.convert("RGBA")
            bbox = rgba.getbbox()
            if bbox:
                pad = max(6, int(max(bbox[2] - bbox[0], bbox[3] - bbox[1]) * 0.04))
                box = (
                    max(0, bbox[0] - pad),
                    max(0, bbox[1] - pad),
                    min(rgba.width, bbox[2] + pad),
                    min(rgba.height, bbox[3] + pad),
                )
                rgba = rgba.crop(box)
            rgba.thumbnail((item.get("maxSide", 640), item.get("maxSide", 640)), Image.Resampling.LANCZOS)
            save_webp_atomic(rgba, out, 86)
        converted += 1
    return sliced, converted


def main() -> None:
    manifest_path = Path(sys.argv[1] if len(sys.argv) > 1 else "work/aniimo_extract/manifest.json")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    sliced, converted = slice_icons(manifest)
    public_dir = Path(manifest["publicDir"])
    total_icons = len(list((public_dir / "icons").rglob("*.webp")))
    total_heads = len(list((public_dir / "heads").glob("*.webp")))
    total_pets = len(list((public_dir / "creatures").glob("*.webp")))
    print(
        f"雪碧图切片新增 {sliced} 个（icons 共 {total_icons}，heads 共 {total_heads}）；"
        f"立绘 WebP 新增 {converted} 张（creatures 共 {total_pets}）"
    )


if __name__ == "__main__":
    main()
