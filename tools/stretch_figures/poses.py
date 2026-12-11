"""Pose for every catalog image. Key = drawable name without the "stretch_"
prefix: <exercise id>_<level>_<frame>. "ref" records which source picture the
pose was read from (see docs/design/stretch-catalog.md §1 for source ids).
"""
from figure import add, vec

FLOOR = 112

# Seated, front view. The person's right (working side) is on the viewer's left.
SEATED_FRONT = {
    "view": "front",
    "floor": FLOOR,
    "pelvis": (60, 76),
    "torso": 180,
    "props": [{"kind": "chair_front", "x": 60, "floor": FLOOR}],
    "legs": {
        "R": {"thigh": -25, "scale": 0.45, "shin": -4, "foot": -90, "foot_len": 4},
        "L": {"thigh": 25, "scale": 0.45, "shin": 4, "foot": 90, "foot_len": 4},
    },
}
HANDS_ON_THIGHS = {
    "R": {"hand": (50, 85), "elbow_hint": (38, 66)},
    "L": {"hand": (70, 85), "elbow_hint": (82, 66)},
}
NECKBASE_SEATED_FRONT = (60, 46)


def c02(neck, hand_on_head):
    """C02 neck side pull: head tilts toward the right shoulder."""
    arms = dict(HANDS_ON_THIGHS)
    if hand_on_head:
        head = add(NECKBASE_SEATED_FRONT, vec(neck, 11))
        crown_far = add(head, vec(neck - 30, 8.5))
        arms["R"] = {"hand": crown_far, "elbow_hint": (36, 18)}
    return {**SEATED_FRONT, "neck": neck, "arms": arms, "highlight": ["neck"],
            "arrows": [{"at": "neckbase", "r": 24, "from": 176, "to": neck + 6}]}


POSES = {
    "c02_low_1": {**c02(200, False),
                  "ref": "K3 목1 사진에서 손을 뺀 자세(조정). 기울기 20°"},
    "c02_medium_1": {**c02(210, True),
                     "ref": "K3 목1 사진(손을 머리 위에 얹고 옆으로 당김). 기울기 30°"},
    "c02_high_1": {**c02(220, True),
                   "ref": "K3 목1 사진, 끝 범위(조정). 기울기 40°"},
    # Standing, side view, facing right. R = near side = the leg being pulled.
    "c31_medium_1": {
        "view": "side",
        "floor": FLOOR,
        "pelvis": (55, 59),
        "torso": 175,
        "neck": 172,
        "props": [{"kind": "chair", "x": 72, "floor": FLOOR, "facing": 1}],
        "legs": {
            "L": {"thigh": 0, "shin": 0, "foot": 90},
            "R": {"thigh": -10, "shin": 195, "foot": 255},
        },
        "arms": {
            "L": {"hand": (72, 61.5), "elbow_hint": (66, 50)},
            "R": {"hand": (45, 60), "elbow_hint": (50, 46)},
        },
        "highlight": ["thigh_R"],
        "arrows": [{"at": "knee_R", "r": 27, "from": 228, "to": 206}],
        "ref": "N 대퇴사두근(의자) VeZl905pjww — 한 손으로 의자를 잡고 발을 엉덩이 쪽으로 당기는 장면",
    },
}
