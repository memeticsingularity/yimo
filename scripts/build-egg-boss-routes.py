# -*- coding: utf-8 -*-
"""为抢蛋大作战含首领的地图生成「正门 / 副门 → 首领房」最短步行路线与一句话口诀。

输入：
  backend/data/egg-maps.json
  frontend/public/egg/maps/<code>.webp
输出：
  回写 backend/data/egg-maps.json，为含首领的地图补充 bossRoutes.main / bossRoutes.sub：
    {
      "distanceM": 68,           // 沿可行走走廊中心的加权距离（米，按 0.18 m/px 估算）
      "otherDistanceM": 215,     // 另一扇门到首领的步行距离
      "closer": true,            // 本门是否比另一扇门更近
      "tip": "开局往左到第一个大房间后，一路往上到底",
      "path": [[426, 241], ...], // 1024×1024 画布坐标折线（走廊居中、已抽稀）
      "steps": [{"dir": "左", "m": 15}, ...]
    }

算法：
  1. 高置信亮地板优先：默认取 lum>105（洞穴岩脊/暗墙边缘 lum 55–80 会被重罚避开）；
     仅当某扇门因 S1 深色门框断连时，才对该门回退到 lum>70 + 15px 闭运算 + 暗区厚度惩罚；
  2. 两遍 Chamfer 距离变换估算离墙净宽，8 方向 Dijkstra（禁止斜穿墙角）走走廊/房间中线；
  3. 约束拉普拉斯平滑 + 带亮地板碰撞校验的 RDP 抽稀：全程不压暗墙，拐角圆润无锯齿；
  4. 结合路径上的开阔大房间与主位移方向，生成「上/下/左/右 + 大房间/直廊」的口语化口诀。

依赖：Python 3.10+、Pillow、numpy。
用法：python -X utf8 scripts/build-egg-boss-routes.py
（重新运行 node scripts/extract-egg-maps.mjs 后，再执行本脚本即可。）
"""
from __future__ import annotations

import heapq
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_PATH = os.path.join(ROOT, "backend", "data", "egg-maps.json")
MAP_DIR = os.path.join(ROOT, "frontend", "public", "egg", "maps")
PX_TO_M = 0.18
INF = 1e12
DIRS8 = ["东", "东南", "南", "西南", "西", "西北", "北", "东北"]
NBR8 = [
    (1, 0, 1.0), (-1, 0, 1.0), (0, 1, 1.0), (0, -1, 1.0),
    (1, 1, 1.41421356), (1, -1, 1.41421356), (-1, 1, 1.41421356), (-1, -1, 1.41421356),
]


def chamfer_distance(mask: np.ndarray) -> np.ndarray:
    """两遍 Chamfer 距离变换：计算掩码内每个像素到掩码外的近似欧氏距离。"""
    dt = np.where(mask, INF, 0.0)
    H, Wd = mask.shape
    for y in range(H):
        row = dt[y]
        for x in range(1, Wd):
            if row[x - 1] + 1.0 < row[x]:
                row[x] = row[x - 1] + 1.0
        for x in range(Wd - 2, -1, -1):
            if row[x + 1] + 1.0 < row[x]:
                row[x] = row[x + 1] + 1.0
    for y in range(1, H):
        dt[y] = np.minimum(dt[y], dt[y - 1] + 1.0)
        up = dt[y - 1]
        cur = dt[y]
        cur[1:] = np.minimum(cur[1:], up[:-1] + 1.41421356)
        cur[:-1] = np.minimum(cur[:-1], up[1:] + 1.41421356)
    for y in range(H - 2, -1, -1):
        dt[y] = np.minimum(dt[y], dt[y + 1] + 1.0)
        dn = dt[y + 1]
        cur = dt[y]
        cur[1:] = np.minimum(cur[1:], dn[:-1] + 1.41421356)
        cur[:-1] = np.minimum(cur[:-1], dn[1:] + 1.41421356)
    return dt


