# -*- coding: utf-8 -*-
"""为每张抢蛋地图计算正/副门入口的「出门可通行方向」（出口方向筛选数据源）。

判定来源（按优先级）：
  1. scripts/gate-exits-override.json 的人工标注（verified=true，权威）；
  2. 自动识别（verified=false，仅作占位参考，需人工复核）。

自动识别（回退方案）：宽松亮地板上限步 BFS，按 8 扇区可达半径是否超过 105px
判定四方向连通——大门厅会高估，因此所有重要入口都应以人工标注为准。

数据写入 egg-maps.json 的 gateExits.main / sub：
  { cat: single|singleBlocked|double|quad, form: 英文方向码, openDirs: 中文方向[], verified: bool }

用法：python -X utf8 scripts/build-egg-gate-exits.py
"""
from __future__ import annotations

import importlib.util
import json
import os
import sys
from collections import deque

import numpy as np
from PIL import Image, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_PATH = os.path.join(ROOT, "backend", "data", "egg-maps.json")
MAP_DIR = os.path.join(ROOT, "frontend", "public", "egg", "maps")
OVERRIDE_PATH = os.path.join(ROOT, "scripts", "gate-exits-override.json")

_spec = importlib.util.spec_from_file_location("egg_routes", os.path.join(ROOT, "scripts", "build-egg-boss-routes.py"))
_routes = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_routes)

CN = {"east": "右", "south": "下", "west": "左", "north": "上"}
DIRS4 = ["east", "south", "west", "north"]
OPEN_R = 105.0
BUDGET = 280
SECTORS = [("east", 0), ("south", 90), ("west", 180), ("north", 270)]


def lenient_mask(lum: np.ndarray) -> np.ndarray:
    w_img = Image.fromarray(((lum > 70) * 255).astype(np.uint8))
    w_img = w_img.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.MinFilter(7))
    return np.array(w_img) > 0


def sector_reach(W: np.ndarray, gx: int, gy: int) -> dict[str, float]:
    H, Wd = W.shape
    dist = np.full((H, Wd), -1, dtype=np.int32)
    dist[gy, gx] = 0
    q = deque([(gx, gy)])
    while q:
        x, y = q.popleft()
        d = dist[y, x]
        if d >= BUDGET:
            continue
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < Wd and 0 <= ny < H and W[ny, nx] and dist[ny, nx] < 0:
                dist[ny, nx] = d + 1
                q.append((nx, ny))
    ys, xs = np.where((dist >= 0) & (dist <= BUDGET))
    ang = (np.degrees(np.arctan2(ys - gy, xs - gx)) + 360) % 360
    rad = np.hypot(xs - gx, ys - gy)
    reach = {}
    for name, center in SECTORS:
        sel = np.abs((ang - center + 180) % 360 - 180) <= 22.5
        reach[name] = float(rad[sel].max()) if sel.any() else 0.0
    return reach


def auto_classify(W: np.ndarray, gx: float, gy: float) -> dict:
    x0, y0 = _routes.nearest_walkable(W, gx, gy)
    reach = sector_reach(W, x0, y0)
    opens = [d for d in DIRS4 if reach[d] >= OPEN_R]
    return build_result(opens), reach


FORM_PAIRS = {
    frozenset(("north", "south")): "up_down",
    frozenset(("west", "east")): "left_right",
    frozenset(("north", "west")): "up_left",
    frozenset(("north", "east")): "up_right",
    frozenset(("south", "west")): "down_left",
    frozenset(("south", "east")): "down_right",
}


DIR_CODE = {"north": "up", "south": "down", "west": "left", "east": "right"}


def build_result(opens: list[str]) -> dict:
    n = len(opens)
    if n == 1:
        cat, form = "single", DIR_CODE[opens[0]]
    elif n == 2:
        cat = "double"
        form = FORM_PAIRS.get(frozenset(opens), "")
    elif n == 3:
        cat = "singleBlocked"
        form = DIR_CODE[next(d for d in DIRS4 if d not in opens)]
    elif n == 4:
        cat, form = "quad", ""
    else:
        cat, form = "single", ""
        opens = []
    return {"cat": cat, "form": form, "openDirs": [CN[d] for d in opens]}


def main() -> int:
    with open(DATA_PATH, encoding="utf-8") as f:
        data = json.load(f)
    overrides = {}
    if os.path.exists(OVERRIDE_PATH):
        with open(OVERRIDE_PATH, encoding="utf-8") as f:
            overrides = {k: v for k, v in json.load(f).items() if not k.startswith("_")}

    counts: dict[str, int] = {}
    verified = 0
    for m in list(data.get("current", [])) + list(data.get("historical", [])):
        lum = np.array(Image.open(os.path.join(MAP_DIR, m["image"])).convert("L"), dtype=np.float32)
        W = lenient_mask(lum)
        exits = {}
        for cat_name, key in (("正门", "main"), ("副门", "sub")):
            g = next((p for p in m["points"] if p["category"] == cat_name), None)
            if not g:
                continue
            ov = overrides.get(m["code"], {}).get(key)
            if ov:
                form_dir = {"up": "north", "down": "south", "left": "west", "right": "east"}
                opens = []
                if ov["cat"] == "single":
                    opens = [form_dir[ov["form"]]]
                elif ov["cat"] == "singleBlocked":
                    opens = [d for d in DIRS4 if d != form_dir[ov["form"]]]
                elif ov["cat"] == "double":
                    pair = set(ov["form"].split("_"))
                    opens = [d for d in DIRS4 if d in pair]
                elif ov["cat"] == "quad":
                    opens = list(DIRS4)
                info = build_result(opens)
                info["verified"] = True
                verified += 1
            else:
                info, _ = auto_classify(W, g["x"], g["y"])
                info["verified"] = False
            exits[key] = info
            counts[info["cat"]] = counts.get(info["cat"], 0) + 1
        m["gateExits"] = exits

    with open(DATA_PATH, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    total = sum(counts.values())
    print(f"已更新 {total} 个入口（人工标注 {verified}，自动识别 {total - verified}）-> {os.path.relpath(DATA_PATH, ROOT)}")
    for cat, c in sorted(counts.items()):
        print(f"  {cat:14s} {c}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
