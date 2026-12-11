"""Pose for every catalog image.

Key = drawable name without the "stretch_" prefix: <exercise>_<level>_<frame>,
for example c02_medium_1. Static exercises have one frame per level, dynamic
ones two (start and end of the movement). "ref" records which source picture
or video scene the pose was read from (source ids: docs/design/stretch-catalog.md §1).
Levels without a source picture are adjusted from the medium pose by the ROM
rule in §8.1 and say so ("조정").

Working side (R) = the person's right. Front view: on the viewer's left.
Side view: the person faces right and R is the near side.
"""
import copy

from figure import FORE, SHIN, THIGH, UPPER, add, angle_of, frame, ik, sub, vec

FLOOR = 112
LEVELS = ("low", "medium", "high")

SEATED_FRONT = {
    "view": "front", "floor": FLOOR, "pelvis": (60, 76), "torso": 180,
    "props": [{"kind": "chair_front", "x": 60, "floor": FLOOR}],
    "legs": {"R": {"thigh": -25, "scale": 0.45, "shin": -4, "foot": -90, "foot_len": 4},
             "L": {"thigh": 25, "scale": 0.45, "shin": 4, "foot": 90, "foot_len": 4}},
    "arms": {"R": {"hand": (50, 85), "elbow_hint": (38, 66)},
             "L": {"hand": (70, 85), "elbow_hint": (82, 66)}},
}
SEATED_SIDE = {
    "view": "side", "floor": FLOOR, "pelvis": (52, 81), "torso": 180,
    "props": [{"kind": "chair", "x": 44, "floor": FLOOR, "facing": 1}],
    "legs": {s: {"thigh": 83, "shin": 0, "foot": 90} for s in "RL"},
    "arms": {s: {"hand": (68, 78), "elbow_hint": (50, 70)} for s in "RL"},
}
STANDING_FRONT = {
    "view": "front", "floor": FLOOR, "pelvis": (60, 59), "torso": 180,
    "legs": {"R": {"thigh": 0, "shin": 0, "foot": -90, "foot_len": 4},
             "L": {"thigh": 0, "shin": 0, "foot": 90, "foot_len": 4}},
    "arms": {"R": {"upper": -6, "fore": -3}, "L": {"upper": 6, "fore": 3}},
}
STANDING_SIDE = {
    "view": "side", "floor": FLOOR, "pelvis": (55, 59), "torso": 180,
    "legs": {s: {"thigh": 0, "shin": 0, "foot": 90} for s in "RL"},
    "arms": {s: {"upper": 4, "fore": 10} for s in "RL"},
}


def pose(base, **over):
    p = copy.deepcopy(base)
    arms = over.pop("arms", None)
    legs = over.pop("legs", None)
    p.update(over)
    if arms:
        p["arms"].update(arms)
    if legs:
        p["legs"].update(legs)
    return p


def both(spec):
    return {"R": dict(spec), "L": dict(spec)}


def pelvis_arc(torso, r=None):
    """Arc around the pelvis from upright to the torso angle, outside the head."""
    return {"at": "pelvis", "r": 58, "from": 180 + (2 if torso > 180 else -2), "to": torso + (3 if torso > 180 else -3)}


POSES = {}


def put(ex, level, frames, ref):
    for i, p in enumerate(frames, 1):
        POSES[f"{ex}_{level}_{i}"] = {**p, "ref": ref}


# ── 목 ──────────────────────────────────────────────────────────────────────

def c01():
    refs = {"low": "K1 ② 사진(눈 감고 손 없이 고개 숙이기). 30°",
            "medium": "K3 목2 사진, N 목(의자) ol2kvAp7TRc 0:27~0:38(깍지 낀 손으로 머리를 앞으로 당김). 40°",
            "high": "K3 목2 사진, 끝 범위(조정). 52°"}
    for lv, neck in zip(LEVELS, (150, 140, 128)):
        p = pose(SEATED_SIDE, neck=neck, highlight=["neck", "upper_back"],
                 arrows=[{"at": "neckbase", "r": 24, "from": 178, "to": neck + 4}])
        if lv != "low":
            head = frame(p)["head"]
            p["arms"] = both({"hand": add(head, vec(neck + 60, 8)), "elbow_hint": add(head, vec(neck - 70, 16))})
        put("c01", lv, [p], refs[lv])


def head_tilt_front(neck, hand, neck_scale=1.0):
    """Seated front view, head tilted to the right (viewer's left), hand on the crown."""
    p = pose(SEATED_FRONT, neck=neck, neck_scale=neck_scale, highlight=["neck"],
             arrows=[{"at": "neckbase", "r": 24, "from": 176, "to": neck + 6}])
    if hand:
        head = frame(p)["head"]
        p["arms"]["R"] = {"hand": add(head, vec(neck - 30, 8.5)), "elbow_hint": (36, 18)}
    return p


def c02():
    put("c02", "low", [head_tilt_front(200, False)], "K3 목1 사진에서 손을 뺀 자세(조정). 기울기 20°")
    put("c02", "medium", [head_tilt_front(210, True)], "K3 목1 사진(손을 머리 위에 얹고 옆으로 당김), N 성인 목 d1tYcRykLPk 0:21~0:35. 기울기 30°")
    put("c02", "high", [head_tilt_front(220, True)], "K3 목1 사진, 끝 범위(조정). 기울기 40°")