def build_walk_and_weight(lum: np.ndarray, strict: bool = True) -> tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """构建可行走掩码、离墙距离、亮地板掩码与 Dijkstra 权重。

    strict=True：高置信亮地板（lum>105），洞穴岩脊/暗墙边缘（lum 55–80）一律重罚避开；
    strict=False：兜底模式（lum>70 + 15px 闭运算 + 暗区厚度惩罚），仅用于深色门框导致断连的门。
    """
    bright = lum > (105 if strict else 82)
    w_img = Image.fromarray(((lum > (105 if strict else 70)) * 255).astype(np.uint8))
    if strict:
        w_img = w_img.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(5))
    else:
        w_img = w_img.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.MinFilter(7))
    W = np.array(w_img) > 0

    dt = chamfer_distance(W)
    clear = np.clip(dt, 1.0, 24.0)
    if strict:
        dark_penalty = np.where(bright, 0.0, 60.0)
    else:
        dark_radius = chamfer_distance(~bright)
        dark_penalty = np.where(bright, 0.0, np.where(dark_radius <= 3.6, 22.0, 220.0))
    weight = 1.0 + ((24.0 - clear) / 10.0) ** 2 * 0.45 + dark_penalty
    return W, dt, bright, weight


def nearest_walkable(W: np.ndarray, x: float, y: float) -> tuple[int, int]:
    H, Wd = W.shape
    cx, cy = int(round(x)), int(round(y))
    if 0 <= cx < Wd and 0 <= cy < H and W[cy, cx]:
        return cx, cy
    for r in range(1, 70):
        for dx in range(-r, r + 1):
            for dy in (-r, r):
                if 0 <= cx + dx < Wd and 0 <= cy + dy < H and W[cy + dy, cx + dx]:
                    return cx + dx, cy + dy
        for dy in range(-r, r + 1):
            for dx in (-r, r):
                if 0 <= cx + dx < Wd and 0 <= cy + dy < H and W[cy + dy, cx + dx]:
                    return cx + dx, cy + dy
    raise ValueError(f"no walkable pixel near {(x, y)}")


def dijkstra_path(
    W: np.ndarray, weight: np.ndarray, start: tuple[int, int], goal: tuple[int, int]
) -> tuple[list[tuple[int, int]], float]:
    H, Wd = W.shape
    dist = np.full((H, Wd), INF)
    prev = np.full((H, Wd, 2), -1, dtype=np.int16)
    dist[start[1], start[0]] = 0.0
    pq = [(0.0, start[0], start[1])]
    while pq:
        d, x, y = heapq.heappop(pq)
        if (x, y) == goal:
            break
        if d > dist[y, x] + 1e-6:
            continue
        for dx, dy, step in NBR8:
            nx, ny = x + dx, y + dy
            if 0 <= nx < Wd and 0 <= ny < H and W[ny, nx]:
                # 禁止斜穿两个正交墙角的夹缝
                if dx and dy and (not W[y, nx] or not W[ny, x]):
                    continue
                nd = d + step * 0.5 * (weight[y, x] + weight[ny, nx])
                if nd < dist[ny, nx]:
                    dist[ny, nx] = nd
                    prev[ny, nx] = (x, y)
                    heapq.heappush(pq, (nd, nx, ny))
    if dist[goal[1], goal[0]] >= INF:
        raise ValueError(f"boss unreachable from {start}")
    path = []
    cur = goal
    while cur != (-1, -1):
        path.append(cur)
        cur = tuple(int(v) for v in prev[cur[1], cur[0]])
    path.reverse()
    # 实际几何步行长度（用于米数估算）
    pts = np.array(path, dtype=np.float64)
    length_px = float(np.linalg.norm(np.diff(pts, axis=0), axis=1).sum()) if len(pts) > 1 else 0.0
    return path, length_px


def cardinal(dx: float, dy: float) -> str:
    """宏观方向统一用上/下/左/右（斜率接近 45° 时用斜向）。"""
    if abs(dx) < 1e-3 and abs(dy) < 1e-3:
        return "前"
    ratio = abs(dx) / max(1e-3, abs(dy))
    if 0.75 <= ratio <= 1.33:
        return ("左" if dx < 0 else "右") + ("上" if dy < 0 else "下")
    if abs(dx) > abs(dy):
        return "左" if dx < 0 else "右"
    return "上" if dy < 0 else "下"


