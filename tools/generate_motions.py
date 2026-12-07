#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
MobileDance 原创动作素材生成器（路线 A：独立自制，与 desktopdance 素材无关）。

生成 17 关节点、top_left_normalized 坐标系的循环动作 JSON：
  4 个基础动作（basketball/idle/wave/squat，篮球为首个动作）
  120 个新增姿势（pose_001..pose_120，16 个舞步家族 × 7 变体 + 8 个球类动作）
  以及 motions/index.json 目录（供设置页选择与自动连播）。
每个动作含中英双语名（name / name_en）。

全部动作以 120 BPM 为参考节拍，15fps 关键帧；所有驱动波形均为整周期正弦，
保证循环首尾姿态一致（无缝缝合）。生成后内置校验，规则与 Kotlin 侧
MotionParser 对齐（17 关节齐全、坐标范围、时间递增、球字段合法）。
作者：paipiange，许可证：MIT（随项目仓库）。
用法：python3 tools/generate_motions.py
"""
import json
import math
import os
import random
from functools import partial

FPS = 15.0
JOINTS = ["nose", "neck", "root", "lsho", "rsho", "lelb", "relb", "lwri", "rwri",
          "lhip", "rhip", "lkne", "rkne", "lank", "rank", "lear", "rear"]

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                       "app", "src", "main", "assets", "motions")

# ---------------- 每个家族 7 个动作名（与变体一一对应） ----------------
SWAY_NAMES = ["海草摇摆", "钟摆左右", "柳枝轻拂", "风摆芦苇", "慢摇迪斯科", "太空摇摆", "波浪身躯"]
WAVE_NAMES = ["挥手致意", "双波浪手", "交替招手", "热情挥手", "波浪手臂", "告别挥手", "欢呼挥臂"]
BOUNCE_NAMES = ["原地弹跳", "律动节拍", "蹦蹦跳跳", "弹簧舞步", "轻快弹动", "节拍小跳", "欢快蹦跶"]
SQUAT_NAMES = ["深蹲起落", "蹲跳律动", "深蹲泵感", "马步摇摆", "下蹲舞步", "蹲起节拍", "半蹲弹动"]
PUNCH_NAMES = ["左右开拳", "直拳出击", "组合拳法", "拳击手", "快拳连打", "勾拳摆拳", "街拳舞步"]
ARMSUP_NAMES = ["双手举高", "举手欢呼", "胜利挥手", "高举手舞", "双臂上举", "振臂高呼", "舞动双臂"]
TWIST_NAMES = ["扭腰摆胯", "转体律动", "腰部旋转", "扭扭舞", "摇摆转体", "胯部扭动", "旋转舞步"]
HIPCIRCLE_NAMES = ["画圈扭胯", "呼啦圈舞", "胯部绕圈", "圆润扭动", "旋转胯部", "风车胯", "绕圈摇摆"]
STEP_NAMES = ["点步侧移", "左右点步", "踏步舞", "侧点舞步", "轻点舞步", "并步摇摆", "交叉点步"]
HEADBOB_NAMES = ["点头律动", "摇头晃脑", "头部节拍", "点头哈腰", "脑袋摇摆", "摇头舞", "脖子放松"]
FLAP_NAMES = ["振翅飞翔", "小鸟展翅", "扑腾翅膀", "飞翔舞步", "展翅高飞", "翅膀扇动", "雏鸟学飞"]
ROW_NAMES = ["划船舞", "双桨划动", "龙舟节拍", "划桨律动", "舟行水面", "摇橹舞步", "泛舟湖上"]
JUMPJACK_NAMES = ["开合跳", "大字跳", "星形跳", "欢跳开合", "开合节拍", "起跳开合", "展体跳跃"]
WIPER_NAMES = ["擦玻璃舞", "画圈擦窗", "左右擦窗", "上下擦窗", "双圈擦窗", "侧身擦窗", "八字擦窗"]
HORSE_NAMES = ["骑马舞", "策马奔腾", "扬鞭骑马", "勒马回头", "马步弹动", "骑马侧步", "骏马踏步"]
GESTURE_NAMES = ["手势比心", "双手爱心", "点赞手势", "挥手问好", "鼓掌拍手", "剪刀手势", "兰花手势"]
BALL_NAMES = ["低空运球", "高运球", "左右运球", "变速运球", "抛球接球", "高抛接球", "绕腰转球", "反绕腰球"]

# ---------------- 英文名（app 语言为非中文时显示） ----------------
SWAY_EN = ["Seaweed Sway", "Pendulum Swing", "Willow Breeze", "Reed in the Wind",
           "Slow Disco", "Space Sway", "Body Wave"]
WAVE_EN = ["Waving Hello", "Double Wave", "Alternating Waves", "Energetic Wave",
           "Wave Arms", "Farewell Wave", "Cheer Arms"]
BOUNCE_EN = ["Bounce in Place", "Groove Beat", "Hop and Skip", "Spring Step",
             "Light Bounce", "Beat Hop", "Happy Bounce"]
SQUAT_EN = ["Squat Rise & Fall", "Squat Jump Groove", "Squat Pump", "Horse Stance Sway",
            "Squat Step", "Squat Beat", "Half-Squat Bounce"]
PUNCH_EN = ["Left-Right Punch", "Straight Punch", "Combo Punches", "Boxer",
            "Rapid Punches", "Hook & Swing", "Street Punch"]
ARMSUP_EN = ["Hands Up High", "Hands-Up Cheer", "Victory Wave", "Arms-Up Dance",
             "Both Arms Up", "Raise the Roof", "Dancing Arms"]
TWIST_EN = ["Waist & Hip Twist", "Body Twist Groove", "Waist Rotation", "Twist Dance",
            "Sway & Twist", "Hip Twist", "Spin Step"]
HIPCIRCLE_EN = ["Hip Circles", "Hula Hoop", "Hip Hula", "Smooth Hips",
                "Rotating Hips", "Pinwheel Hips", "Circle Sway"]
STEP_EN = ["Side Tap Step", "Left-Right Tap", "March Dance", "Side Tap Dance",
           "Light Tap", "Step-Together Sway", "Cross Tap"]
HEADBOB_EN = ["Nodding Groove", "Head Shake", "Head Beat", "Nod & Bow",
              "Head Sway", "Shake Dance", "Neck Relax"]
FLAP_EN = ["Flying Wings", "Little Bird Wings", "Flapping Wings", "Flight Step",
           "Soaring High", "Wing Flap", "Fledgling"]
ROW_EN = ["Rowing Dance", "Twin Oars", "Dragon Boat Beat", "Paddle Groove",
          "Boat on Water", "Sculling Step", "Lake Rowing"]
JUMPJACK_EN = ["Jumping Jack", "Star Jump", "Star Shape Jump", "Happy Jacks",
               "Jack Beat", "Takeoff Jacks", "Full Stretch Jump"]
WIPER_EN = ["Window Wipe", "Circle Wipe", "Side Wipe", "Up-Down Wipe",
            "Double Circle Wipe", "Side Lean Wipe", "Figure-Eight Wipe"]
HORSE_EN = ["Horse Ride", "Gallop", "Whip the Horse", "Rein Pull",
            "Riding Bounce", "Side Ride", "Horse Trot"]
GESTURE_EN = ["Heart Sign", "Hand Heart", "Thumbs Up", "Hello Wave",
              "Clap Hands", "V Sign", "Orchid Sign"]
BALL_EN = ["Low Dribble", "High Dribble", "Side Dribble", "Variable Dribble",
           "Toss & Catch", "High Toss & Catch", "Waist Spin", "Reverse Waist Spin"]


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


def P(x, y):
    return (round(x, 5), round(y, 5))


def clamp_pose(p):
    for k in p:
        x, y = p[k]
        p[k] = P(min(0.98, max(0.02, x)), min(0.98, max(0.02, y)))
    return p


def osc(t, dur, cycles, phase=0.0):
    """整周期正弦（cycles 为整数 → t=0 与 t=dur 恒相等，循环无缝）。"""
    return math.sin(2.0 * math.pi * cycles * t / dur + phase)


def clip(id_, name, duration, reference_bpm, has_ball, pose_fn, ball_fn=None, name_en=None):
    frames = []
    n = int(round(duration * FPS))
    for i in range(n + 1):  # 含末帧，保证循环缝合
        t = i / FPS
        p = pose_fn(t, base_pose())
        joints = {k: [v[0], v[1], 1.0] for k, v in p.items()}
        f = {"t": round(t, 5), "joints": joints}
        if has_ball:
            b = ball_fn(t)
            f["ball"] = [round(b[0], 5), round(b[1], 5), round(b[2], 5), round(b[3], 5)]
        frames.append(f)
    return {
        "schemaVersion": 1, "id": id_, "name": name,
        "name_en": name_en or "", "durationSec": duration,
        "coordinateSystem": "top_left_normalized", "referenceBpm": reference_bpm,
        "loop": True, "hasBall": has_ball, "frames": frames,
    }


def sway(amp, t, period=2.0):
    return amp * math.sin(2 * math.pi * t / period)


# ================= 原有 4 个基础动作（保持不变） =================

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
    raise_env = max(0.0, min(1.0, (t - 0.5) / 1.2)) * max(0.0, min(1.0, (3.5 - t) / 1.0))
    wave = math.sin(2 * math.pi * t * 1.25) * 0.06 * raise_env
    p["rsho"] = (p["rsho"][0], p["rsho"][1] - 0.06 * raise_env)
    p["relb"] = (p["relb"][0] + 0.05 * raise_env, p["relb"][1] - 0.13 * raise_env)
    p["rwri"] = (p["rwri"][0] + 0.02 * raise_env + wave,
                 p["rwri"][1] - 0.20 * raise_env)
    s = sway(0.015, t, 2.0)
    p["lhip"] = (p["lhip"][0] - s, p["lhip"][1])
    p["rhip"] = (p["rhip"][0] + s, p["rhip"][1])
    p["lwri"] = (p["lwri"][0] - s * 2, p["lwri"][1])
    p["nose"] = (p["nose"][0] + s, p["nose"][1])
    return p


def squat_pose(t, p):
    p = dict(p)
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
    p["lwri"] = (p["lwri"][0] - 0.06 * depth, p["lwri"][1] + 0.06 * depth)
    p["rwri"] = (p["rwri"][0] + 0.06 * depth, p["rwri"][1] + 0.06 * depth)
    p["lelb"] = (p["lelb"][0] - 0.03 * depth, p["lelb"][1] + 0.02 * depth)
    p["relb"] = (p["relb"][0] + 0.03 * depth, p["relb"][1] + 0.02 * depth)
    return p


def basketball_pose(t, p):
    p = dict(p)
    bounce_period = 0.5
    phase = (t % bounce_period) / bounce_period
    ground_y, hand_y = 0.735, 0.300
    if phase < 0.5:
        u = phase / 0.5
        ball_y = hand_y + (ground_y - hand_y) * (u * u)
    else:
        u = (phase - 0.5) / 0.5
        ball_y = ground_y + (hand_y - ground_y) * (2 * u - u * u)
    ball_x = 0.590 + 0.02 * math.sin(2 * math.pi * t / 4.0)
    hand_target_y = hand_y + (ball_y - hand_y) * 0.55
    p["rwri"] = (ball_x + 0.005, hand_target_y)
    p["relb"] = (p["relb"][0] + 0.02, p["relb"][1] + (hand_target_y - hand_y) * 0.45)
    bob = 0.018 * (1.0 - abs(math.sin(phase * math.pi)))
    p["root"] = (p["root"][0], p["root"][1] - bob)
    p["neck"] = (p["neck"][0], p["neck"][1] - bob)
    p["nose"] = (p["nose"][0], p["nose"][1] - bob)
    alt = math.sin(2 * math.pi * t / 1.0)
    p["lkne"] = (p["lkne"][0] + 0.04 + 0.02 * alt, p["lkne"][1] - 0.02 + bob * 0.5)
    p["rkne"] = (p["rkne"][0] - 0.04 + 0.02 * alt, p["rkne"][1] - 0.02 + bob * 0.5)
    p["lhip"] = (p["lhip"][0], p["lhip"][1] - bob)
    p["rhip"] = (p["rhip"][0], p["rhip"][1] - bob)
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


# ================= 16 个无球舞步家族（每个由 seed 派生变体） =================

def fam_sway(seed):
    rng = random.Random(seed)
    amp = 0.028 + rng.random() * 0.042
    cyc = rng.choice([1, 1, 2, 2, 3])
    mirror = rng.random() < 0.5
    arm = amp * (2.0 + rng.random() * 0.9)
    bob = 0.006 + rng.random() * 0.012
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        s2 = osc(t, dur, cyc, math.pi / 2)
        sh = amp * (0.6 if mirror else -0.6)
        p["lhip"] = P(p["lhip"][0] - amp * s, p["lhip"][1] + bob * s2)
        p["rhip"] = P(p["rhip"][0] + amp * s, p["rhip"][1] + bob * s2)
        p["lsho"] = P(p["lsho"][0] - sh * s, p["lsho"][1] + bob * s2 * 0.5)
        p["rsho"] = P(p["rsho"][0] + sh * s, p["rsho"][1] + bob * s2 * 0.5)
        p["lelb"] = P(p["lelb"][0] - arm * 0.9 * s, p["lelb"][1] + arm * 0.25 * abs(s2))
        p["relb"] = P(p["relb"][0] + arm * 0.9 * s, p["relb"][1] + arm * 0.25 * abs(s2))
        p["lwri"] = P(p["lwri"][0] - arm * 1.5 * s, p["lwri"][1] + arm * 0.45 * abs(s2))
        p["rwri"] = P(p["rwri"][0] + arm * 1.5 * s, p["rwri"][1] + arm * 0.45 * abs(s2))
        p["root"] = P(p["root"][0] + amp * 0.4 * s, p["root"][1] + bob * s2)
        p["neck"] = P(p["neck"][0] + sh * 1.1 * s, p["neck"][1] + bob * s2 * 0.5)
        p["nose"] = P(p["nose"][0] + sh * 1.0 * s, p["nose"][1] + bob * s2 * 0.5)
        p["lear"] = P(p["lear"][0] + sh * 1.0 * s, p["lear"][1] + bob * s2 * 0.5)
        p["rear"] = P(p["rear"][0] + sh * 1.0 * s, p["rear"][1] + bob * s2 * 0.5)
        p["lkne"] = P(p["lkne"][0] - amp * 0.6 * s, p["lkne"][1])
        p["rkne"] = P(p["rkne"][0] + amp * 0.6 * s, p["rkne"][1])
        p["lank"] = P(p["lank"][0] - amp * 0.3 * s, p["lank"][1])
        p["rank"] = P(p["rank"][0] + amp * 0.3 * s, p["rank"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_wave(seed):
    rng = random.Random(seed)
    cyc = rng.choice([1, 1, 2])
    lift = 0.10 + rng.random() * 0.10
    out = 0.04 + rng.random() * 0.05
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        up_l = max(0.0, osc(t, dur, cyc))
        up_r = max(0.0, osc(t, dur, cyc, math.pi))
        s = osc(t, dur, 2)
        p["lsho"] = P(p["lsho"][0], p["lsho"][1] - lift * 0.35 * up_l)
        p["lelb"] = P(p["lelb"][0] - out * up_l, p["lelb"][1] - lift * 0.9 * up_l)
        p["lwri"] = P(p["lwri"][0] - out * 1.8 * up_l + 0.02 * s, p["lwri"][1] - lift * 1.6 * up_l)
        p["rsho"] = P(p["rsho"][0], p["rsho"][1] - lift * 0.35 * up_r)
        p["relb"] = P(p["relb"][0] + out * up_r, p["relb"][1] - lift * 0.9 * up_r)
        p["rwri"] = P(p["rwri"][0] + out * 1.8 * up_r - 0.02 * s, p["rwri"][1] - lift * 1.6 * up_r)
        h = osc(t, dur, 2) * 0.012
        p["lhip"] = P(p["lhip"][0] - h, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] + h, p["rhip"][1])
        p["nose"] = P(p["nose"][0] + h * 0.8, p["nose"][1])
        p["lear"] = P(p["lear"][0] + h * 0.8, p["lear"][1])
        p["rear"] = P(p["rear"][0] + h * 0.8, p["rear"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_bounce(seed):
    rng = random.Random(seed)
    amp = 0.018 + rng.random() * 0.030
    cyc = rng.choice([2, 2, 3, 4])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        d = max(0.0, osc(t, dur, cyc))
        u = max(0.0, -osc(t, dur, cyc))
        bob = amp * (d - 0.35 * u)
        for k in ("root", "lhip", "rhip"):
            p[k] = P(p[k][0], p[k][1] + bob)
        for k in ("neck", "nose", "lear", "rear"):
            p[k] = P(p[k][0], p[k][1] + bob * 0.9)
        s = osc(t, dur, 2)
        p["lkne"] = P(p["lkne"][0] + 0.03 * s, p["lkne"][1] - 0.02 + bob * 0.5)
        p["rkne"] = P(p["rkne"][0] - 0.03 * s, p["rkne"][1] - 0.02 + bob * 0.5)
        pump = 0.05 * d + 0.02
        p["lelb"] = P(p["lelb"][0] - pump, p["lelb"][1] + 0.04 * d)
        p["relb"] = P(p["relb"][0] + pump, p["relb"][1] + 0.04 * d)
        p["lwri"] = P(p["lwri"][0] - pump * 1.6, p["lwri"][1] - 0.05 * u)
        p["rwri"] = P(p["rwri"][0] + pump * 1.6, p["rwri"][1] - 0.05 * u)
        return clamp_pose(p)
    return pose, None, dur


def fam_squat(seed):
    rng = random.Random(seed)
    depth = 0.09 + rng.random() * 0.07
    cyc = rng.choice([1, 1, 2])
    spread = 0.07 + rng.random() * 0.05
    arms_up = rng.random() < 0.6
    lean = rng.uniform(0.0, 0.05)
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        per = dur / cyc
        d = math.sin(((t % per) / per) * math.pi)
        p["root"] = P(p["root"][0], p["root"][1] + (depth + lean) * d)
        p["lhip"] = P(p["lhip"][0], p["lhip"][1] + depth * d)
        p["rhip"] = P(p["rhip"][0], p["rhip"][1] + depth * d)
        p["lkne"] = P(p["lkne"][0] + spread * d, p["lkne"][1] + 0.04 * d)
        p["rkne"] = P(p["rkne"][0] - spread * d, p["rkne"][1] + 0.04 * d)
        p["lank"] = P(p["lank"][0] + spread * 0.6 * d, p["lank"][1])
        p["rank"] = P(p["rank"][0] - spread * 0.6 * d, p["rank"][1])
        for k in ("neck", "nose", "lear", "rear"):
            p[k] = P(p[k][0], p[k][1] + depth * 0.8 * d)
        if arms_up:
            p["lelb"] = P(p["lelb"][0] - 0.04 * d, p["lelb"][1] - 0.16 * d)
            p["relb"] = P(p["relb"][0] + 0.04 * d, p["relb"][1] - 0.16 * d)
            p["lwri"] = P(p["lwri"][0] - 0.07 * d, p["lwri"][1] - 0.28 * d)
            p["rwri"] = P(p["rwri"][0] + 0.07 * d, p["rwri"][1] - 0.28 * d)
        else:
            p["lwri"] = P(p["lwri"][0] - 0.05 * d, p["lwri"][1] + 0.05 * d)
            p["rwri"] = P(p["rwri"][0] + 0.05 * d, p["rwri"][1] + 0.05 * d)
            p["lelb"] = P(p["lelb"][0] - 0.03 * d, p["lelb"][1] + 0.02 * d)
            p["relb"] = P(p["relb"][0] + 0.03 * d, p["relb"][1] + 0.02 * d)
        return clamp_pose(p)
    return pose, None, dur


def fam_punch(seed):
    rng = random.Random(seed)
    reach = 0.08 + rng.random() * 0.07
    cyc = rng.choice([1, 1, 2])
    twist = 0.02 + rng.random() * 0.03
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        lp = max(0.0, s)
        rp = max(0.0, -s)
        tw = s * twist
        p["lsho"] = P(p["lsho"][0] - 0.02 * lp, p["lsho"][1])
        p["lelb"] = P(p["lelb"][0] - 0.05 * lp, p["lelb"][1] - 0.01 * lp)
        p["lwri"] = P(p["lwri"][0] - reach * lp, p["lwri"][1] - 0.02 * lp)
        p["rsho"] = P(p["rsho"][0] + 0.02 * rp, p["rsho"][1])
        p["relb"] = P(p["relb"][0] + 0.05 * rp, p["relb"][1] - 0.01 * rp)
        p["rwri"] = P(p["rwri"][0] + reach * rp, p["rwri"][1] - 0.02 * rp)
        p["lhip"] = P(p["lhip"][0] - tw, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] - tw, p["rhip"][1])
        p["neck"] = P(p["neck"][0] + tw * 0.5, p["neck"][1])
        p["nose"] = P(p["nose"][0] + tw * 0.5, p["nose"][1])
        p["lear"] = P(p["lear"][0] + tw * 0.5, p["lear"][1])
        p["rear"] = P(p["rear"][0] + tw * 0.5, p["rear"][1])
        bob = 0.01 * (1.0 - abs(s))
        p["root"] = P(p["root"][0], p["root"][1] - bob)
        p["lkne"] = P(p["lkne"][0] + 0.02 + 0.015 * s, p["lkne"][1] - 0.015)
        p["rkne"] = P(p["rkne"][0] - 0.02 + 0.015 * s, p["rkne"][1] - 0.015)
        return clamp_pose(p)
    return pose, None, dur


def fam_armsup(seed):
    rng = random.Random(seed)
    lift = 0.10 + rng.random() * 0.10
    out = 0.05 + rng.random() * 0.06
    cyc = rng.choice([1, 2])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        wob = osc(t, dur, cyc * 2 + 1) * 0.02
        p["lsho"] = P(p["lsho"][0], p["lsho"][1] - lift * 0.25)
        p["rsho"] = P(p["rsho"][0], p["rsho"][1] - lift * 0.25)
        p["lelb"] = P(p["lelb"][0] - out, p["lelb"][1] - lift * 0.8)
        p["relb"] = P(p["relb"][0] + out, p["relb"][1] - lift * 0.8)
        p["lwri"] = P(p["lwri"][0] - out * 1.5 + wob, p["lwri"][1] - lift * 1.5)
        p["rwri"] = P(p["rwri"][0] + out * 1.5 - wob, p["rwri"][1] - lift * 1.5)
        bob = 0.012 * (1.0 - abs(s))
        for k in ("root", "neck", "nose", "lear", "rear"):
            p[k] = P(p[k][0], p[k][1] - bob)
        p["nose"] = P(p["nose"][0] + 0.015 * s, p["nose"][1])
        p["lear"] = P(p["lear"][0] + 0.015 * s, p["lear"][1])
        p["rear"] = P(p["rear"][0] + 0.015 * s, p["rear"][1])
        p["lhip"] = P(p["lhip"][0] - 0.015 * s, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] + 0.015 * s, p["rhip"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_twist(seed):
    rng = random.Random(seed)
    amp = 0.03 + rng.random() * 0.05
    cyc = rng.choice([1, 2, 2])
    arm = amp * 2.2
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        p["lsho"] = P(p["lsho"][0] - amp * s, p["lsho"][1])
        p["rsho"] = P(p["rsho"][0] + amp * s, p["rsho"][1])
        p["lhip"] = P(p["lhip"][0] + amp * s, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] - amp * s, p["rhip"][1])
        p["neck"] = P(p["neck"][0] - amp * 0.7 * s, p["neck"][1])
        p["nose"] = P(p["nose"][0] - amp * 0.6 * s, p["nose"][1])
        p["lear"] = P(p["lear"][0] - amp * 0.6 * s, p["lear"][1])
        p["rear"] = P(p["rear"][0] - amp * 0.6 * s, p["rear"][1])
        p["lelb"] = P(p["lelb"][0] - arm * 0.7 * s, p["lelb"][1] + arm * 0.15 * abs(s))
        p["relb"] = P(p["relb"][0] + arm * 0.7 * s, p["relb"][1] + arm * 0.15 * abs(s))
        p["lwri"] = P(p["lwri"][0] - arm * 1.3 * s, p["lwri"][1] + arm * 0.3 * abs(s))
        p["rwri"] = P(p["rwri"][0] + arm * 1.3 * s, p["rwri"][1] + arm * 0.3 * abs(s))
        p["lkne"] = P(p["lkne"][0] + 0.025 * s, p["lkne"][1])
        p["rkne"] = P(p["rkne"][0] - 0.025 * s, p["rkne"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_hipcircle(seed):
    rng = random.Random(seed)
    ax = 0.025 + rng.random() * 0.03
    ay = 0.02 + rng.random() * 0.025
    cyc = rng.choice([1, 2])
    dirn = rng.choice([-1.0, 1.0])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        a = dirn * 2 * math.pi * cyc * t / dur
        hx = ax * math.cos(a)
        hy = ay * math.sin(a)
        p["lhip"] = P(p["lhip"][0] + hx, p["lhip"][1] + hy)
        p["rhip"] = P(p["rhip"][0] + hx, p["rhip"][1] + hy)
        p["root"] = P(p["root"][0] + hx * 0.8, p["root"][1] + hy * 0.8)
        p["lsho"] = P(p["lsho"][0] - hx * 0.35, p["lsho"][1])
        p["rsho"] = P(p["rsho"][0] - hx * 0.35, p["rsho"][1])
        p["neck"] = P(p["neck"][0] - hx * 0.3, p["neck"][1])
        p["nose"] = P(p["nose"][0] - hx * 0.3, p["nose"][1])
        p["lear"] = P(p["lear"][0] - hx * 0.3, p["lear"][1])
        p["rear"] = P(p["rear"][0] - hx * 0.3, p["rear"][1])
        p["lkne"] = P(p["lkne"][0] + hx * 0.6, p["lkne"][1])
        p["rkne"] = P(p["rkne"][0] + hx * 0.6, p["rkne"][1])
        p["lelb"] = P(p["lelb"][0] - 0.09, p["lelb"][1] - 0.02)
        p["relb"] = P(p["relb"][0] + 0.09, p["relb"][1] - 0.02)
        p["lwri"] = P(p["lwri"][0] - 0.14 + hx * 0.4, p["lwri"][1] - 0.03)
        p["rwri"] = P(p["rwri"][0] + 0.14 + hx * 0.4, p["rwri"][1] - 0.03)
        return clamp_pose(p)
    return pose, None, dur


def fam_step(seed):
    rng = random.Random(seed)
    amp = 0.05 + rng.random() * 0.05
    cyc = rng.choice([1, 2, 2])
    clap = rng.random() < 0.5
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        p["root"] = P(p["root"][0] + amp * s, p["root"][1])
        p["lhip"] = P(p["lhip"][0] + amp * s, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] + amp * s, p["rhip"][1])
        p["lank"] = P(p["lank"][0] - amp * 0.6 * s, p["lank"][1])
        p["rank"] = P(p["rank"][0] - amp * 0.6 * s, p["rank"][1])
        p["lkne"] = P(p["lkne"][0] + amp * 0.4 * s - 0.02 * max(0.0, -s),
                      p["lkne"][1] - 0.03 * max(0.0, -s))
        p["rkne"] = P(p["rkne"][0] + amp * 0.4 * s - 0.02 * max(0.0, s),
                      p["rkne"][1] - 0.03 * max(0.0, s))
        p["neck"] = P(p["neck"][0] + amp * 0.8 * s, p["neck"][1])
        p["nose"] = P(p["nose"][0] + amp * 0.8 * s, p["nose"][1])
        p["lear"] = P(p["lear"][0] + amp * 0.8 * s, p["lear"][1])
        p["rear"] = P(p["rear"][0] + amp * 0.8 * s, p["rear"][1])
        if clap:
            c = max(0.0, -osc(t, dur, cyc * 2)) * 0.07
            p["lwri"] = P(p["lwri"][0] + c, p["lwri"][1] - 0.04 * max(0.0, -s))
            p["rwri"] = P(p["rwri"][0] - c, p["rwri"][1] - 0.04 * max(0.0, -s))
            p["lelb"] = P(p["lelb"][0] + c * 0.5, p["lelb"][1] - 0.03 * max(0.0, -s))
            p["relb"] = P(p["relb"][0] - c * 0.5, p["relb"][1] - 0.03 * max(0.0, -s))
        else:
            sw = 0.04 * s
            p["lwri"] = P(p["lwri"][0] + amp * s + sw, p["lwri"][1])
            p["rwri"] = P(p["rwri"][0] + amp * s - sw, p["rwri"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_headbob(seed):
    rng = random.Random(seed)
    nod = 0.015 + rng.random() * 0.03
    shake = rng.random() * 0.02
    cyc = rng.choice([1, 2, 2, 3])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        n = osc(t, dur, cyc)
        sh = osc(t, dur, 1)
        p["nose"] = P(p["nose"][0] + shake * sh, p["nose"][1] + nod * n)
        p["lear"] = P(p["lear"][0] + shake * sh, p["lear"][1] + nod * n)
        p["rear"] = P(p["rear"][0] + shake * sh, p["rear"][1] + nod * n)
        p["neck"] = P(p["neck"][0] + shake * 0.5 * sh, p["neck"][1] + nod * 0.3 * n)
        s = osc(t, dur, 2)
        p["lwri"] = P(p["lwri"][0] - 0.04 * s, p["lwri"][1] + 0.02 * abs(s))
        p["rwri"] = P(p["rwri"][0] + 0.04 * s, p["rwri"][1] + 0.02 * abs(s))
        p["lsho"] = P(p["lsho"][0] - 0.015 * s, p["lsho"][1])
        p["rsho"] = P(p["rsho"][0] + 0.015 * s, p["rsho"][1])
        p["root"] = P(p["root"][0] + 0.01 * s, p["root"][1])
        p["lhip"] = P(p["lhip"][0] - 0.01 * s, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] + 0.01 * s, p["rhip"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_flap(seed):
    rng = random.Random(seed)
    amp = 0.09 + rng.random() * 0.07
    cyc = rng.choice([1, 2, 2])
    jump = 0.015 + rng.random() * 0.02
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        up = max(0.0, s)
        dn = max(0.0, -s)
        p["lelb"] = P(p["lelb"][0] - 0.07, p["lelb"][1] - 0.05 - amp * 0.2 * up)
        p["relb"] = P(p["relb"][0] + 0.07, p["relb"][1] - 0.05 - amp * 0.2 * up)
        p["lwri"] = P(p["lwri"][0] - 0.09, p["lwri"][1] - amp * up + amp * 0.35 * dn)
        p["rwri"] = P(p["rwri"][0] + 0.09, p["rwri"][1] - amp * up + amp * 0.35 * dn)
        bob = jump * (1.0 - abs(s))
        for k in ("root", "lhip", "rhip", "neck", "nose", "lear", "rear", "lank", "rank"):
            p[k] = P(p[k][0], p[k][1] - bob)
        p["lkne"] = P(p["lkne"][0], p["lkne"][1] - bob * 0.4)
        p["rkne"] = P(p["rkne"][0], p["rkne"][1] - bob * 0.4)
        return clamp_pose(p)
    return pose, None, dur


def fam_row(seed):
    rng = random.Random(seed)
    reach = 0.07 + rng.random() * 0.05
    lift = 0.03 + rng.random() * 0.03
    cyc = rng.choice([1, 2])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        a = 2 * math.pi * cyc * t / dur
        px = reach * math.cos(a)
        py = lift * math.sin(a)
        p["lwri"] = P(p["lwri"][0] - 0.02 - px, p["lwri"][1] + 0.05 - py)
        p["rwri"] = P(p["rwri"][0] + 0.02 + px, p["rwri"][1] + 0.05 - py)
        p["lelb"] = P(p["lelb"][0] - px * 0.6, p["lelb"][1] + 0.02 - py * 0.6)
        p["relb"] = P(p["relb"][0] + px * 0.6, p["relb"][1] + 0.02 - py * 0.6)
        lean = 0.02 * math.sin(a + math.pi / 2)
        p["neck"] = P(p["neck"][0], p["neck"][1] + lean)
        p["nose"] = P(p["nose"][0], p["nose"][1] + lean)
        p["lear"] = P(p["lear"][0], p["lear"][1] + lean)
        p["rear"] = P(p["rear"][0], p["rear"][1] + lean)
        p["root"] = P(p["root"][0], p["root"][1] + lean * 0.5)
        p["lkne"] = P(p["lkne"][0] + 0.02 * math.sin(a), p["lkne"][1] - 0.02 * max(0.0, math.sin(a)))
        p["rkne"] = P(p["rkne"][0] - 0.02 * math.sin(a), p["rkne"][1] - 0.02 * max(0.0, math.sin(a)))
        return clamp_pose(p)
    return pose, None, dur


def fam_jumpjack(seed):
    rng = random.Random(seed)
    lift = 0.14 + rng.random() * 0.10
    out_arm = 0.06 + rng.random() * 0.04
    out_leg = 0.03 + rng.random() * 0.03
    cyc = rng.choice([1, 2])
    jump = 0.02 + rng.random() * 0.02
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        up = max(0.0, s)
        p["lelb"] = P(p["lelb"][0] - out_arm * up, p["lelb"][1] - lift * 0.7 * up)
        p["relb"] = P(p["relb"][0] + out_arm * up, p["relb"][1] - lift * 0.7 * up)
        p["lwri"] = P(p["lwri"][0] - out_arm * 1.8 * up, p["lwri"][1] - lift * up)
        p["rwri"] = P(p["rwri"][0] + out_arm * 1.8 * up, p["rwri"][1] - lift * up)
        p["lank"] = P(p["lank"][0] - out_leg * 1.6 * up, p["lank"][1])
        p["rank"] = P(p["rank"][0] + out_leg * 1.6 * up, p["rank"][1])
        p["lkne"] = P(p["lkne"][0] - out_leg * up, p["lkne"][1])
        p["rkne"] = P(p["rkne"][0] + out_leg * up, p["rkne"][1])
        bob = jump * (1.0 - abs(s))
        for k in ("root", "lhip", "rhip", "neck", "nose", "lear", "rear",
                  "lank", "rank", "lkne", "rkne", "lsho", "rsho"):
            p[k] = P(p[k][0], p[k][1] - bob)
        return clamp_pose(p)
    return pose, None, dur


def fam_wiper(seed):
    """擦玻璃：双手在身前画圈（李萨如图），双圈变体为反向。"""
    rng = random.Random(seed)
    rad = 0.07 + rng.random() * 0.06
    cyc = rng.choice([1, 1, 2, 2, 3])
    reverse = rng.random() < 0.5
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        cx = osc(t, dur, cyc, math.pi / 2) * rad
        cy = osc(t, dur, cyc) * rad * 0.75
        sgn = -1.0 if reverse else 1.0
        p["lwri"] = P(p["lwri"][0] - 0.06 + cx, p["lwri"][1] - 0.10 + cy)
        p["rwri"] = P(p["rwri"][0] + 0.06 + cx * sgn, p["rwri"][1] - 0.10 + cy)
        p["lelb"] = P(p["lelb"][0] - 0.03 + cx * 0.5, p["lelb"][1] - 0.05 + cy * 0.4)
        p["relb"] = P(p["relb"][0] + 0.03 + cx * 0.5 * sgn, p["relb"][1] - 0.05 + cy * 0.4)
        s = osc(t, dur, 2) * 0.02
        p["root"] = P(p["root"][0] + s, p["root"][1])
        p["nose"] = P(p["nose"][0] + s * 0.7, p["nose"][1])
        p["lear"] = P(p["lear"][0] + s * 0.7, p["lear"][1])
        p["rear"] = P(p["rear"][0] + s * 0.7, p["rear"][1])
        return clamp_pose(p)
    return pose, None, dur


def fam_horse(seed):
    """骑马舞：双手前握缰绳弹动，双脚交替抬膝。"""
    rng = random.Random(seed)
    cyc = rng.choice([2, 2, 4])
    amp = 0.03 + rng.random() * 0.03
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        bob = amp * max(0.0, osc(t, dur, cyc))
        for k in ("root", "lhip", "rhip", "neck", "nose", "lear", "rear"):
            p[k] = P(p[k][0], p[k][1] + bob)
        alt = osc(t, dur, 2)
        p["lkne"] = P(p["lkne"][0], p["lkne"][1] - 0.06 * max(0.0, alt))
        p["rkne"] = P(p["rkne"][0], p["rkne"][1] - 0.06 * max(0.0, -alt))
        p["lank"] = P(p["lank"][0] + 0.02 * alt, p["lank"][1] - 0.04 * max(0.0, alt))
        p["rank"] = P(p["rank"][0] + 0.02 * alt, p["rank"][1] - 0.04 * max(0.0, -alt))
        pump = 0.04 * max(0.0, osc(t, dur, cyc))
        p["lwri"] = P(p["lwri"][0] + 0.10 - pump, p["lwri"][1] - 0.03)
        p["rwri"] = P(p["rwri"][0] - 0.10 + pump, p["rwri"][1] - 0.03)
        p["lelb"] = P(p["lelb"][0] + 0.02 - pump * 0.5, p["lelb"][1] - 0.02)
        p["relb"] = P(p["relb"][0] - 0.02 + pump * 0.5, p["relb"][1] - 0.02)
        return clamp_pose(p)
    return pose, None, dur


def fam_gesture(seed):
    """手势舞：胸前比心/点赞/鼓掌三种手势（整周期正弦驱动）。"""
    rng = random.Random(seed)
    cyc = rng.choice([1, 2, 2])
    amp = 0.04 + rng.random() * 0.04
    mode = rng.choice(["heart", "up", "clap"])
    dur = 4.0

    def pose(t, p):
        p = dict(p)
        s = osc(t, dur, cyc)
        if mode == "heart":
            apart = amp * max(0.0, -s)
            p["lwri"] = P(p["lwri"][0] + 0.09 - apart, p["lwri"][1] - 0.06)
            p["rwri"] = P(p["rwri"][0] - 0.09 + apart, p["rwri"][1] - 0.06)
            p["lelb"] = P(p["lelb"][0] + 0.02, p["lelb"][1] - 0.02 - apart * 0.4)
            p["relb"] = P(p["relb"][0] - 0.02, p["relb"][1] - 0.02 - apart * 0.4)
        elif mode == "up":
            u = max(0.0, s) * 0.07
            p["rwri"] = P(p["rwri"][0] + 0.05, p["rwri"][1] - 0.05 - u)
            p["relb"] = P(p["relb"][0] + 0.02, p["relb"][1] - 0.02 - u * 0.5)
            p["lwri"] = P(p["lwri"][0] - 0.04 + 0.01 * osc(t, dur, 2), p["lwri"][1] + 0.02)
        else:
            apart = amp * max(0.0, -s)
            p["lwri"] = P(p["lwri"][0] + 0.09 - apart, p["lwri"][1] - 0.05)
            p["rwri"] = P(p["rwri"][0] - 0.09 + apart, p["rwri"][1] - 0.05)
        head = 0.008 * osc(t, dur, 2)
        p["neck"] = P(p["neck"][0], p["neck"][1] + head)
        p["nose"] = P(p["nose"][0], p["nose"][1] + head)
        p["lear"] = P(p["lear"][0], p["lear"][1] + head)
        p["rear"] = P(p["rear"][0], p["rear"][1] + head)
        return clamp_pose(p)
    return pose, None, dur


# ================= 8 个球类动作（周期整除时长 → 循环无缝） =================

def fam_dribble(seed, kind):
    rng = random.Random(seed)
    # 时长 6s，拍球周期 = 6/k（k 为偶数 → 所有正弦项在 t=6 归零）
    if kind == "fast":
        k = rng.choice([16, 18, 20])
    else:
        k = rng.choice([10, 12, 14])
    period = 6.0 / k
    hand_y = rng.uniform(0.42, 0.50) if kind == "high" else rng.uniform(0.30, 0.35)
    ground_y = 0.735
    radius = rng.uniform(0.045, 0.06)
    lateral = rng.uniform(0.015, 0.04)
    side_amp = 0.07 if kind == "side" else 0.0
    dur = 6.0

    def ball(t):
        ph = (t % period) / period
        if ph < 0.5:
            u = ph / 0.5
            y = hand_y + (ground_y - hand_y) * (u * u)
        else:
            u = (ph - 0.5) / 0.5
            y = ground_y + (hand_y - ground_y) * (2 * u - u * u)
        x = 0.52 + side_amp * math.sin(math.pi * k * t / 6.0) \
            + lateral * math.sin(math.pi * k * t / 12.0)
        return x, y, radius, 1.0

    def pose(t, p):
        p = dict(p)
        bx, by = ball(t)[0], ball(t)[1]
        hand_target_y = hand_y + (by - hand_y) * 0.6
        p["rwri"] = P(bx + 0.005, hand_target_y)
        p["relb"] = P(p["relb"][0] + 0.02, p["relb"][1] + (hand_target_y - hand_y) * 0.5)
        if kind == "side":
            lx = 0.52 - side_amp * math.sin(math.pi * k * t / 6.0) + 0.005
            p["lwri"] = P(lx, hand_target_y + 0.02)
            p["lelb"] = P(p["lelb"][0] - 0.03, p["lelb"][1] + (hand_target_y - hand_y) * 0.5)
        else:
            s = math.sin(math.pi * t)
            p["lwri"] = P(p["lwri"][0] - 0.01 + 0.03 * s, p["lwri"][1])
            p["lelb"] = P(p["lelb"][0] + 0.02 * s, p["lelb"][1])
        bob = 0.016 * (1.0 - abs(math.sin(((t % period) / period) * math.pi)))
        for kk in ("root", "neck", "nose", "lhip", "rhip"):
            p[kk] = P(p[kk][0], p[kk][1] - bob)
        alt = math.sin(math.pi * t)
        p["lkne"] = P(p["lkne"][0] + 0.03 + 0.02 * alt, p["lkne"][1] - 0.02)
        p["rkne"] = P(p["rkne"][0] - 0.03 + 0.02 * alt, p["rkne"][1] - 0.02)
        return clamp_pose(p)
    return pose, ball, dur


def fam_toss(seed, high):
    rng = random.Random(seed)
    period = rng.choice([1.0, 1.2])   # 6/period ∈ {5, 6} → 整数，缝合
    hand_y = 0.30
    apex = rng.uniform(0.12, 0.18) if high else rng.uniform(0.20, 0.26)
    radius = rng.uniform(0.045, 0.055)
    dur = 6.0

    def ball(t):
        ph = (t % period) / period
        y = hand_y - (hand_y - apex) * 4.0 * ph * (1.0 - ph)
        x = 0.55 + 0.02 * math.sin(math.pi * t / period)
        return x, y, radius, 1.0

    def pose(t, p):
        p = dict(p)
        bx, by = ball(t)[0], ball(t)[1]
        follow = 0.55 + 0.02 * math.sin(math.pi * t / period)
        p["rwri"] = P(follow, by + 0.06)
        p["relb"] = P(p["relb"][0] + 0.02, p["relb"][1] - 0.06 - (hand_y - by) * 0.3)
        p["rsho"] = P(p["rsho"][0], p["rsho"][1] - (hand_y - by) * 0.15)
        ph = (t % period) / period
        catch = 1.0 - abs(math.sin(ph * math.pi))
        for kk in ("root", "neck", "nose"):
            p[kk] = P(p[kk][0], p[kk][1] - 0.012 * catch)
        s = math.sin(math.pi * t)
        p["lwri"] = P(p["lwri"][0] - 0.01 + 0.03 * s, p["lwri"][1])
        p["lkne"] = P(p["lkne"][0] + 0.02 + 0.015 * s, p["lkne"][1] - 0.015)
        p["rkne"] = P(p["rkne"][0] - 0.02 + 0.015 * s, p["rkne"][1] - 0.015)
        return clamp_pose(p)
    return pose, ball, dur


def fam_circle(seed, reverse):
    rng = random.Random(seed)
    period = 6.0 / rng.choice([4, 5])   # 整数圈 → 缝合
    r = rng.uniform(0.055, 0.085)
    radius = rng.uniform(0.045, 0.06)
    cy = rng.uniform(0.38, 0.44)
    dur = 6.0
    dirn = -1.0 if reverse else 1.0

    def ball(t):
        a = dirn * 2 * math.pi * t / period
        x = 0.5 + r * math.cos(a)
        y = cy + r * 0.55 * math.sin(a)
        return x, y, radius, 1.0

    def pose(t, p):
        p = dict(p)
        a1 = dirn * 2 * math.pi * t / period
        a2 = a1 + math.pi
        rr = r - 0.02
        p["lwri"] = P(0.5 + rr * math.cos(a1), cy + rr * 0.55 * math.sin(a1) + 0.02)
        p["rwri"] = P(0.5 + rr * math.cos(a2), cy + rr * 0.55 * math.sin(a2) + 0.02)
        p["lelb"] = P(0.5 + rr * 0.4 * math.cos(a1) - 0.05, cy + rr * 0.55 * 0.4 * math.sin(a1) - 0.05)
        p["relb"] = P(0.5 + rr * 0.4 * math.cos(a2) + 0.05, cy + rr * 0.55 * 0.4 * math.sin(a2) - 0.05)
        s = math.sin(2 * math.pi * t / (period / 2))
        p["root"] = P(p["root"][0] + 0.015 * s, p["root"][1])
        p["lhip"] = P(p["lhip"][0] - 0.015 * s, p["lhip"][1])
        p["rhip"] = P(p["rhip"][0] + 0.015 * s, p["rhip"][1])
        p["lkne"] = P(p["lkne"][0] - 0.02 * s, p["lkne"][1] - 0.02)
        p["rkne"] = P(p["rkne"][0] + 0.02 * s, p["rkne"][1] - 0.02)
        p["nose"] = P(p["nose"][0] + 0.015 * s, p["nose"][1])
        p["lear"] = P(p["lear"][0] + 0.015 * s, p["lear"][1])
        p["rear"] = P(p["rear"][0] + 0.015 * s, p["rear"][1])
        return clamp_pose(p)
    return pose, ball, dur


# ================= 组装 120 个姿势（家族轮转穿插球类，避免连播单调） =================

NON_BALL_FAMS = [
    (SWAY_NAMES, SWAY_EN, fam_sway), (WAVE_NAMES, WAVE_EN, fam_wave),
    (BOUNCE_NAMES, BOUNCE_EN, fam_bounce), (SQUAT_NAMES, SQUAT_EN, fam_squat),
    (PUNCH_NAMES, PUNCH_EN, fam_punch), (ARMSUP_NAMES, ARMSUP_EN, fam_armsup),
    (TWIST_NAMES, TWIST_EN, fam_twist), (HIPCIRCLE_NAMES, HIPCIRCLE_EN, fam_hipcircle),
    (STEP_NAMES, STEP_EN, fam_step), (HEADBOB_NAMES, HEADBOB_EN, fam_headbob),
    (FLAP_NAMES, FLAP_EN, fam_flap), (ROW_NAMES, ROW_EN, fam_row),
    (JUMPJACK_NAMES, JUMPJACK_EN, fam_jumpjack),
    (WIPER_NAMES, WIPER_EN, fam_wiper), (HORSE_NAMES, HORSE_EN, fam_horse),
    (GESTURE_NAMES, GESTURE_EN, fam_gesture),
]

BALL_SPECS = [
    ("低空运球", "Low Dribble", lambda seed: fam_dribble(seed, "low")),
    ("高运球", "High Dribble", lambda seed: fam_dribble(seed, "high")),
    ("左右运球", "Side Dribble", lambda seed: fam_dribble(seed, "side")),
    ("变速运球", "Variable Dribble", lambda seed: fam_dribble(seed, "fast")),
    ("抛球接球", "Toss & Catch", lambda seed: fam_toss(seed, False)),
    ("高抛接球", "High Toss & Catch", lambda seed: fam_toss(seed, True)),
    ("绕腰转球", "Waist Spin", lambda seed: fam_circle(seed, False)),
    ("反绕腰球", "Reverse Waist Spin", lambda seed: fam_circle(seed, True)),
]


def build_pose_specs():
    order = []
    for i in range(7):
        for names, names_en, fam in NON_BALL_FAMS:
            order.append((names[i], names_en[i], partial(fam)))
    # 8 个球类动作均匀散布在 112 个无球姿势之间（每 14 个插 1 个）
    ball_at = {14, 28, 42, 56, 70, 84, 98, 112}
    specs = []
    ball_iter = iter(BALL_SPECS)
    for idx, spec in enumerate(order, start=1):
        specs.append(spec)
        if idx in ball_at:
            specs.append(next(ball_iter))
    assert len(specs) == 120, len(specs)
    return specs


def validate_clip(c):
    assert c["schemaVersion"] == 1
    assert len(c["frames"]) >= 2
    frames = c["frames"]
    assert frames[0]["t"] == 0.0
    prev = -1.0
    for i, f in enumerate(frames):
        assert f["t"] > prev, (c["id"], i)
        prev = f["t"]
        assert f["t"] <= c["durationSec"] + 1e-4, (c["id"], i)
        assert set(f["joints"].keys()) == set(JOINTS), (c["id"], i, "joints")
        for k, v in f["joints"].items():
            assert len(v) == 3, (c["id"], i, k)
            assert -0.2 <= v[0] <= 1.2 and -0.2 <= v[1] <= 1.2, (c["id"], i, k, v)
            assert v[2] == 1.0, (c["id"], i, k)
        if c["hasBall"]:
            b = f["ball"]
            assert b is not None and len(b) == 4, (c["id"], i, "ball")
            assert 0 < b[2] <= 0.5, (c["id"], i, b)
            assert 0 <= b[3] <= 1, (c["id"], i, b)
    first = frames[0]["joints"]
    last = frames[-1]["joints"]
    for k in JOINTS:
        assert abs(first[k][0] - last[k][0]) < 1e-3, (c["id"], k, "x-seam")
        assert abs(first[k][1] - last[k][1]) < 1e-3, (c["id"], k, "y-seam")
    if c["hasBall"]:
        b0, b1 = frames[0]["ball"], frames[-1]["ball"]
        assert abs(b0[0] - b1[0]) < 1e-3 and abs(b0[1] - b1[1]) < 1e-3, (c["id"], "ball-seam")


def main():
    os.makedirs(OUT_DIR, exist_ok=True)

    originals = [
        # 篮球排第一：开始蹦迪的默认/第一个动作
        clip("basketball", "打篮球 鸡你太美", 8.0, 120, True, basketball_pose,
             basketball_ball, name_en="Basketball · Ji Ni Tai Mei"),
        clip("idle", "静立呼吸（原创）", 4.0, 120, False, idle_pose,
             name_en="Idle Breathing (Original)"),
        clip("wave", "摆臂挥手（原创）", 4.0, 120, False, wave_pose,
             name_en="Arm Wave (Original)"),
        clip("squat", "深蹲律动（原创）", 4.0, 120, False, squat_pose,
             name_en="Squat Groove (Original)"),
    ]

    poses = []
    for n, (name, name_en, fam_fn) in enumerate(build_pose_specs(), start=1):
        seed = 1000 + n
        pose_fn, ball_fn, dur = fam_fn(seed)
        poses.append(clip("pose_%03d" % n, name, dur, 120, ball_fn is not None,
                          pose_fn, ball_fn, name_en=name_en))

    all_motions = originals + poses
    for m in all_motions:
        validate_clip(m)
        path = os.path.join(OUT_DIR, m["id"] + ".json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(m, f, ensure_ascii=False, separators=(",", ":"))
        print("wrote %s (%d frames)" % (os.path.basename(path), len(m["frames"])))

    index = {
        "schemaVersion": 1,
        "entries": [
            {"id": m["id"], "name": m["name"], "name_en": m["name_en"],
             "hasBall": m["hasBall"], "durationSec": m["durationSec"]}
            for m in all_motions
        ],
    }
    index_path = os.path.join(OUT_DIR, "index.json")
    with open(index_path, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, separators=(",", ":"))
    print("wrote %s (%d entries)" % (index_path, len(index["entries"])))

    total_frames = sum(len(m["frames"]) for m in all_motions)
    ball_count = sum(1 for m in all_motions if m["hasBall"])
    print("total: %d motions, %d frames, %d with ball" %
          (len(all_motions), total_frames, ball_count))


if __name__ == "__main__":
    main()