def c03():
    # Diagonal: tilted toward the right and forward (head drawn lower = flexed).
    put("c03", "low", [head_tilt_front(200, False, 0.82)], "N 성인 목 d1tYcRykLPk 0:41~0:46 대각선 장면에서 손을 뺀 자세(조정)")
    put("c03", "medium", [head_tilt_front(208, True, 0.72)], "N 성인 목 d1tYcRykLPk 0:41~0:46(손으로 뒤통수를 대각선 앞으로 당김)")
    put("c03", "high", [head_tilt_front(215, True, 0.62)], "N 성인 목 d1tYcRykLPk 0:41~0:46, 끝 범위(조정)")


def c04():
    refs = {"low": "K3 목3 사진, 범위를 줄임(조정). 15°", "medium": "K3 목3 사진(엄지로 턱을 받쳐 밀어 올림), N 성인 목 d1tYcRykLPk 0:59~1:04(손으로 받치고 젖힘). 28°",
            "high": "K3 목3 사진, 끝 범위(조정). 38°"}
    for lv, neck in zip(LEVELS, (195, 208, 218)):
        p = pose(SEATED_SIDE, neck=neck, highlight=["neck", "chest"],
                 arrows=[{"at": "neckbase", "r": 24, "from": 182, "to": neck + 2}])
        head = frame(p)["head"]
        p["arms"] = both({"hand": add(head, vec(neck - 135, 8)), "elbow_hint": (68, 62)})
        put("c04", lv, [p], refs[lv])


def c05():
    refs = {"low": "K3 목4 사진에서 앞쪽 반원만(조정)", "medium": "K3 목4 사진, N 몸 돌림 스트레칭 kHVcsIjUSmg 0:32~0:46(허리에 손 얹고 목 돌리기)",
            "high": "K3 목4 사진, 원을 크게(조정)"}
    for lv, tilt, rx in zip(LEVELS, (15, 24, 32), (14, 16, 18)):
        half = lv == "low"
        a1 = {"at": (60, 21), "rx": rx, "ry": 4, "from": 270, "to": 450 if half else 600}
        a2 = {"at": (60, 21), "rx": rx, "ry": 4, "from": 90, "to": -90 if half else 420}
        f1 = pose(SEATED_FRONT, neck=180 + tilt, highlight=["neck"], arrows=[a1])
        f2 = pose(SEATED_FRONT, neck=180 - tilt, highlight=["neck"], arrows=[a2])
        put("c05", lv, [f1, f2], refs[lv])


# ── 어깨 · 가슴 · 등 윗부분 ─────────────────────────────────────────────────

def c06():
    refs = {"low": "K1 ⑤ 사진, 작게(조정)", "medium": "K1 ⑤ 사진(어깨를 귀 쪽으로 올렸다 내림)",
            "high": "K1 ⑤ 사진, 끝까지(조정)"}
    for lv, up in zip(LEVELS, (2.5, 4.0, 5.5)):
        arrows_up = [{"at": (40, 50), "line": [(0, 3), (0, -6)]}, {"at": (80, 50), "line": [(0, 3), (0, -6)]}]
        arrows_down = [{"at": (40, 50), "line": [(0, -6), (0, 3)]}, {"at": (80, 50), "line": [(0, -6), (0, 3)]}]
        f1 = pose(SEATED_FRONT, highlight=["neck"], arrows=arrows_up)
        f2 = pose(SEATED_FRONT, highlight=["neck"], shrug={"R": up, "L": up}, arrows=arrows_down)
        put("c06", lv, [f1, f2], refs[lv])


def c07():
    refs = {"low": "K3 어깨1 사진, 작은 원(조정)", "medium": "K3 어깨1 사진(어깨에 손 얹고 원 그리기)",
            "high": "N 팔꿈치 맞닿아 원그리기(의자) 6ws5Ze7ootE 0:24~0:53(팔꿈치를 앞에서 모으며 크게)"}
    for lv, (a, b) in zip(LEVELS, ((110, 330), (140, 315), (165, 300))):
        frames = []
        for up in (a, b):
            frames.append(pose(SEATED_SIDE, arms=both({"upper": up, "fore": up + 170}), highlight=["upper_R"],
                               arrows=[{"at": (52, 54), "r": 24, "from": up + 20, "to": up + 110}]))
        put("c07", lv, frames, refs[lv])


def c08():
    refs = {"low": "K3 어깨2 사진, 반대 손은 대기만(조정)",
            "medium": "K3 어깨2 사진, K2-3 어깨 스트레칭, N 성인 등/어깨 뒤 tmZ87GjdId4 0:06~0:20",
            "high": "K2-4 ③ 그림(당기면서 몸통을 반대로 돌림)"}
    for lv, tx in zip(LEVELS, (76, 84, 88)):
        p = pose(SEATED_FRONT, highlight=["upper_R"],
                 arrows=[{"at": "elbow_R", "line": [(-4, 9), (8, 9)]}])
        f = frame(p)
        target, hint = (tx, 53), (62, 64)
        p["arms"]["R"] = {"hand": target, "elbow_hint": hint}
        elbow, _ = ik(f["shoulders"]["R"], target, UPPER, FORE, hint)
        p["arms"]["L"] = {"hand": add(elbow, (2, 3)), "elbow_hint": (86, 68)}
        if lv == "high":
            p["twist"] = 0.85
            p["arrows"].append({"at": (60, 66), "rx": 18, "ry": 5, "from": -60, "to": 60})
        put("c08", lv, [p], refs[lv])