def compress_segments(path) -> list[dict]:
    """把平滑路径按宏观方向（上下左右）压缩成路段。"""
    pts = np.array(path, dtype=np.float64)
    seg = np.linalg.norm(np.diff(pts, axis=0), axis=1)
    s = np.concatenate([[0.0], np.cumsum(seg)])
    total = s[-1]
    samples = np.arange(0.0, total + 0.1, 12.0)
    xs = np.interp(samples, s, pts[:, 0])
    ys = np.interp(samples, s, pts[:, 1])
    raw: list[list] = []
    for i in range(1, len(xs)):
        dx, dy = xs[i] - xs[i - 1], ys[i] - ys[i - 1]
        if math.hypot(dx, dy) < 0.5:
            continue
        name = cardinal(dx, dy)
        if raw and raw[-1][0] == name:
            raw[-1][1] += 12.0
        else:
            raw.append([name, 12.0])
    merged: list[list] = []
    for name, ln in raw:
        if merged and ln < 28.0:
            # 短促过渡段并入前一段，避免走廊微弯产生碎指令
            continue
        if merged and merged[-1][0] == name:
            merged[-1][1] += ln
        else:
            merged.append([name, ln])
    return [{"dir": d, "m": max(1, round(ln * PX_TO_M)), "_len": ln} for d, ln in merged if ln >= 28.0]


def resample_path(path: list[tuple[int, int]], step: float = 10.0) -> np.ndarray:
    pts = np.array(path, dtype=np.float64)
    if len(pts) < 3:
        return pts
    s = np.concatenate([[0.0], np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))])
    ts = np.arange(0.0, s[-1] + 0.1, step)
    return np.column_stack([np.interp(ts, s, pts[:, 0]), np.interp(ts, s, pts[:, 1])])


