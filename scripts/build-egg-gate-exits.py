# -*- coding: utf-8 -*-
"""为每张抢蛋地图计算正/副门入口的「出门可通行方向」（出口方向筛选数据源）。

对每个入口在高置信亮地板（lum>105，见 build-egg-boss-routes）上做限步 BFS（半径 280px），
按 8 扇区最大可达距离判定上下左右哪些方向真正连通走廊，归并成两级筛选维度：
  类别 cat：single(单通) / singleBlocked(单禁) / double(双通) / quad(四方厅)
  形态 form：单通=唯一通路方向；单禁=被挡方向；双通=方向组合编码（ud/lr/ul/ur/dl/dr）

输出：回写 backend/data/egg-maps.json 的 gateExits.main / gateExits.sub。
用法：python -X utf8 scripts/build-egg-gate-exits.py（extract-egg-maps.mjs 之后运行即可）
"""
from __future__ import annotations

import importlib.util
import json
import os
import sys
from collections import deque

import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_PATH = os.path.join(ROOT, "backend", "data", "egg-maps.json")
MAP_DIR = os.path.join(ROOT, "frontend", "public", "egg", "maps")

_spec = importlib.util.spec_from_file_location("egg_routes", os.path.join(ROOT, "scripts", "build-egg-boss-routes.py"))
_routes = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_routes)

DIRS8 = [("东", 0), ("东南", 45), ("南", 90), ("西南", 135), ("西", 180), ("西北", 225), ("北", 270), ("东北", 315)]
CN = {"东": "右", "南": "下", "西": "左", "北": "上"}
BUDGET = 280
OPEN_R = 105.0  # 扇区可达半径超过该值才算真正连通走廊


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
    for name, center in DIRS8:
        sel = np.abs((ang - center + 180) % 360 - 180) <= 22.5
        reach[name] = float(rad[sel].max()) if sel.any() else 0.0
    return reach


DOUBLE_FORM = {
    frozenset(("上", "下")): "ud",
    frozenset(("左", "右")): "lr",
    frozenset(("上", "左")): "ul",
    frozenset(("上", "右")): "ur",
    frozenset(("下", "左")): "dl",
    frozenset(("下", "右")): "dr",
}


def classify(reach: dict[str, float]) -> dict:
    open_cn = sorted((CN[d] for d in ("东", "南", "西", "北") if reach[d] >= OPEN_R), key="上下左右".index)
    n = len(open_cn)
    if n == 1:
        cat, form = "single", open_cn[0]
    elif n == 2:
        cat = "double"
        form = DOUBLE_FORM.get(frozenset(open_cn), "")
    elif n == 3:
        cat = "singleBlocked"
        form = next(d for d in "上下左右" if d not in open_cn)
    elif n == 4:
        cat, form = "quad", ""
    else:
        # 理论上不出现：单房间无连通（如严格掩码被门框截断）时按单向兜底并标记
        cat, form = "single", ""
        open_cn = []
    return {"cat": cat, "form": form, "openDirs": open_cn}


def main() -> int:
    with open(DATA_PATH, encoding="utf-8") as f:
        data = json.load(f)
    counts: dict[str, int] = {}
    for m in list(data.get("current", [])) + list(data.get("historical", [])):
        lum = np.array(Image.open(os.path.join(MAP_DIR, m["image"])).convert("L"), dtype=np.float32)
        W, _, _, _ = _routes.build_walk_and_weight(lum, strict=True)
        exits = {}
        for cat_name, key in (("正门", "main"), ("副门", "sub")):
            g = next((p for p in m["points"] if p["category"] == cat_name), None)
            if not g:
                continue
            gx, gy = _routes.nearest_walkable(W, g["x"], g["y"])
            info = classify(sector_reach(W, gx, gy))
            exits[key] = info
            counts[info["cat"]] = counts.get(info["cat"], 0) + 1
        m["gateExits"] = exits
    with open(DATA_PATH, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    total = sum(counts.values())
    print(f"已更新 {total} 个入口的 gateExits -> {os.path.relpath(DATA_PATH, ROOT)}")
    for cat, c in sorted(counts.items()):
        print(f"  {cat:14s} {c}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