def c09():
    refs = {"low": "K3 어깨3 사진에서 당기지 않음(조정)",
            "medium": "K3 어깨3 사진, K1 ⑦ 사진, N 등/어깨 뒤(의자) R4oPhjIJoLw 0:37~1:07",
            "high": "K2-4 ② 그림(아래쪽 대각선으로 당겨 옆구리까지)"}
    for lv, up in zip(LEVELS, (184, 180, 177)):
        torso = 174 if lv == "high" else 180
        lean = torso - 180
        p = pose(SEATED_FRONT, torso=torso, highlight=["upper_R"] + (["side_R"] if lv == "high" else []),
                 arms={"R": {"upper": up + lean, "fore": 32 + lean, "behind": True}})
        if lv != "low":
            f = frame(p)
            s = f["shoulders"]["R"]
            elbow = add(s, vec(up + lean, UPPER))
            p["arms"]["L"] = {"hand": add(elbow, (2, -1)), "elbow_hint": (84, 32), "behind": True}
            p["arrows"] = [{"at": "elbow_R", "line": [(-2, -8), (8, -6)]}]
        if lv == "high":
            p["arrows"].append(pelvis_arc(torso, 44))
        put("c09", lv, [p], refs[lv])


def c10():
    refs = {"low": "K2-4 ⑤ 그림(등 뒤로 손을 맞잡고 가슴을 폄)",
            "medium": "K2-3 가슴·어깨 그림, N 성인 가슴/어깨 앞 cbV7XSVBM2w 0:16~0:29(맞잡은 팔을 뒤로 들어 올림)",
            "high": "K3 어깨4 사진(팔을 들고 고개까지 젖힘)"}
    spec = {"low": (338, 180, 180), "medium": (312, 182, 182), "high": (298, 185, 200)}
    for lv in LEVELS:
        arm, torso, neck = spec[lv]
        p = pose(STANDING_SIDE, torso=torso, neck=neck, arms=both({"upper": arm, "fore": arm + 4}),
                 highlight=["chest"])
        if lv != "low":
            p["arrows"] = [{"at": "hand_R", "line": [(-1, 8), (-7, 1)]}]
        put("c10", lv, [p], refs[lv])


def c11():
    refs = {"low": "K1 ⑥ 사진, 뒤로 조금(조정)", "medium": "K1 ⑥ 사진, 날개뼈를 모으는 정도(조정)",
            "high": "K1 ⑥ 사진(팔을 직각으로 들고 최대한 뒤로)"}
    for lv, (a, s) in zip(LEVELS, ((255, 0.35), (262, 0.55), (268, 0.75))):
        p = pose(SEATED_SIDE, arms=both({"upper": a, "upper_scale": s, "fore": 180}), highlight=["chest"],
                 arrows=[{"at": "elbow_R", "line": [(1, 5), (-8, 5)]}])
        put("c11", lv, [p], refs[lv])


def c12():
    refs = {"low": "N 가슴(의자) _tiMBPQ4YpM 0:28~0:50에서 젖히지 않고 팔꿈치만 벌림(조정)",
            "medium": "N 가슴(의자) _tiMBPQ4YpM 0:28~0:50(머리 뒤 깍지 끼고 상체를 뒤로 젖힘)",
            "high": "N 가슴(의자) _tiMBPQ4YpM 0:28~0:50, 끝 범위(조정)"}
    for lv, torso in zip(LEVELS, (180, 192, 200)):
        neck = torso + 5
        p = pose(SEATED_SIDE, torso=torso, neck=neck, highlight=["chest"])
        head = frame(p)["head"]
        p["arms"] = both({"hand": add(head, vec(neck + 90, 7)), "elbow_hint": add(head, vec(neck + 50, 16)), "behind": True})
        if lv != "low":
            p["arrows"] = [pelvis_arc(torso)]
        put("c12", lv, [p], refs[lv])


def c13():
    refs = {"low": "K2-4 ④ 그림에서 팔만 뻗음(조정)",
            "medium": "K2-4 ④ 그림, K3 허리2 사진(깍지 끼고 앞으로 밀며 머리를 숙임)",
            "high": "K2-3 등 스트레칭 그림(더 멀리 밀어 등을 둥글게)"}
    spec = {"low": (176, 172, 95, 85), "medium": (170, 155, 92, 92), "high": (164, 142, 95, 95)}
    for lv in LEVELS:
        torso, neck, up, fore = spec[lv]
        p = pose(SEATED_SIDE, torso=torso, neck=neck, arms=both({"upper": up, "fore": fore}),
                 highlight=["upper_back"], arrows=[{"at": "hand_R", "line": [(3, -4), (11, -4)]}])
        put("c13", lv, [p], refs[lv])