def make_floor_checker(W: np.ndarray, dt: np.ndarray, bright: np.ndarray, raw_path: list[tuple[int, int]], strict: bool):
    """生成亮地板校验器：严格模式下全程贴在亮地板上；兜底模式仅放行原路径必经的窄门框。"""
    H, Wd = W.shape
    bright_ok = np.array(Image.fromarray((bright * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(3))) > 0
    if strict:
        allowed_dim = np.zeros((H, Wd), dtype=bool)
    else:
        dim_seed = np.zeros((H, Wd), dtype=bool)
        for px, py in raw_path:
            if not bright[py, px]:
                dim_seed[py, px] = True
        allowed_dim = (
            np.array(Image.fromarray((dim_seed * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(7))) > 0
            if dim_seed.any()
            else dim_seed
        )

    def ok_point(x: float, y: float, min_clear: float = 6.0) -> bool:
        ix, iy = int(round(x)), int(round(y))
        if not (0 <= ix < Wd and 0 <= iy < H):
            return False
        return (
            (bool(bright_ok[iy, ix]) or bool(allowed_dim[iy, ix]))
            and bool(W[iy, ix])
            and float(dt[iy, ix]) >= min_clear
        )

    def ok_segment(a, b) -> bool:
        dist = float(np.linalg.norm(b - a))
        for t in np.linspace(0.0, 1.0, max(2, int(dist / 2.5) + 1)):
            p = a + (b - a) * t
            if not ok_point(p[0], p[1]):
                return False
        return True

    return ok_point, ok_segment


def smooth_path(W: np.ndarray, dt: np.ndarray, ok_point, pts: np.ndarray, iterations: int = 40, alpha: float = 0.30) -> np.ndarray:
    """约束拉普拉斯平滑：去锯齿、拐角圆弧化，且每步校验不压黑墙。"""
    Q = pts.copy()
    for _ in range(iterations):
        for i in range(1, len(Q) - 1):
            target = 0.5 * (Q[i - 1] + Q[i + 1])
            cand = (1.0 - alpha) * Q[i] + alpha * target
            if not ok_point(cand[0], cand[1]):
                continue
            if (
                np.linalg.norm(Q[i - 1] - cand) < 200
                and np.all([ok_point(*(Q[i - 1] + (cand - Q[i - 1]) * t)) for t in np.linspace(0, 1, max(2, int(np.linalg.norm(cand - Q[i - 1]) / 3) + 1))])
                and np.all([ok_point(*(cand + (Q[i + 1] - cand) * t)) for t in np.linspace(0, 1, max(2, int(np.linalg.norm(Q[i + 1] - cand) / 3) + 1))])
            ):
                Q[i] = cand
    return Q


def simplify_polyline(pts: np.ndarray, ok_segment, tolerance: float = 3.0) -> list[list[int]]:
    """带碰撞校验的 RDP 抽稀：若两顶点连线会切到暗墙/拐角，则保留中间平滑点。"""
    if len(pts) <= 2:
        return [[int(round(x)), int(round(y))] for x, y in pts]
    keep = np.zeros(len(pts), dtype=bool)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        i0, i1 = stack.pop()
        if i1 <= i0 + 1:
            continue
        a, b = pts[i0], pts[i1]
        ab = b - a
        norm = float(np.hypot(ab[0], ab[1]))
        seg_pts = pts[i0 + 1 : i1]
        if norm < 1e-6:
            dists = np.linalg.norm(seg_pts - a, axis=1)
        else:
            dists = np.abs(ab[0] * (a[1] - seg_pts[:, 1]) - (a[0] - seg_pts[:, 0]) * ab[1]) / norm
        idx = int(np.argmax(dists))
        if dists[idx] > tolerance or not ok_segment(a, b):
            mid = i0 + 1 + idx
            keep[mid] = True
            stack.append((i0, mid))
            stack.append((mid, i1))
    return [[int(round(x)), int(round(y))] for x, y in pts[keep]]


def make_tip(
    gate_xy: tuple[float, float],
    other_xy: tuple[float, float],
    boss_xy: tuple[float, float],
    path,
    steps: list[dict],
    dt: np.ndarray,
    other_name: str,
) -> str:
    gx, gy = gate_xy
    bx, by = boss_xy
    overall = cardinal(bx - gx, by - gy)
    first = steps[0]["dir"] if steps else overall
    pts = np.array(path, dtype=np.float64)
    length_px = float(np.linalg.norm(np.diff(pts, axis=0), axis=1).sum())
    net_px = math.hypot(bx - gx, by - gy)
    straight_ratio = length_px / max(1.0, net_px)
    last_dir = steps[-1]["dir"] if steps else overall

    # 另一扇门在首领的反方向附近（夹角 >= 135°）时提示背向另一门
    ang_mo = math.degrees(math.atan2(other_xy[1] - gy, other_xy[0] - gx))
    ang_mb = math.degrees(math.atan2(by - gy, bx - gx))
    away_from_other = abs((ang_mo - ang_mb + 180) % 360 - 180) >= 135
    prefix = f"背向{other_name}，" if away_from_other else ""

    # 沿路径找第一个「大房间」：离门 >70px 且净宽半径 >=34px，用连续开阔段中心估算方位
    room_pts = []
    for i, (px, py) in enumerate(path):
        if i >= 8 and dt[int(round(py)), int(round(px))] >= 34.0:
            room_pts.append((float(px), float(py)))
        elif room_pts:
            break
    if room_pts:
        rx = sum(p[0] for p in room_pts) / len(room_pts)
        ry = sum(p[1] for p in room_pts) / len(room_pts)
        if math.hypot(rx - gx, ry - gy) < 240 and math.hypot(bx - rx, by - ry) > 220:
            d1 = cardinal(rx - gx, ry - gy)
            d2 = cardinal(bx - rx, by - ry)
            if d1 != d2 and len(d1) == 1 and len(d2) == 1:
                return f"{prefix}开局往{d1}到第一个大房间后，一路往{d2}到底"

    if first == overall and last_dir == overall and straight_ratio <= 1.22:
        return f"{prefix}开局一路往{overall}，直走到底就是首领"
    if first == overall and last_dir == overall:
        return f"{prefix}开局往{overall}穿厅，一路直达首领"
    if first == last_dir and first != overall:
        return f"{prefix}开局先往{first}出门，再绕向{overall}首领房"
    if len(steps) <= 3 and first != last_dir:
        return f"{prefix}开局先往{first}，再一路往{last_dir}到底"
    return f"{prefix}开局先往{first}出门，沿主廊往{last_dir}走到首领房"


def make_short_tip(tip: str, first: str, overall: str, last_dir: str) -> str:
    """列表卡片用的超短标签：突出开局方向，必要时带上第二段转向。"""
    body = tip.split("，", 1)[1] if tip.startswith("背向") else tip
    if body.startswith("开局一路往"):
        return f"一路向{overall}"
    if "第一个大房间" in body:
        return f"先{first}后{last_dir}" if first != last_dir else f"往{first}进大厅"
    if body.startswith("开局往") and "穿厅" in body:
        return f"一路向{first}"
    if "，再一路往" in body:
        return f"先{first}后{last_dir}"
    return f"先往{first}"


def bearing8(dx: float, dy: float) -> str:
    deg = (math.degrees(math.atan2(dy, dx)) + 360) % 360
    return DIRS8[int((deg + 22.5) // 45) % 8]


def main() -> int:
    with open(DATA_PATH, encoding="utf-8") as f:
        data = json.load(f)
    updated = 0
    for m in data.get("current", []):
        boss = next((p for p in m["points"] if p["category"] == "首领"), None)
        if not boss:
            m.pop("bossRoutes", None)
            continue
        lum = np.array(Image.open(os.path.join(MAP_DIR, m["image"])).convert("L"), dtype=np.float32)
        strict_ctx = build_walk_and_weight(lum, strict=True)
        fallback_ctx = None
        main_p = next(p for p in m["points"] if p["category"] == "正门")
        side_p = next(p for p in m["points"] if p["category"] == "副门")
        routes = {}
        for key, gate_p, other_p in (("main", main_p, side_p), ("sub", side_p, main_p)):
            W, dt, bright, weight = strict_ctx
            boss_xy = nearest_walkable(W, boss["x"], boss["y"])
            start = nearest_walkable(W, gate_p["x"], gate_p["y"])
            strict = True
            try:
                raw_path, length_px = dijkstra_path(W, weight, start, boss_xy)
            except ValueError:
                # 深色门框导致严格亮地板断连时，仅对该门启用兜底掩码
                strict = False
                if fallback_ctx is None:
                    fallback_ctx = build_walk_and_weight(lum, strict=False)
                W, dt, bright, weight = fallback_ctx
                boss_xy = nearest_walkable(W, boss["x"], boss["y"])
                start = nearest_walkable(W, gate_p["x"], gate_p["y"])
                raw_path, length_px = dijkstra_path(W, weight, start, boss_xy)
            ok_point, ok_segment = make_floor_checker(W, dt, bright, raw_path, strict)
            smooth_pts = smooth_path(W, dt, ok_point, resample_path(raw_path, 10.0))
            steps = compress_segments(smooth_pts)
            dist_m = round(length_px * PX_TO_M)
            tip = make_tip(
                (gate_p["x"], gate_p["y"]),
                (other_p["x"], other_p["y"]),
                (boss["x"], boss["y"]),
                smooth_pts,
                steps,
                dt,
                "正门" if key == "sub" else "副门",
            )
            first_dir = steps[0]["dir"] if steps else "前"
            last_dir = steps[-1]["dir"] if steps else first_dir
            overall_dir = cardinal(boss["x"] - gate_p["x"], boss["y"] - gate_p["y"])
            routes[key] = {
                "gate": key,
                "distanceM": dist_m,
                "tip": tip,
                "entryDir": first_dir,
                "shortTip": make_short_tip(tip, first_dir, overall_dir, last_dir),
                "path": simplify_polyline(smooth_pts, ok_segment, 3.0),
                "steps": [{"dir": s["dir"], "m": s["m"]} for s in steps],
            }
        routes["main"]["otherDistanceM"] = routes["sub"]["distanceM"]
        routes["sub"]["otherDistanceM"] = routes["main"]["distanceM"]
        routes["main"]["closer"] = routes["main"]["distanceM"] <= routes["sub"]["distanceM"]
        routes["sub"]["closer"] = not routes["main"]["closer"]
        m["bossRoutes"] = routes
        updated += 1
        print(f"{m['code']}: 正门 {routes['main']['distanceM']}m「{routes['main']['tip']}」 | 副门 {routes['sub']['distanceM']}m「{routes['sub']['tip']}」")

    with open(DATA_PATH, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(f"已更新 {updated} 张含首领地图 -> {os.path.relpath(DATA_PATH, ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
