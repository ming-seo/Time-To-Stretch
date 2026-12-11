"""Poses of the exercises taken out of the catalog (docs/design/stretch-catalog.md 부록 A).

Their main movement cannot be checked with a phone camera in front of a seated or
standing user, so they are kept here instead of in the app. Importing this module
adds them to poses.POSES; make.py does that with --excluded.
"""
import copy

from poses import FLOOR, LEVELS, SEATED_SIDE, STANDING_SIDE, both, pelvis_arc, pose, put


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


for build in (c25, c26, c32, c33, c34, c35):
    build()