def c14():
    refs = {"low": "K2-3 전신 스트레칭 그림, 팔꿈치를 덜 폄(조정)",
            "medium": "K2-3 전신 스트레칭 그림(깍지 끼고 두 팔을 위로 쭉 폄)",
            "high": "K2-4 ① 그림(손바닥을 위로 뒤집어 끝까지)"}
    spec = {"low": (14, (38, 28), (82, 28), 0), "medium": (8, (47, 26), (73, 26), 0),
            "high": (5, (48, 24), (72, 24), 2)}
    for lv in LEVELS:
        y, hr, hl_, up = spec[lv]
        p = pose(SEATED_FRONT, shrug={"R": up, "L": up}, highlight=["side_R", "side_L"],
                 arms={"R": {"hand": (59, y), "elbow_hint": hr, "behind": True},
                       "L": {"hand": (61, y), "elbow_hint": hl_, "behind": True}},
                 arrows=[{"at": (36, 26), "line": [(0, 6), (0, -5)]}, {"at": (84, 26), "line": [(0, 6), (0, -5)]}])
        put("c14", lv, [p], refs[lv])


def c15():
    refs = {"low": "K2-3 허리·등 그림에서 시선은 정면(조정)",
            "medium": "K2-3 허리·등 스트레칭 그림(팔 벌리고 하늘 보며 가슴 내밀기)",
            "high": "K2-3 허리·등 그림, 더 젖힘(조정)"}
    for lv, torso, neck in zip(LEVELS, (182, 190, 196), (186, 205, 215)):
        p = pose(STANDING_SIDE, torso=torso, neck=neck, highlight=["chest"],
                 arms=both({"upper": 245, "upper_scale": 0.6, "fore": 245, "fore_scale": 0.6}))
        if lv != "low":
            p["arrows"] = [pelvis_arc(torso, 36)]
        put("c15", lv, [p], refs[lv])


def c16():
    refs = {"low": "K2-3 어깨·손목 그림에서 손등만 허리에 댐(조정)",
            "medium": "K2-3 어깨·손목 스트레칭 그림(반대 손으로 팔꿈치를 안쪽으로 당김)",
            "high": "K2-3 어깨·손목 그림, 끝 범위(조정)"}
    for lv, hx in zip(LEVELS, (54, 58, 61)):
        hand, hint = (hx, 60), (40, 48)
        p = pose(STANDING_FRONT, highlight=["upper_R"], arms={"R": {"hand": hand, "elbow_hint": hint, "behind": True}})
        if lv != "low":
            elbow, _ = ik(frame(p)["shoulders"]["R"], hand, UPPER, FORE, hint)
            p["arms"]["L"] = {"hand": add(elbow, (1, 1)), "elbow_hint": (66, 58)}
            p["arrows"] = [{"at": "elbow_R", "line": [(-4, -8), (5, -8)]}]
        put("c16", lv, [p], refs[lv])


# ── 팔 · 손목 ───────────────────────────────────────────────────────────────

def c17():
    refs = {"low": "K3 손목4 사진에서 손바닥만 세움(조정)",
            "medium": "K3 손목4 사진, N 성인 아래팔 fU0N9YdBFxI 0:12~0:33(반대 손으로 손가락을 몸쪽으로 당김)",
            "high": "N 성인 아래팔 fU0N9YdBFxI 0:12~0:33(팔꿈치를 펴고 끝까지)"}
    for lv, w in zip(LEVELS, (150, 175, 190)):
        p = pose(SEATED_SIDE, zoom=(72, 52, 1.7), highlight=["fore_R", "hand_R"],
                 arms={"R": {"upper": 90, "fore": 90, "wrist": w}},
                 arrows=[{"at": "wrist_R", "r": 11, "from": w - 28, "to": w + 2}])
        if lv != "low":
            f = frame(p)
            tip = add(add(add(f["shoulders"]["R"], vec(90, UPPER)), vec(90, 13.5)), vec(w, 7))
            p["arms"]["L"] = {"hand": add(tip, (1, 0)), "elbow_hint": (62, 70)}
        put("c17", lv, [p], refs[lv])


def c18():
    refs = {"low": "K3 손목1 사진, 작은 원(조정)", "medium": "K3 손목1 사진(깍지 끼고 손목 돌리기)",
            "high": "K1 ③ 사진(팔을 앞으로 편 채 크게)"}
    for lv, off, (rx, ry) in zip(LEVELS, (2, 3.5, 5), ((6, 5), (8, 6), (10, 7))):
        frames = []
        for k, (a0, a1) in ((-1, (200, 520)), (1, (20, 340))):
            c = (60 + k * off, 60 + k * off * 0.5)
            frames.append(pose(SEATED_FRONT, zoom=(60, 56, 1.7), highlight=["hand_R", "hand_L"],
                               arms={"R": {"hand": add(c, (-1.5, 0)), "elbow_hint": (42, 70), "glyph": "fist"},
                                     "L": {"hand": add(c, (1.5, 0)), "elbow_hint": (78, 70), "glyph": "fist"}},
                               arrows=[{"at": (60, 60), "rx": rx + 1, "ry": ry, "from": a0, "to": a1}]))
        put("c18", lv, frames, refs[lv])


def c19():
    refs = {"low": "K3 손목2 사진에서 팔꿈치를 낮춤(조정)", "medium": "K3 손목2 사진(손등 맞대고 팔꿈치를 같은 높이로)",
            "high": "K3 손목2 사진, 끝 범위(조정)"}
    for lv in LEVELS:
        hint_y = 70 if lv == "low" else 60
        p = pose(SEATED_FRONT, zoom=(60, 58, 1.7), highlight=["hand_R", "hand_L"],
                 arms={"R": {"hand": (58.3, 58), "wrist": 0, "elbow_hint": (40, hint_y)},
                       "L": {"hand": (61.7, 58), "wrist": 0, "elbow_hint": (80, hint_y)}})
        if lv != "low":
            p["arrows"] = [{"at": (44, 68), "line": [(0, 0), (7, 0)]}, {"at": (76, 68), "line": [(0, 0), (-7, 0)]}]
        put("c19", lv, [p], refs[lv])


