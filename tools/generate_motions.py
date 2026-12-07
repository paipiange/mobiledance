#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
MobileDance 原创动作素材生成器（路线 A：独立自制，与 desktopdance 素材无关）。

生成 17 关节点、top_left_normalized 坐标系的循环动作 JSON：
  idle.json        静立呼吸摇摆（4s）
  wave.json        挥手（4s）
  squat.json       深蹲（4s）
  basketball.json  原地运球（8s，含球轨迹）

全部动作以 120 BPM 为参考节拍，15fps 关键帧，循环首尾姿态一致。
作者：paipiange，许可证：MIT（随项目仓库）。
用法：python3 tools/generate_motions.py
"""
import json
import math
import os

FPS = 15.0
JOINTS = ["nose", "neck", "root", "lsho", "rsho", "lelb", "relb", "lwri", "rwri",
          "lhip", "rhip", "lkne", "rkne", "lank", "rank", "lear", "rear"]

OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "motions")


def base_pose():
    """标准站姿（归一化坐标，左上原点，y 向下）。"""
    return {
        "nose": (0.500, 0.120), "neck": (0.500, 0.200), "root": (0.500, 0.400),
        "lsho": (0.445, 0.235), "rsho": (0.555, 0.235),
        "lelb": (0.400, 0.320), "relb": (0.600, 0.320),
        "lwri": (0.410, 0.410), "rwri": (0.590, 0.410),
        "lhip": (0.475, 0.420), "rhip": (0.525, 0.420),
        "lkne": (0.465, 0.575), "rkne": (0.535, 0.575),
        "lank": (0.455, 0.735), "rank": (0.545, 0.735),
        "lear": (0.465, 0.125), "rear": (0.535, 0.125),
    }


def clip(id_, name, duration, reference_bpm, has_ball, pose_fn, ball_fn=None):
    frames = []
    n = int(round(duration * FPS))
    for i in range(n + 1):  # 含末帧，保证循环缝合
        t = i / FPS
        p = pose_fn(t, base_pose())
        joints = {k: [round(v[0], 5), round(v[1], 5), 1.0] for k, v in p.items()}
        f = {"t": round(t, 5), "joints": joints}
        if has_ball:
            b = ball_fn(t)
            f["ball"] = [round(b[0], 5), round(b[1], 5), round(b[2], 5), round(b[3], 5)]
        frames.append(f)
    return {
        "schemaVersion": 1, "id": id_, "name": name, "durationSec": duration,
        "coordinateSystem": "top_left_normalized", "referenceBpm": reference_bpm,
        "loop": True, "hasBall": has_ball, "frames": frames,
    }


def sway(amp, t, period=2.0):
    return amp * math.sin(2 * math.pi * t / period)


def idle_pose(t, p):
    s = sway(0.012, t, 2.0)
    p = dict(p)
    p["lsho"] = (p["lsho"][0] - s, p["lsho"][1] + s * 0.4)
    p["rsho"] = (p["rsho"][0] + s, p["rsho"][1] + s * 0.4)
    p["lelb"] = (p["lelb"][0] - s * 1.6, p["lelb"][1] + s)
    p["relb"] = (p["relb"][0] + s * 1.6, p["relb"][1] + s)
    p["lwri"] = (p["lwri"][0] - s * 2.2, p["lwri"][1] + s * 1.4)
    p["rwri"] = (p["rwri"][0] + s * 2.2, p["rwri"][1] + s * 1.4)
    p["root"] = (p["root"][0] + s * 0.6, p["root"][1])
    p["neck"] = (p["neck"][0] + s * 0.3, p["neck"][1])
    p["nose"] = (p["nose"][0] + s * 0.4, p["nose"][1])
    p["lear"] = (p["lear"][0] + s * 0.4, p["lear"][1])
    p["rear"] = (p["rear"][0] + s * 0.4, p["rear"][1])
    return p


def wave_pose(t, p):
    p = dict(p)
    # 右臂 1.2s 起、2.2s 落（0.5s-3.5s 内），挥手摆动
    raise_env = max(0.0, min(1.0, (t - 0.5) / 1.2)) * max(0.0, min(1.0, (3.5 - t) / 1.0))
    wave = math.sin(2 * math.pi * t * 1.25) * 0.06 * raise_env
    p["rsho"] = (p["rsho"][0], p["rsho"][1] - 0.06 * raise_env)
    p["relb"] = (p["relb"][0] + 0.05 * raise_env, p["relb"][1] - 0.13 * raise_env)
    p["rwri"] = (p["rwri"][0] + 0.02 * raise_env + wave,
                 p["rwri"][1] - 0.20 * raise_env)
    # 髋部轻摆
    s = sway(0.015, t, 2.0)
    p["lhip"] = (p["lhip"][0] - s, p["lhip"][1])
    p["rhip"] = (p["rhip"][0] + s, p["rhip"][1])
    p["lwri"] = (p["lwri"][0] - s * 2, p["lwri"][1])
    p["nose"] = (p["nose"][0] + s, p["nose"][1])
    return p


def squat_pose(t, p):
    p = dict(p)
    # 4s 两次深蹲：0-1s 下，1-2s 上，2-3s 下，3-4s 上
    phase = (t % 2.0) / 1.0
    depth = math.sin(phase * math.pi)
    p["root"] = (p["root"][0], p["root"][1] + 0.13 * depth)
    p["lhip"] = (p["lhip"][0], p["lhip"][1] + 0.13 * depth)
    p["rhip"] = (p["rhip"][0], p["rhip"][1] + 0.13 * depth)
    p["lkne"] = (p["lkne"][0] + 0.10 * depth, p["lkne"][1] + 0.05 * depth)
    p["rkne"] = (p["rkne"][0] - 0.10 * depth, p["rkne"][1] + 0.05 * depth)
    p["neck"] = (p["neck"][0], p["neck"][1] + 0.10 * depth)
    p["nose"] = (p["nose"][0], p["nose"][1] + 0.10 * depth)
    p["lear"] = (p["lear"][0], p["lear"][1] + 0.10 * depth)
    p["rear"] = (p["rear"][0], p["rear"][1] + 0.10 * depth)
    # 手臂前伸保持平衡
    p["lwri"] = (p["lwri"][0] - 0.06 * depth, p["lwri"][1] + 0.06 * depth)
    p["rwri"] = (p["rwri"][0] + 0.06 * depth, p["rwri"][1] + 0.06 * depth)
    p["lelb"] = (p["lelb"][0] - 0.03 * depth, p["lelb"][1] + 0.02 * depth)
    p["relb"] = (p["relb"][0] + 0.03 * depth, p["relb"][1] + 0.02 * depth)
    return p


def basketball_pose(t, p):
    p = dict(p)
    bounce_period = 0.5  # 120 BPM 每拍一次
    phase = (t % bounce_period) / bounce_period  # 0:球在手中 → 0.5:球在地面 → 1:回手中
    # 球高度：抛物线（地面 0.735 到手中 0.30）
    ground_y, hand_y = 0.735, 0.300
    if phase < 0.5:
        u = phase / 0.5
        ball_y = hand_y + (ground_y - hand_y) * (u * u)
    else:
        u = (phase - 0.5) / 0.5
        ball_y = ground_y + (hand_y - ground_y) * (2 * u - u * u)
    ball_x = 0.590 + 0.02 * math.sin(2 * math.pi * t / 4.0)
    # 右臂跟随球
    hand_target_y = hand_y + (ball_y - hand_y) * 0.55
    p["rwri"] = (ball_x + 0.005, hand_target_y)
    p["relb"] = (p["relb"][0] + 0.02, p["relb"][1] + (hand_target_y - hand_y) * 0.45)
    # 身体随运球起伏
    bob = 0.018 * (1.0 - abs(math.sin(phase * math.pi)))
    p["root"] = (p["root"][0], p["root"][1] - bob)
    p["neck"] = (p["neck"][0], p["neck"][1] - bob)
    p["nose"] = (p["nose"][0], p["nose"][1] - bob)
    # 膝盖交替微弯
    alt = math.sin(2 * math.pi * t / 1.0)
    bend = 0.05 + 0.03 * alt
    p["lkne"] = (p["lkne"][0] + 0.04 + 0.02 * alt, p["lkne"][1] - 0.02 + bob * 0.5)
    p["rkne"] = (p["rkne"][0] - 0.04 + 0.02 * alt, p["rkne"][1] - 0.02 + bob * 0.5)
    p["lhip"] = (p["lhip"][0], p["lhip"][1] - bob)
    p["rhip"] = (p["rhip"][0], p["rhip"][1] - bob)
    # 左臂自然摆动
    s = sway(0.03, t, 1.0)
    p["lwri"] = (p["lwri"][0] - 0.02 + s * 0.6, p["lwri"][1])
    p["lelb"] = (p["lelb"][0] + s * 0.4, p["lelb"][1] - bob)
    p["lsho"] = (p["lsho"][0], p["lsho"][1] - bob)
    p["rsho"] = (p["rsho"][0], p["rsho"][1] - bob)
    return p


def basketball_ball(t):
    bounce_period = 0.5
    phase = (t % bounce_period) / bounce_period
    ground_y, hand_y = 0.735, 0.300
    if phase < 0.5:
        u = phase / 0.5
        y = hand_y + (ground_y - hand_y) * (u * u)
    else:
        u = (phase - 0.5) / 0.5
        y = ground_y + (hand_y - ground_y) * (2 * u - u * u)
    x = 0.590 + 0.02 * math.sin(2 * math.pi * t / 4.0)
    return x, y, 0.055, 1.0


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    motions = [
        clip("idle", "静立摇摆（原创）", 4.0, 120, False, idle_pose),
        clip("wave", "挥手（原创）", 4.0, 120, False, wave_pose),
        clip("squat", "深蹲（原创）", 4.0, 120, False, squat_pose),
        clip("basketball", "打篮球运球（原创）", 8.0, 120, True, basketball_pose, basketball_ball),
    ]
    for m in motions:
        path = os.path.join(OUT_DIR, m["id"] + ".json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(m, f, ensure_ascii=False, separators=(",", ":"))
        print("wrote %s (%d frames)" % (path, len(m["frames"])))


if __name__ == "__main__":
    main()