def c20():
    refs = {"low": "K3 손목3 사진, 가볍게(조정)", "medium": "K3 손목3 사진(다섯 손가락을 쫙 폈다 구부림)",
            "high": "K1 ④ 사진(팔을 옆으로 편 채)"}
    for lv in LEVELS:
        frames = []
        for glyph in ("half" if lv == "low" else "open", "fist"):
            if lv == "high":
                arms = {"R": {"hand": (18, 47), "elbow_hint": (34, 52), "glyph": glyph},
                        "L": {"hand": (102, 47), "elbow_hint": (86, 52), "glyph": glyph}}
                zoom = (60, 52, 1.15)
            else:
                arms = {"R": {"hand": (44, 38), "elbow_hint": (38, 62), "glyph": glyph},
                        "L": {"hand": (76, 38), "elbow_hint": (82, 62), "glyph": glyph}}
                zoom = (60, 52, 1.6)
            frames.append(pose(SEATED_FRONT, zoom=zoom, arms=arms, highlight=["hand_R", "hand_L"]))
        put("c20", lv, frames, refs[lv])


# ── 몸통 ────────────────────────────────────────────────────────────────────

def c21():
    refs = {"low": "N 옆구리(의자) YncA0tqI5VA 0:28~0:44(한 손으로 의자를 짚고 한 팔만 들어 굽힘)",
            "medium": "K3 허리1 사진, K2-3 옆구리 스트레칭 그림(깍지 낀 두 팔을 올려 옆으로 굽힘)",
            "high": "K3 허리1 사진, 끝 범위(조정)"}
    for lv, torso in zip(LEVELS, (170, 165, 158)):
        p = pose(SEATED_FRONT, torso=torso, neck=torso - 6, highlight=["side_R"], arrows=[pelvis_arc(torso, 44)])
        N = frame(p)["N"]
        if lv == "low":
            p["arms"] = {"R": {"hand": add(N, vec(torso - 20, 30)), "elbow_hint": (40, 20)},
                         "L": {"hand": (79, 86), "elbow_hint": (86, 70)}}
        else:
            top = add(N, vec(torso - 15, 28))
            p["arms"] = {"R": {"hand": add(top, (-1, 0)), "elbow_hint": (44, 22)},
                         "L": {"hand": add(top, (1, 0)), "elbow_hint": (96, 36)}}
        put("c21", lv, [p], refs[lv])


def c22():
    refs = {"low": "K3 허리3 사진에서 손을 허리에 두고 조금만 돌림(조정)",
            "medium": "K3 허리3 사진, K2-3 허리 스트레칭(작업 중) 그림(양손을 앞뒤로 두고 비틂)",
            "high": "N 몸통 비틀기(의자) rsRM5ivIHCw 0:30~0:58(한 손으로 의자를 짚고 다른 손은 머리 뒤, 시선까지 뒤로)"}
    spec = {"low": (0.88, 14, 60), "medium": (0.75, 17, 75), "high": (0.62, 20, 95)}
    for lv in LEVELS:
        twist, rx, sweep = spec[lv]
        p = pose(SEATED_FRONT, twist=twist, highlight=["waist"],
                 arrows=[{"at": (60, 66), "rx": rx, "ry": 5, "from": 60, "to": 60 - 2 * sweep}])
        if lv == "low":
            p["arms"] = {"R": {"hand": (50, 72), "elbow_hint": (40, 62)}, "L": {"hand": (70, 72), "elbow_hint": (80, 62)}}
        elif lv == "medium":
            p["arms"] = {"R": {"hand": (38, 74), "elbow_hint": (36, 58), "behind": True},
                         "L": {"hand": (49, 85), "elbow_hint": (62, 72)}}
        else:
            p["arms"] = {"R": {"hand": (42, 84), "elbow_hint": (38, 64), "behind": True},
                         "L": {"hand": (66, 30), "elbow_hint": (82, 34), "behind": True}}
        put("c22", lv, [p], refs[lv])


def c23():
    refs = {"low": "K2-3 허리 스트레칭(작업 전) 그림에서 가슴만 듦(조정)",
            "medium": "K2-3 허리 스트레칭(작업 전) 그림(허리를 손으로 받치고 뒤로 젖힘)",
            "high": "K2-3 허리(작업 전) 그림, 끝 범위(조정)"}
    for lv, torso in zip(LEVELS, (186, 194, 202)):
        p = pose(STANDING_SIDE, torso=torso, neck=torso + 6, highlight=["waist"],
                 arms=both({"hand": (47, 58), "elbow_hint": (40, 44)}), arrows=[pelvis_arc(torso, 36)])
        put("c23", lv, [p], refs[lv])


def c24():
    refs = {"low": "K3 허리4 사진, 작은 원(조정)", "medium": "K3 허리4 사진, K2-3 허리 돌려주기 그림",
            "high": "K3 허리4 사진, 크게(조정)"}
    neck_base = (60, 29.5)
    for lv, s in zip(LEVELS, (2.5, 4.0, 6.0)):
        frames = []
        for k, (a0, a1) in ((-1, (270, 600)), (1, (90, 420))):
            P = (60 + k * s, 60)
            frames.append(pose(
                STANDING_FRONT, pelvis=P, torso=angle_of(sub(neck_base, P)), highlight=["waist"],
                legs={"R": {"ankle": (54.5, 109), "knee_hint": (48, 84), "foot": -90, "foot_len": 4},
                      "L": {"ankle": (65.5, 109), "knee_hint": (72, 84), "foot": 90, "foot_len": 4}},
                arms={"R": {"hand": (P[0] - 10, 62), "elbow_hint": (P[0] - 20, 50)},
                      "L": {"hand": (P[0] + 10, 62), "elbow_hint": (P[0] + 20, 50)}},
                arrows=[{"at": (60, 62), "rx": 12 + s, "ry": 4, "from": a0, "to": a1}]))
        put("c24", lv, frames, refs[lv])


def c25():
    refs = {"low": "N 몸 앞으로 굽히기(의자) wx2v-DU9kr8 0:40~0:52에서 반쯤 숙임(조정)",
            "medium": "N 몸 앞으로 굽히기(의자) wx2v-DU9kr8 0:40~0:52(상체를 허벅지 가까이까지 내림)",
            "high": "N 몸 앞으로 굽히기(의자) wx2v-DU9kr8 0:40~0:52, 손이 바닥을 향함(조정)"}
    spec = {"low": (150, (75, 79), (62, 70)), "medium": (125, (78, 96), (66, 82)), "high": (105, (82, 108), (74, 90))}
    for lv in LEVELS:
        torso, hand, hint = spec[lv]
        p = pose(SEATED_SIDE, torso=torso, neck=torso - 12, highlight=["waist", "upper_back"],
                 arms=both({"hand": hand, "elbow_hint": hint}), arrows=[pelvis_arc(torso)])
        put("c25", lv, [p], refs[lv])


def c26():
    refs = {"low": "K2-4 ⑥ 그림에서 의자 등받이(높은 곳)를 짚음(조정)",
            "medium": "K2-4 ⑥ 그림(의자를 짚고 등을 펴고 숙임)", "high": "K2-4 ⑥ 그림, 끝 범위(조정)"}
    spec = {"low": (125, (100, 61)), "medium": (100, (82, 85)), "high": (90, (85, 85))}
    for lv in LEVELS:
        torso, hand = spec[lv]
        p = pose(STANDING_SIDE, pelvis=(50, 59), torso=torso, neck=torso + (8 if lv == "high" else 0),
                 props=[{"kind": "chair", "x": 104, "floor": FLOOR, "facing": -1}],
                 highlight=["thigh_R", "waist"], arms=both({"hand": hand, "elbow_hint": (70, 40)}),
                 arrows=[pelvis_arc(torso, 34)])
        put("c26", lv, [p], refs[lv])


# ── 다리 ────────────────────────────────────────────────────────────────────

def c27():
    refs = {"low": "K3 다리1 사진에서 손을 허벅지에 두고 조금 숙임(조정)",
            "medium": "K3 다리1 사진(한 발 앞에 두고 무릎을 잡고 숙임)", "high": "K3 다리1 사진, 손을 발끝 쪽으로(조정)"}
    spec = {"low": (148, (62, 72)), "medium": (128, (66, 84)), "high": (112, (72, 102))}
    for lv in LEVELS:
        torso, hand = spec[lv]
        p = pose(STANDING_SIDE, pelvis=(52, 60), torso=torso, neck=torso - 10, highlight=["thigh_R"],
                 legs={"R": {"ankle": (70, 109), "knee_hint": (64, 84), "foot": 120},
                       "L": {"ankle": (44, 109), "knee_hint": (52, 84), "foot": 90}},
                 arms=both({"hand": hand, "elbow_hint": (64, 46)}), arrows=[pelvis_arc(torso, 34)])
        put("c27", lv, [p], refs[lv])


def c28():
    refs = {"low": "K2-4 ⑦ 그림, 손이 무릎에 닿을 만큼(조정)", "medium": "K2-4 ⑦ 그림, 손이 정강이에 닿을 만큼(조정)",
            "high": "K2-4 ⑦ 그림(다리를 교차하고 손이 바닥에 닿을 때까지)"}
    spec = {"low": (125, (62, 84)), "medium": (105, (64, 98)), "high": (88, (64, 110))}
    for lv in LEVELS:
        torso, hand = spec[lv]
        p = pose(STANDING_SIDE, torso=torso, neck=torso - 10, highlight=["thigh_R"],
                 legs={"R": {"ankle": (58, 109), "knee_hint": (54, 84), "foot": 90},
                       "L": {"ankle": (51, 109), "knee_hint": (56, 84), "foot": 90}},
                 arms=both({"hand": hand, "elbow_hint": (66, 50)}), arrows=[pelvis_arc(torso, 34)])
        put("c28", lv, [p], refs[lv])


def c29():
    refs = {"low": "K2-4 ⑧ 그림, 반쯤 숙임(조정)", "medium": "K2-4 ⑧ 그림(등 뒤 깍지 끼고 다리 뒤가 당길 때까지 숙임)",
            "high": "K2-4 ⑧ 그림, 깍지 낀 팔을 머리 쪽으로 더 넘김(조정)"}
    for lv, torso, raise_ in zip(LEVELS, (135, 108, 104), (20, 25, 75)):
        a = torso + 180 - raise_
        p = pose(STANDING_SIDE, torso=torso, neck=torso - 10, highlight=["thigh_R", "waist"],
                 arms=both({"upper": a, "fore": a}), arrows=[pelvis_arc(torso, 30)])
        put("c29", lv, [p], refs[lv])


def c30():
    refs = {"low": "N 엉덩이(의자) kpSbL_iyUBs 0:24~0:40(앉아서 발을 의자 위로 올리고 무릎을 당김)",
            "medium": "K3 다리2 사진(서서 무릎을 두 손으로 잡고 당김)", "high": "K3 다리2 사진, 끝 범위(조정)"}
    # low: seated, right foot up on the seat
    p = pose(SEATED_SIDE, torso=178, highlight=["glute"],
             legs={"R": {"ankle": (68, 83), "knee_hint": (66, 56), "foot": 90}})
    f = frame(p)
    knee, _ = ik(f["hips"]["R"], (68, 83), THIGH, SHIN, (66, 56))
    p["arms"] = both({"hand": add(knee, (1, 3)), "elbow_hint": (58, 72)})
    put("c30", "low", [p], refs["low"])
    for lv, thigh in (("medium", 125), ("high", 140)):
        p = pose(STANDING_SIDE, highlight=["glute"], legs={"R": {"thigh": thigh, "shin": 4, "foot": 90}})
        knee = add(frame(p)["hips"]["R"], vec(thigh, THIGH))
        p["arms"] = both({"hand": add(knee, (2, 3)), "elbow_hint": (60, 54)})
        p["arrows"] = [{"at": "knee_R", "line": [(10, 4), (4, -4)]}]
        put("c30", lv, [p], refs[lv])


def c31():
    refs = {"low": "N 대퇴사두근(의자) VeZl905pjww 0:32~0:47에서 발목을 잡아 조금 당김(조정)",
            "medium": "N 대퇴사두근(의자) VeZl905pjww 0:32~0:47(한 손으로 의자를 잡고 발을 엉덩이 쪽으로 당김)",
            "high": "K3 다리3 사진(의자 없이 반대 팔을 앞으로 뻗어 균형)"}
    chair = [{"kind": "chair", "x": 72, "floor": FLOOR, "facing": 1}]
    for lv, shin in zip(LEVELS, (205, 195, 185)):
        knee = add((55, 59), vec(-10, THIGH))
        ankle = add(knee, vec(shin, SHIN))
        far = {"upper": 95, "fore": 95} if lv == "high" else {"hand": (72, 61.5), "elbow_hint": (66, 50)}
        p = pose(STANDING_SIDE, neck=172, torso=175, props=[] if lv == "high" else chair,
                 legs={"R": {"thigh": -10, "shin": shin, "foot": 255}},
                 arms={"L": far, "R": {"hand": add(ankle, (0.5, 0.5)), "elbow_hint": (50, 46)}},
                 highlight=["thigh_R"], arrows=[{"at": "knee_R", "r": 27, "from": shin + 33, "to": shin + 11}])
        put("c31", lv, [p], refs[lv])


def c32():
    refs = {"low": "K3 다리4 사진, 다리를 조금만 뒤로(조정)", "medium": "K3 다리4 사진(벽을 짚고 다리를 뒤로 보내 종아리를 늘림)",
            "high": "K3 다리4 사진, 더 멀리(조정)"}
    for lv, back, P in zip(LEVELS, (38, 32, 26), ((54, 66), (53, 66), (51, 67))):
        p = pose(STANDING_SIDE, pelvis=P, torso=158, neck=160, highlight=["shin_R"],
                 props=[{"kind": "wall", "x": 98, "floor": FLOOR}],
                 legs={"R": {"ankle": (back, 109), "knee_hint": ((P[0] + back) / 2 - 3, 88), "foot": 90},
                       "L": {"ankle": (66, 109), "knee_hint": (76, 86), "foot": 90}},
                 arms=both({"hand": (96, 44), "elbow_hint": (80, 50)}))
        put("c32", lv, [p], refs[lv])


def c33():
    refs = {"low": "K2-3 종아리 그림에서 발끝만 조금 듦(조정)",
            "medium": "K2-3 종아리 스트레칭 그림(뒤꿈치를 대고 반대 무릎을 굽히며 발끝을 위로)",
            "high": "K2-3 종아리 그림, 상체를 조금 숙임(조정)"}
    for lv, foot, P, torso in zip(LEVELS, (122, 140, 146), ((54, 61), (54, 64), (54, 64)), (180, 180, 163)):
        p = pose(STANDING_SIDE, pelvis=P, torso=torso, highlight=["shin_R"],
                 legs={"R": {"ankle": (72, 109), "knee_hint": (64, 84), "foot": foot},
                       "L": {"ankle": (44, 109), "knee_hint": (56, 86), "foot": 90}},
                 arms=both({"hand": (P[0] + 4, P[1]), "elbow_hint": (P[0] - 6, P[1] - 12)}),
                 arrows=[{"at": "ankle_R", "r": 12, "from": foot - 32, "to": foot - 2}])
        put("c33", lv, [p], refs[lv])


def c34():
    refs = {"low": "K1 ⑧ 사진(발을 바닥에 둔 채 발끝을 몸쪽으로)",
            "medium": "N 비복근(의자) bWmGuFHik6A 0:33~0:51(의자를 잡고 다리를 들어 발끝을 당김)",
            "high": "N 비복근(의자) bWmGuFHik6A 0:33~0:51, 끝 범위(조정)"}
    for lv in LEVELS:
        if lv == "low":
            leg, foot = {"thigh": 83, "shin": 0, "foot": 140}, 140
            arms = SEATED_SIDE["arms"]
        else:
            foot = 172 if lv == "medium" else 186
            leg = {"thigh": 88, "shin": 88, "foot": foot}
            arms = both({"hand": (58, 84), "elbow_hint": (48, 70)})
        p = pose(SEATED_SIDE, legs={"R": leg}, arms=copy.deepcopy(arms), highlight=["shin_R"],
                 arrows=[{"at": "ankle_R", "r": 12, "from": foot - 32, "to": foot - 2}])
        put("c34", lv, [p], refs[lv])


def c35():
    refs = {"low": "N 발가락 폄근(의자) YRrAjY5OybY 0:27~0:40에서 발등을 가볍게 댐(조정)",
            "medium": "N 발가락 폄근(의자) YRrAjY5OybY 0:27~0:40(의자를 잡고 발등을 바닥에 대고 눌러 늘림)",
            "high": "N 발가락 폄근(의자) YRrAjY5OybY 0:27~0:40, 끝 범위(조정)"}
    for lv, ankle, foot in zip(LEVELS, ((47, 101), (45, 104), (43, 106)), (-35, -45, -60)):
        p = pose(STANDING_SIDE, props=[{"kind": "chair", "x": 76, "floor": FLOOR, "facing": 1}],
                 highlight=["foot_R", "shin_R"], legs={"R": {"ankle": ankle, "knee_hint": (62, 84), "foot": foot}},
                 arms=both({"hand": (76, 61.5), "elbow_hint": (68, 50)}))
        put("c35", lv, [p], refs[lv])


def c36():
    refs = {"low": "N 내전근(의자) kqDHbTQdAnI 0:38~0:50(앉아서 다리를 넓게 벌리고 어깨를 밀어 넣음)",
            "medium": "K2-3 어깨·허벅지 스트레칭 그림(다리를 넓게 벌리고 손을 무릎에 대고 비틂)",
            "high": "K2-3 어깨·허벅지 그림, 더 낮게(조정)"}
    rot = {"at": (60, 60), "rx": 16, "ry": 5, "from": 60, "to": -60}
    p = pose(SEATED_FRONT, torso=186, twist=0.8, highlight=["waist"],
             legs={"R": {"thigh": -45, "scale": 0.5, "shin": -8, "foot": -90, "foot_len": 4},
                   "L": {"thigh": 45, "scale": 0.5, "shin": 8, "foot": 90, "foot_len": 4}},
             arms={"R": {"hand": (46, 83), "elbow_hint": (36, 64)}, "L": {"hand": (74, 83), "elbow_hint": (84, 64)}},
             arrows=[rot])
    put("c36", "low", [p], refs["low"])
    for lv, py, torso, twist in (("medium", 70, 188, 0.75), ("high", 76, 192, 0.65)):
        legs = {"R": {"ankle": (40, 109), "knee_hint": (32, 88), "foot": -90, "foot_len": 5},
                "L": {"ankle": (80, 109), "knee_hint": (88, 88), "foot": 90, "foot_len": 5}}
        p = pose(STANDING_FRONT, pelvis=(60, py), torso=torso, torso_scale=0.88, twist=twist,
                 highlight=["waist"], legs=legs, arrows=[dict(rot, at=(60, py - 12))])
        f = frame(p)
        knees = {s: ik(f["hips"][s], legs[s]["ankle"], THIGH, SHIN, legs[s]["knee_hint"])[0] for s in "RL"}
        p["arms"] = {"R": {"hand": add(knees["R"], (2, -2)), "elbow_hint": (30, 60)},
                     "L": {"hand": add(knees["L"], (-2, -2)), "elbow_hint": (90, 60)}}
        put("c36", lv, [p], refs[lv])


def c37():
    refs = {"low": "K2-4 ⑨ 그림, 얕게(조정)", "medium": "K2-4 ⑨ 그림(팔을 앞으로 뻗고 무릎을 굽혔다 폄)",
            "high": "K2-4 ⑨ 그림, 깊게(조정)"}
    for lv, d in zip(LEVELS, (8, 14, 20)):
        arms = both({"upper": 90, "fore": 90})
        f1 = pose(STANDING_SIDE, arms=arms, highlight=["thigh_R"],
                  arrows=[{"at": "pelvis", "line": [(-12, -4), (-12, 7)]}])
        P = (55 - d * 0.45, 59 + d)
        legs = {s: {"ankle": (55, 109), "knee_hint": (72, 84), "foot": 90} for s in "RL"}
        f2 = pose(STANDING_SIDE, pelvis=P, torso=180 - d * 1.3, arms=copy.deepcopy(arms), legs=legs,
                  highlight=["thigh_R"], arrows=[{"at": "pelvis", "line": [(-12, 7), (-12, -4)]}])
        put("c37", lv, [f1, f2], refs[lv])


for build in (c01, c02, c03, c04, c05, c06, c07, c08, c09, c10, c11, c12, c13, c14, c15, c16, c17, c18,
              c19, c20, c21, c22, c23, c24, c25, c26, c27, c28, c29, c30, c31, c32, c33, c34, c35, c36, c37):
    build()
