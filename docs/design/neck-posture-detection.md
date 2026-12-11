# 거북목(Text-Neck) 자세 측정 — 설계

> 갱신: 2026-12-11 · 현재 코드(`com.example.tts.neck`) 기준
> 대상: Time To Stretch 의 Sensing → Estimation 단계, **목 부담 `D_n`**
> 관련 문서: [개발 진행 기록](../../development_progress.md) (커밋별 이력, 기기 테스트 결과)

---

## 0. 한눈에 보기

스마트폰만으로 "고개를 숙이고 폰을 보는 시간"을 재서 목 부담 `D_n` 을 쌓는다. 측정은 세 부분으로 이뤄진다.

| 부분 | 하는 일 | 언제 | 절 |
| --- | --- | --- | --- |
| **모드 A** — 상시 측정 | 폰 기울기 → 1분 평균 기울기 CATA. 카메라 없음 | 백그라운드 서비스, 화면이 켜져 있는 동안 계속 | §3 |
| **모드 C** — 카메라 측정 | 전면 카메라로 얼굴만 보고 **머리 숙임 각도 θ_C** 계산 (사용자별 얼굴 3D 모델 + PnP) | 서비스가 2분마다 3초씩 (버스트) | §4 |
| **보정 `g()`** — 둘을 잇는 식 | 사용자별 `θ_C ≈ a·θ_phone + b`. 카메라 없이도 CATA 를 머리 각도로 바꿈 | 버스트가 성공할 때마다, 또는 "폰-머리 각도 보정 등록" 으로 한 번에 학습 | §5 |

판정 흐름(1분마다): CATA 계산 → 그 1분의 머리 각도를 고름(버스트 값 → `g(CATA)` + 최근 버스트 잔차 → `g(CATA)` → 없으면 CATA 만) → 숙임(≥ 15°)이면 Hansraj 하중 가중치만큼 `D_n` 증가 (§6).

사용자가 미리 할 일(수집 화면, §7): ① **머리 각도 인식 등록**(모드 C 얼굴 모델, 9자세) → ② **폰-머리 각도 보정 등록**(`g()`, 10단계). ①이 없으면 카메라 측정이 모두 실패하고 판정은 CATA ≥ 56° 기본값으로 돌아간다.

> **모드 B**(Watanabe 방식, 전면 카메라에 양 어깨가 보여야 함)는 초기에 구현했다가 2026-11-22 에 서비스와 수집 화면에서 모두 뺐다. 기록은 §10.

---

## 1. 지표와 가정

### 1.1 각도 정의

| 기호 | 뜻 | 0° 기준과 부호 |
| --- | --- | --- |
| **θ_phone** | 폰 기울기. `atan2(g_z, √(g_x²+g_y²))` (`TYPE_GRAVITY`) | 화면 수직 0°, 화면이 위로 평평 +90°, 화면이 아래를 향하면 음수. 세로·가로 무관 |
| **CATA** | 1분 사이클의 평균 θ_phone (SmartPose 의 Calculated Average Tilt Angle) | θ_phone 과 같음 |
| **θ_C** | 몸통(수직 가정) 대비 **머리 숙임 각도** (모드 C 출력) | 정면 캘리브레이션 자세 0°, 숙이면 + |
| θ_neck | 귀(이주)–어깨(견봉) 선과 수직선 사이 각 (Watanabe 정의, 모드 B 출력) | 현재 사용하지 않음 (§10) |

θ_C 는 머리 전체의 기울기라서 고개 끄덕임과 목 아래쪽 굴곡을 구분하지 않는다. 숙임 여부·정도를 대략 판정하는 목적이라 목 각도로 변환하지 않고 그대로 쓴다.

### 1.2 숙임 기준과 하중
- 숙임 기준: **머리 각도 ≥ 15°** (Namwongsa 등: 0–15° 권장 범위, Watanabe 재인용). 원 논문은 직접 확인하지 못했고, 다른 논문([PMC9030495](https://pmc.ncbi.nlm.nih.gov/articles/PMC9030495))도 Namwongsa 를 인용해 0–15° 에서 경추 기립근·상부 승모근 활성이 낮다고 적는다.
- 하중 가중치 `w(θ)`: Hansraj(2014) 머리 하중 15°→12 kg, 30°→18, 45°→22, 60°→27 을 선형 보간해 15° 값으로 나눈다 → 15° 1.0, 30° 1.5, 45° 1.83, 60° 2.25. 15° 미만은 1.0, 60° 초과는 2.25 로 고정.
  - Hansraj 는 유한요소 모델로 각도별 하중을 계산했을 뿐 "몇 도부터 숙임"이라는 기준은 내지 않았다. 여기서는 **각도별 가산 비율**에만 쓴다. 실측 검증은 없다.
- 머리 각도가 없을 때(보정 전): SmartPose 비정상 범위 하한 **CATA ≥ 56°** 하나로 숙임을 판정하고 가중치는 1.

숙임 기준각의 다른 근거 (현재는 15° 유지, 파일럿 후 재검토):

| 출처 | 내용 |
| --- | --- |
| ISO 11226:2000 / EN 1005-4 | 목 굴곡 0–25° 는 장시간 유지 가능한 중립 범위 ([2차 출처](https://occup-med.biomedcentral.com/articles/10.1186/s12995-020-00286-9/tables/2)) |
| RULA (McAtamney & Corlett 1993) | 목 점수 구간 0–10°, 10–20°, 20° 초과 |
| 스마트폰 머리 각도 0–40° 실험 (Ergonomics 2024, 30명, [PubMed 37824717](https://pubmed.ncbi.nlm.nih.gov/37824717/)) | 20° 초과에서 불편감이 크게 증가 |

### 1.3 가정과 범위 밖

| 구분 | 내용 |
| --- | --- |
| **가정 A1** | 몸통이 대략 수직(서기·앉기)이다. SmartPose·Watanabe 도 같은 전제. 몸통 각도 추정은 후속 과제(§11) |
| A1 위반 감지 | 바로 누움·옆으로 누움은 폰 기울기와 화면 방향으로 감지해 판정에서 빼고 로그만 남긴다(§3.3). 엎드림은 앉아서 숙인 자세와 폰 기울기가 겹쳐 보류. 기대어 누움은 바른 자세와 구분할 수 없음 |
| 범위 밖 | 몸통 기울기 연속 추정, 머리 전방 이동(CVA), 폰이 눈높이보다 높은 경우, 목 신전(위로 젖힘), 앱 화면이 꺼진 상태의 카메라 측정 |

---

## 2. 전체 구조

```
NeckSensingService (포그라운드 서비스, type=health, 화면 켜짐 + 잠금 해제 동안만 센서 수신)
│
├─ 모드 A: 중력·선형가속도 ─► PostureWindowAggregator (5초 윈도우 / 60초 사이클) ─► CycleResult(CATA)
│                                   │ 유효 + TRUNK_UPRIGHT 윈도우, 2분 간격
│                                   ▼
├─ 모드 C: NeckCameraSampler (전면 카메라 3초 버스트, ML Kit Face → FacePoseSolver(PnP, FaceModel)) ─► FaceSample(θ_phone, θ_C)
│                                   │ 성공하면
│                                   ▼
├─ 보정:   NeckMapping g() ◄── 쌍 추가 (SharedPreferences 에 누적)
│
└─ 매 사이클: NeckEstimator (머리 각도 선택) ─► NeckDebtCalculator (상태 판정, D_n) ─► Stretch.onNeckDebt (D_n, D_s 각자 임계치 → 알림)
                                   │
                                   └─► NeckCsvLogger (windows / cycles / samples_c CSV)

NeckCollectActivity (자세 데이터 수집 화면, 포그라운드 카메라 미리보기)
  ├─ 머리 각도 인식 등록: ModeCCalibration (9자세) ─► FaceModelCalibrator (3D 복원) ─► FaceModel 저장
  ├─ 폰-머리 각도 보정 등록: GCalibration (10단계) ─► NeckMapping 새로 저장
  └─ 기록: FrameCsvRecorder (프레임마다 랜드마크·θ_C)
```

| 파일 | 역할 | 순수 로직(JVM 테스트) |
| --- | --- | --- |
| `NeckSensingService` | 서비스 본체: 센서, 화면 게이트, 제외 사유, 버스트 시작, 사이클 처리 | |
| `TiltCalculator` | θ_phone, 화면 내용 roll | ✅ |
| `PostureWindowAggregator` | 5초 윈도우·60초 사이클 집계, 윈도우 자세 | ✅ |
| `NeckCameraSampler` | 서비스 안의 모드 C 버스트 | |
| `ModeBFeatures` (`FaceFeatures`) | ML Kit 얼굴 결과 → 랜드마크 좌표 (이름은 모드 B 시절 그대로) | |
| `ModeCGeometry`, `FacePoseSolver`, `FaceModel`, `CameraIntrinsics` | 모드 C 좌표·각도, PnP, 얼굴 모델, 초점 거리 | ✅ (`CameraIntrinsics` 제외) |
| `ModeCCalibration` | 머리 각도 인식 등록 9단계 진행 | ✅ |
| `GCalibration` | 폰-머리 각도 보정 등록 10단계 진행 | ✅ |
| `NeckMapping` | `g()` (누적 합으로 최소제곱) | ✅ |
| `NeckEstimator` | 사이클의 머리 각도 선택 | ✅ |
| `NeckDebtCalculator` | 사이클 상태 판정, `D_n` 갱신, 하중 가중치 | ✅ |
| `NeckCsvLogger`, `FrameCsvRecorder` | CSV 로그 | |
| `NeckActivity`, `NeckLiveState` | 목 각도 디버그 화면과 그 표시값 | |
| `NeckCollectActivity`, `KeypointOverlayView` | 자세 데이터 수집 화면 | |

---

## 3. 모드 A — 상시 측정 (SmartPose 기반)

SmartPose(2013)의 5초 모니터링 / 60초 사이클 구조를 따른다. SmartPose 는 얼굴 검출로 "사용 중"을 판정했지만 백그라운드에서는 카메라를 계속 쓸 수 없어서 화면 상태로 대신한다.

### 3.1 센서
- `TYPE_GRAVITY` 로 θ_phone (없으면 가속도계에 저역통과 필터).
- `TYPE_LINEAR_ACCELERATION` 크기로 흔들림(거치대·책상 판별).
- Android 9+ 에서는 백그라운드 앱이 센서를 계속 받을 수 없어서 포그라운드 서비스(type `health`)로 돈다. 홈 화면의 백그라운드 측정 스위치로 켜고 끈다.

### 3.2 5초 윈도우
- `screenInUse`: 윈도우 내내 화면 켜짐 && 잠금 해제.
- `excluded`: 통화 중이거나 근접 센서가 가려짐(사유 기록).
- `static`: 선형가속도 크기의 5초 최대값 < `T_static`(0.15 m/s²) → 거치대·책상 위.
- **유효 윈도우** = 사용 중 && 제외 아님 && 정지 아님. 유효 윈도우만 아래 자세 판정과 CATA 에 쓴다.

### 3.3 윈도우 자세 (누움 감지)
화면 내용 roll = 화면 평면의 중력 성분 (g_x, g_y) 를 화면 회전(`Display.rotation` × 90°)만큼 되돌린 뒤 5초 벡터 평균의 `atan2(x, y)`. 0° = 내용이 중력 기준으로 똑바름, ±90° = 옆으로 누움. 회전 잠금·자동 회전·가로 영상 모두 같은 기준이 된다. 얼굴 roll 은 쓰지 않는다(옆으로 누운 사용자는 폰을 얼굴에 맞춰 들어서 영상 속 얼굴 roll ≈ 0°).

| 조건 | 윈도우 자세 |
| --- | --- |
| θ 평균 < −15° (화면이 아래를 향함) | `SUPINE` (바로 누움) |
| \|θ 평균\| ≤ 60° && \|화면 내용 roll\| ∈ [60°, 120°] | `SIDE_LYING` (옆으로 누움) |
| 그 외 | `TRUNK_UPRIGHT` |

CATA 는 `TRUNK_UPRIGHT` 윈도우로만 계산한다. 카메라 버스트도 `TRUNK_UPRIGHT` 윈도우 직후에만 시작해 `g()` 에 누운 자세가 섞이지 않게 한다.

### 3.4 60초 사이클
12개 윈도우를 묶어 CATA 와 상태를 낸다. 상태 판정은 §6.

---

## 4. 모드 C — 얼굴만으로 머리 숙임 각도

### 4.1 왜 이 방법인가
- 모드 B 는 전면 카메라에 양 어깨가 보여야 해서 폰을 가까이 들면 측정이 안 된다. 모드 C 는 얼굴 랜드마크만 쓴다.
- 검토한 방법:

| 안 | 방법 | 거리·원근 | 결과 |
| --- | --- | --- | --- |
| 비율 보간 | 코–눈/코–입 비율을 기준 자세 사이에서 보간 | 캘리브레이션 거리에 묶임 | 오프라인 비교용 |
| **개인 3D 모델 + PnP** | 9자세에서 사용자 얼굴의 3D 랜드마크 배치를 복원하고, 프레임마다 원근 투영으로 회전·위치를 함께 풂 | 거리와 근거리 원근 왜곡을 직접 반영 | **채택** |
| 개인 회귀 | 랜드마크 → 각도 회귀 | 캘리브레이션 거리만 | 미사용 |
| ML Kit pitch + 개인 선형 보정 | `headEulerAngleX` 를 9자세 라벨로 보정 | ML Kit 에 맡김 | 오프라인 비교용 |

- 근거: 30 cm 셀카에서 코 밑 폭이 약 30% 넓게 보일 만큼 근거리 원근 왜곡이 커서, 비율은 각도뿐 아니라 거리에 따라서도 변한다. 딥러닝 head pose 모델(6DRepNet 등)은 S9 연산량(약 6–7 fps)과 사용자 맞춤 불가 때문에 제외했다. S9 측정에서 ML Kit pitch 는 ±45° 자세를 18–29° 정도로 과소평가했다.
- 전면 카메라 + 중력 센서 결합 구조는 Visage(MobiCASE 2012)와 같은 계열이다.

### 4.2 좌표와 각도
- **카메라 좌표**: x 영상 오른쪽, y 아래, z 카메라 앞. 투영 `u = f·X/Z + c_x`, `v = f·Y/Z + c_y`, 주점 = 영상 중심. ML Kit 좌표는 회전 보정된 **비반전** 분석 영상(640×480) 기준이다(S9 확인). 기기 좌표(x 오른쪽, y 위, z 화면 밖)와의 관계: `cam = P·dev`, `P = diag(−1, −1, 1)`.
- **머리 좌표**: 등록 정면 단계의 카메라 좌표. 랜드마크 위치 `X_k` (cm, 눈 사이 6.3 cm 로 크기 고정). 측정 때 `X_cam = R·X_k + t`.
- **카메라 대비 얼굴 각도**: 얼굴 정면 방향 `f = R·(0, 0, −1)`.
  - `pitch_C = atan2(−f_y, −f_z)` — 얼굴이 카메라보다 위를 보면 + (ML Kit 와 같은 부호).
  - `yaw_C = atan2(f_x, −f_z)` — 폰이 사용자 왼쪽에 있으면 −.
- **머리 숙임 θ_C**: 위쪽(중력 반대) 단위벡터를 머리 좌표로 옮긴 `u = Rᵀ·P·ĝ_dev` 에서 `α = atan2(u_z, −u_y)`, `θ_C = α − α_ref` (`α_ref`: 정면 단계의 α, 이때 머리가 수직이라고 가정). 폰 roll·yaw 가 0 이면 `θ_C = θ_phone − pitch_C` 와 같다.
- **초점 거리 f**: Camera2 `LENS_INTRINSIC_CALIBRATION` 의 fx, 없으면 `초점거리(mm) / 센서 물리 폭(mm) × 픽셀 배열 폭` 을 분석 영상 크기로 환산(중앙 크롭 가정). S9 전면 카메라 ID 1 에서 약 580 px.
- ML Kit 랜드마크 8개: 두 눈, 코 밑, 입 좌·우·아래, 볼 좌·우.

### 4.3 머리 각도 인식 등록 (얼굴 모델 캘리브레이션)
수집 화면의 **"머리 각도 인식 등록"** 버튼. `ModeCCalibration`.
1. 뒤통수를 벽에 붙이고 정면을 본 채 **머리를 고정**한다.
2. 9단계: 정면 → 위 22.5° → 위 45° → 아래 22.5° → 아래 45° → 왼쪽 22.5° → 왼쪽 45° → 오른쪽 22.5° → 오른쪽 45°. 폰을 그 위치에서 얼굴을 향하게 든다.
3. **라벨**: 정면 단계의 기기 회전 `M_0` 대비 각 단계의 기기 회전 `M_v` (`TYPE_GAME_ROTATION_VECTOR`) → 머리→카메라 회전 `R_v = P·M_vᵀ·M_0·P`. 머리가 고정돼 있으므로 폰 회전량이 곧 카메라 대비 얼굴 각도다.
4. **프레임 조건**: 정면은 `|θ_phone| ≤ 5°`, 나머지는 라벨 pitch·yaw 가 목표 ±5°. 얼굴 영역 중심이 영상 중앙 ±15%. 랜드마크 8개 모두 검출.
5. 조건을 만족한 첫 프레임부터 2초 동안 모아 5프레임 이상이면 랜드마크별 좌표 중앙값과 평균 회전을 저장하고 다음 단계로. 모자라면 그 단계를 다시 기다린다.

### 4.4 3D 복원 (9단계 후)
- 미지수: 랜드마크 3D 위치 `X_k` (8×3), 단계별 위치 `t_v` (9×3). 회전 `R_v` 는 센서 값으로 고정.
- 목적함수: 재투영 오차 제곱합 + 평균 얼굴 모델 대비 약한 사전항(1 px/cm). Levenberg–Marquardt(수치 미분). 초기값은 평균 얼굴 모델, `t_v` 는 눈 사이 픽셀 거리로 구한 거리.
- 복원 후 눈 사이 거리를 6.3 cm 로 맞춘다(거리 환산용, 각도에는 영향 없음).
- **단계별** 재투영 RMS 의 최대값이 5 px 를 넘으면 실패(머리가 움직였거나 검출 오류) → 다시 측정 안내. 전체 RMS 로 보면 한 단계만 틀어진 경우가 묻힌다(합성 데이터: 한 단계 라벨 15° 오차 → 전체 2.1 px, 그 단계 5.7 px).
- 성공하면 모델과 `α_ref` 를 SharedPreferences 에 저장하고 `calib_c_<시각>.csv`, `calib_c_<시각>_model.csv` 를 남긴다.

### 4.5 프레임마다의 계산
- 코와 두 눈을 포함해 랜드마크 6개 이상이면 PnP(회전 3 + 위치 3, LM, 직전 프레임 해를 초기값, 오차가 3 px 를 넘으면 기본 초기값들로 다시 풂)로 `R, t` 를 구한다.
- 출력: `pitch_C`, `yaw_C`, `c_dist_cm`(카메라–눈 중점 거리), 재투영 RMS, `θ_C`. 프레임 단위 평활화는 하지 않는다.
- 재투영 RMS > 5 px 인 프레임은 버린다(등록 실패 기준과 같은 값).

### 4.6 서비스 버스트 (`NeckCameraSampler`)
- 시작 조건: 방금 닫힌 윈도우가 유효 && `TRUNK_UPRIGHT`, 직전 시도 후 2분 경과, 수집 화면이 열려 있지 않음.
- 전면 카메라를 미리보기 없이 3초 열고 약 5 fps 로 §4.5 를 돌린다. 서비스는 프레임마다 최신 중력 벡터를 넘긴다.
- 유효 프레임 5개 이상이면 성공: θ_phone·θ_C 등은 유효 프레임 중앙값. 성공하면 `g()` 에 쌍을 더하고 `NeckEstimator` 에 알린다(§5).
- 시작 전 실패 사유: `no_permission`, `no_face_model`(등록 전), `no_focal`.

### 4.7 한계
- 머리 숙임 ≠ 목 각도. 몸통 수직 가정(A1)에 의존한다(기대 앉기·상체 숙임에서 오차).
- ML Kit 랜드마크는 8개뿐이고, 고개를 크게 돌리면 가려진 쪽 점이 부정확할 수 있다.
- 등록 중 머리가 움직이면 복원이 틀어진다(단계별 재투영 오차로 일부 감지).
- 분석 영상이 좌우 반전되지 않았다는 가정(CameraX `ImageAnalysis`)에 의존한다. 다른 기기에서 틀리면 좌우 단계의 재투영 오차가 커져 복원 실패로 드러난다.
- `α_ref` 는 등록 정면 단계에서 머리가 수직이라는 가정이다.

---

## 5. 폰-머리 각도 보정 `g()`

### 5.1 목적과 모델
카메라 버스트는 2분에 3초뿐이라 대부분의 시간에는 폰 기울기만 있다. 사용자별 `g()` 로 CATA 를 머리 각도로 바꿔 그 공백을 메운다.
- 모델: 단순 선형 회귀 `θ_C ≈ a·θ_phone + b` (SmartPose 도 선형 회귀). `NeckMapping` 이 쌍의 누적 합만 저장하고 최소제곱으로 푼다.
- 준비 조건: 쌍 10개 이상 && θ_phone 범위 20° 이상. 그 전에는 `g()` 를 쓰지 않는다.
- 잔차 표준편차를 불확실성으로 함께 계산해 로그(`g_sigma_deg`)에 남긴다.
- 한계: 같은 폰 기울기에서도 머리 각도는 달라질 수 있다(폰 각도 ≠ 머리 각도). `g()` 는 "이 사용자의 평균적인 관계"일 뿐이다.

### 5.2 쌍이 쌓이는 두 경로
1. **서비스 버스트**: 성공할 때마다 (θ_phone, θ_C) 한 쌍을 더한다.
2. **폰-머리 각도 보정 등록**(§5.3): 기존 `g()` 를 지우고 10쌍으로 새로 채운다. 이후 버스트 쌍이 계속 더해진다.

서비스는 사이클 판정과 쌍 추가 때마다 `g()` 를 SharedPreferences 에서 다시 읽는다(등록 결과를 메모리 값으로 덮어쓰지 않도록). 모드 B 시절에 쌓인 `g()` 는 모드 C 로 처음 실행될 때 한 번 지운다(`g_source = C`).

### 5.3 폰-머리 각도 보정 등록
수집 화면의 **"폰-머리 각도 보정 등록"** 버튼. `GCalibration`. 머리 각도 인식 등록(§4.3)이 먼저 있어야 한다.
- 목적: 버스트만으로는 준비 조건까지 오래 걸리고, 기울기 범위가 그날 사용에 좌우된다. 폰 기울기를 정해 두고 그때 사용자가 **자연스럽게** 화면을 보는 θ_C 를 모은다.
- 자세: 바로 앉은 자세(A1).
- 단계: 목표 폰 기울기 10° → 25° → 40° → 55° → 70° 를 2회(10단계). 2회째 앞에서 폰을 내려놓았다가 다시 들게 한다. 70° 보다 크면 얼굴이 화면 밖으로 나가기 쉬워 넣지 않았다.
- 안내: 폰 기울기와 목표만 보여 준다. 얼굴·목 각도는 안내하지 않고, 화면에 짧은 글을 띄워 그냥 읽게 한다.
- 프레임 조건: `|θ_phone − 목표| ≤ 5°` 이고 θ_C 가 있음(재투영 RMS ≤ 5 px). 첫 유효 프레임부터 3초 동안 모아 5개 이상이면 (θ_phone 중앙값, θ_C 중앙값) 한 쌍. 모자라면 그 창을 버리고 다시 모은다.
- 실패 안내: 10초 안에 쌍을 못 만들면, 기울기가 목표 안에 있던 프레임의 탈락 사유(얼굴 없음 / 재투영 오차 초과)를 보여 주고 같은 단계를 계속한다.
- 완료: 새 `g()` 저장, `calib_g_<시각>.csv` 에 단계별 `round, target_tilt_deg, phone_tilt_deg, theta_c_deg, frames` 와 `slope, intercept, residual_std` 기록.

### 5.4 사이클의 머리 각도 고르기 (`NeckEstimator`)
`g()` 만 쓰면 같은 기울기에는 늘 같은 각도가 나온다. 버스트 측정값이 있으면 그것을 우선한다.

| 순서 | 조건 | 쓰는 값 | `neck_src` |
| --- | --- | --- | --- |
| 1 | 이 사이클 안에 성공한 버스트가 있음 | 버스트의 θ_C | `SAMPLE` |
| 2 | `g()` 준비됨 && 직전 버스트가 2분 이내 && 그때 θ_phone 과 CATA 차이 ≤ 10° | `g(CATA)` + 그 버스트의 잔차(θ_C − `g(θ_phone)`) | `RESIDUAL` |
| 3 | `g()` 준비됨 | `g(CATA)` | `G` |
| 4 | 그 외 | 없음 → CATA ≥ 56° 기본 판정 | (빈 값) |

잔차는 현재 `g()` 기준으로 다시 계산해서 `g()` 가 갱신돼도 일관된다.

---

## 6. 사이클 판정과 `D_n`

| 순서 | 조건 | 상태 | `D_n` |
| --- | --- | --- | --- |
| 1 | 유효 윈도우 < 6, 정지 윈도우를 더하면 6 이상 | `STATIC_DEVICE` (거치대·책상) | 변화 없음 |
| 2 | 유효 윈도우 < 6 | `NOT_IN_USE` | −0.5 (최소 0) |
| 3 | `SUPINE` + `SIDE_LYING` 윈도우 ≥ 유효 윈도우의 절반 | 더 많은 쪽 `SUPINE_LIKE` / `SIDE_LYING_LIKE` (같으면 `SUPINE_LIKE`) | 변화 없음 (A1 위반, 로그만) |
| 4 | 머리 각도(§5.4) 있음, ≥ 15° | `BENT` | + `w(머리 각도)` (§1.2) |
| 5 | 머리 각도 없음, CATA ≥ 56° | `BENT` | +1 |
| 6 | 그 외 | `UPRIGHT` | −0.25 (최소 0) |

- `D_n` 은 SharedPreferences 에 저장해 서비스를 껐다 켜도 이어진다. 홈 화면의 초기화 버튼으로 0 으로 되돌린다(얼굴 모델과 `g()` 는 유지).
- 매 사이클 `Stretch.onNeckDebt` 가 `D_n` 과 좌식 부담 `D_s` 를 **각자 임계치로 따로** 판정한다. 합산하지 않는다.
  - `D_n ≥ 20` 이면 목 스트레칭 알림, `D_s ≥ 30` 이면 좌식(일어나 걷기) 알림을 보낸다.
  - 알림 ID와 30분 쿨다운은 종류별로 따로라서, 목 알림이 좌식 알림을 막지 않는다.
- 임계치 근거:
  - `D_n` 20: 15° 숙임 1분이 +1 이므로 "15° 기준 숙임 20분"에 해당한다(45° 면 약 11분, 60° 면 약 9분). Kim & Koo(2016, J Phys Ther Sci 28:1669, [PMC4932032](https://pmc.ncbi.nlm.nih.gov/articles/PMC4932032))에서 스마트폰 사용 10분은 피로·통증 변화가 유의하지 않았고 20·30분에서 증가했다. McLean 등(2001, Appl Ergon)에서는 20분 간격 마이크로브레이크가 불편감 감소에 가장 효과적이었다.
  - `D_s` 30: STILL 1분이 +1 이므로 "앉은 지 30분"에 해당한다. Dempsey 등(2016, Diabetes Care, [PubMed 27208318](https://pubmed.ncbi.nlm.nih.gov/27208318/))에서 30분마다 3분 가벼운 걷기로 식후 혈당·인슐린 반응이 줄었다. 참고로 Dunstan 등(2012, Diabetes Care 35:976)은 20분마다 2분 걷기를 썼다.
- 증감값(UPRIGHT −0.25, NOT_IN_USE −0.5, `D_s` 이동 중 −2/분)은 직접 근거를 찾지 못했다. 파일럿으로 정한다.

---

## 7. 화면

| 화면 | 내용 |
| --- | --- |
| 홈 | 백그라운드 측정 스위치(서비스 켜기/끄기), `D` 초기화, 목 각도 디버그·수집 화면 진입 |
| 목 각도 디버그 (`NeckActivity`) | 현재 폰 기울기, 버스트 프레임마다의 θ_C, 마지막 사이클 상태와 그 사이클의 버스트 성공 여부, 판정에 쓴 머리 각도와 출처, `D_n` |
| 자세 데이터 수집 (`NeckCollectActivity`) | 전면 카메라 미리보기 + 랜드마크 8개·얼굴 중심 오버레이, 얼굴 pitch/yaw/roll, 모드 C 결과(pitch_C, yaw_C, 거리, 재투영 오차, θ_C), 등록 버튼 2개, 프레임 기록 |

수집 화면이 열려 있는 동안 서비스는 버스트를 시작하지 않는다(카메라 충돌 방지).

**등록 두 가지 비교**

| | 머리 각도 인식 등록 | 폰-머리 각도 보정 등록 |
| --- | --- | --- |
| 만드는 것 | 얼굴 3D 모델 + `α_ref` (`FaceModel`) | `g()` (`NeckMapping`) |
| 자세 | 뒤통수를 벽에 붙이고 머리 고정, 폰만 움직임 | 바로 앉아 평소처럼 화면을 읽음 |
| 단계 | 9자세(정면, 상하좌우 22.5°/45°), 단계당 2초 | 폰 기울기 10/25/40/55/70° × 2회, 단계당 3초 |
| 선행 조건 | 회전 벡터 센서, 초점 거리 | 머리 각도 인식 등록 |
| 없으면 | 버스트가 모두 `no_face_model` 로 실패 | 버스트가 10쌍·20° 범위를 채울 때까지 `g()` 없음 |
| 로그 | `calib_c_*.csv`, `calib_c_*_model.csv` | `calib_g_*.csv` |

---

## 8. 파라미터

| 이름 | 값 | 근거 | 상태 |
| --- | --- | --- | --- |
| 윈도우 / 사이클 | 5 s / 60 s | SmartPose | 고정 |
| 최소 유효 윈도우 | 6 / 12 | 30초 이상 사용 | 초기값 |
| `T_static` (5초 선형가속도 최대) | 0.15 m/s² | S9 로그: 책상 ≤ 0.14, 손에 들고 정지는 대부분 ≥ 0.15. 0.3 에서는 손에 든 정지 구간이 `STATIC_DEVICE` 로 판정됨 | 다른 기기 확인 필요 |
| 바로 누움 | θ < −15° | 0° 부근은 눈높이 바른 자세와 겹침 | 로그로 조정 |
| 옆으로 누움 | \|θ\| ≤ 60°, \|화면 내용 roll\| 60–120° | 폰이 평평하면 roll 불안정 | 로그로 조정 |
| 누운 사이클 비율 | 유효 윈도우의 ≥ 1/2 | 다수결 | 로그로 조정 |
| 숙임 기준 | 머리 각도 15° / (없으면) CATA 56° | §1.2 (대안 20°·25° 근거도 §1.2) | 파일럿 |
| `D_n` 증감 | BENT +w(θ) 또는 +1, UPRIGHT −0.25, NOT_IN_USE −0.5 | w(θ) 는 Hansraj 2014, 감소값은 직접 근거 없음 | 파일럿 |
| `D_n` 알림 임계치 | 20 | Kim & Koo 2016, McLean 2001 (§6) | 문헌 |
| `D_s` 알림 임계치 | 30 | Dempsey 2016 (§6) | 문헌 |
| 알림 쿨다운 | 30분, 종류별 따로 | | 초기값 |
| 버스트 | 2분 간격, 3초, 약 5 fps, 유효 프레임 ≥ 5 | 배터리·카메라 표시등 부담 | 초기값 |
| 재투영 RMS 한도 | 5 px (등록 단계별 최대, 측정 프레임) | | 초기값 |
| PnP 최소 랜드마크 | 6 (코·두 눈 포함) | | |
| 머리 각도 인식 등록 | 목표 ±5°, 얼굴 중앙 ±15%, 2 s, 5프레임 | | |
| 사전항 가중치 / 눈 사이 거리 | 1 px/cm / 6.3 cm | | |
| 폰-머리 각도 보정 등록 | 목표 ±5°, 3 s, 5프레임, 10 s 실패 안내 | | |
| `g()` 준비 | 10쌍, θ_phone 범위 20° | | |
| 잔차 보정 유지 | 2분, 기울기 차 ≤ 10° | | |

---

## 9. 권한과 로그

**권한**: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`(서비스), `ACTIVITY_RECOGNITION`(health 타입 요건), `POST_NOTIFICATIONS`(API 33+ 상시 알림), `CAMERA`(버스트, 수집 화면). 의존성: CameraX, ML Kit Face Detection.

**로그** (`Android/data/com.example.tts/files/neck_logs/`, `adb pull` 로 가져옴)

| 파일 | 단위 | 열 |
| --- | --- | --- |
| `windows_yyyy-MM-dd.csv` | 5초 윈도우 | `start_ms, end_ms, screen_in_use, excluded, tilt_n, tilt_mean_deg, tilt_std_deg, linacc_n, linacc_mean, linacc_max, static_device, exclude_reason, content_roll_deg, display_rotation_deg, posture` |
| `cycles_yyyy-MM-dd.csv` | 60초 사이클 | `start_ms, end_ms, windows, valid_windows, cata_deg, tilt_std_deg, linacc_mean, linacc_max, static_windows, state, d_n, g_cata_deg, g_sigma_deg, neck_deg, neck_src, supine_windows, side_lying_windows` |
| `samples_c_yyyy-MM-dd.csv` | 버스트 | `start_ms, end_ms, frames, face_frames, valid_frames, theta_phone_deg, theta_c_deg, face_pitch_deg, fail_reason, theta_c_std_deg, c_pitch_deg, c_dist_cm, c_reproj_px` (각도·거리·오차는 유효 프레임 중앙값) |
| `frames_<시각>.csv` | 수집 화면 프레임 | `ts_ms, image_w, image_h, phone_tilt_deg, phone_roll_deg, face_pitch, face_yaw, face_roll`, 코·눈 좌표, 입·볼 좌표, `face_cx, face_cy, c_pitch_deg, c_yaw_deg, c_dist_cm, c_reproj_px, neck_c_deg`. 모드 B 열(어깨, `norm_ref`, `neck_pred_deg`)은 헤더에만 남고 항상 비어 있음 |
| `calib_c_*.csv`, `calib_c_*_model.csv` | 머리 각도 인식 등록 | 단계별 라벨·랜드마크 중앙값·ML Kit pitch / 랜드마크 3D 위치 |
| `calib_g_*.csv` | 폰-머리 각도 보정 등록 | §5.3 |

분석 스크립트: `analysis/neck/compare_b_c.py` (B/C 비교, 얼굴 각도 검증 스윕).

---

## 10. 모드 B (Watanabe 방식) — 기록용, 현재 미사용

- 방법(Watanabe & Nakamura, OzCHI 2025): 전면 카메라 특징 `ratio = (코–목 밑점 거리 / 눈 사이 거리) / Norm_ref`, 폰 기울기, 얼굴 pitch 3개를 Extra Trees 회귀에 넣어 θ_neck 을 낸다. 목 밑점은 ML Kit Pose 에 neck 이 없어 두 어깨 중점으로 대신했다. `Norm_ref` 는 폰을 거의 수직으로 들고 3초 동안 잰 기준 자세 값.
- 구현했던 것: 저자 공개 모델을 `tools/convert_watanabe_model.py` 로 자체 바이너리로 바꿔 Kotlin 에서 직접 평가(`WatanabeNeckModel`, 모델 파일은 라이선스 미명시로 git 제외), 수집 화면의 기준 자세 측정과 실시간 추론, 서비스 버스트.
- 뺀 이유: 전면 카메라에 양 어깨가 보여야 해서 폰을 가까이 들면 측정이 안 된다. 공개 모델은 학습 데이터(5명, 서서, 숙임 유도)에 신전 자세가 거의 없어 사실상 0° 이상만 출력한다.
- 경과: 2026-11-22 서비스 버스트를 모드 C 로 바꿈(포즈 검출 제거) → 같은 날 수집 화면에서도 포즈 검출·기준 자세 측정·추론을 뺌.
- 남은 코드: `WatanabeNeckModel`(사용처 없음), `ModeBFeatures`(얼굴 특징 부분은 모드 C 가 사용), 프레임 CSV 의 빈 모드 B 열, ML Kit Pose 의존성.

---

## 11. 남은 일과 후속 과제

**구현·확인이 남은 것**
- 버스트 실패 원인: S9 첫 확인에서 9회 중 6회 실패, 그중 5회는 얼굴이 잡혔는데 유효 프레임이 0–1개(재투영 오차 초과 또는 중력 없음).
- Android 11 이상 기기: 포그라운드 서비스에서 카메라를 쓰려면 서비스 타입에 `camera` 가 필요할 수 있다. 현재 서비스는 `health` 만 선언하고 있고, 테스트 기기(S9, Android 10)에서만 확인했다.
- `g()` 형태: S9 등록 결과(`θ_C ≈ 0.92·θ_phone − 17.3`, r = 0.95, 잔차 6.7°)에서 10–25° 구간이 거의 평평해 직선보다 아래로 볼록하다. 쌍이 충분히 쌓이면 구간별 선형 등으로 바꿀지 검토.
- 숙임 단계 세분화(15–30° / 30–45° / 45°+)는 판정에 없다. 현재는 `BENT` 하나와 하중 가중치로만 정도를 반영한다.
- 스트레칭 완료 시 `D_n` 감소(`D_n × (1 − k_stretch)`)는 미구현.
- 누움 임계값과 `T_static` 은 S9 로그로 조정 필요. 엎드림(`PRONE_LIKE`)은 로그를 본 뒤 결정.
- 모드 C 검증: 머리를 벽에 고정하고 폰을 25/35/45 cm 에서 위아래(약 −45°~+45°)로 움직이며 기록 → 정답 pitch = θ_phone 으로 `c_pitch_deg` 의 MAE·거리별 오차 확인. 비율 보간안·ML Kit pitch 보정안은 등록 CSV 로 오프라인 비교. (모드 B 가 빠져서 B/C 일치도 비교는 예전 `frames_*.csv` 로만 가능.)

**후속 과제**
- 몸통 각도(문제 2): 스마트폰만으로 몸통 기울기를 연속 추정한 검증된 연구는 찾지 못했다. Pose-on-the-Go(CHI 2021)는 몸통 yaw 만 추정하고 pitch 는 수직으로 가정, Arda 2017 은 누움 여부만 판별. 후보: 자세 맥락 분류 후 맥락별 보정, 얼굴 방향(중력 기준)으로 누움 판별.
- 목 신전(위로 젖힘): θ_C 는 계산상 음수도 나오지만 판정에서는 숙임만 본다. 신전을 다루려면 기준과 하중 모델을 따로 정해야 한다.

---

## 부록. 참고 방법 요약

**SmartPose** (Lee 등, CHI EA 2013) — 모드 A 의 기반
- 가설: 손에 든 폰을 볼 때 시야각을 유지하려 하므로 폰 기울기와 목 기울기가 양의 상관을 가진다.
- 5초 모니터링(얼굴 검출 + 흔들림 → 기울기 기록), 60초 사이클(평균 기울기 `CATA = Σ|TiltAngle_i + 90| / n`, 범위 밖이면 알림).
- 검증(12명, 흉추각): 숙인 자세 CATA ≈ 65°, 바른 자세 ≈ 15°. 비정상 범위 56.12°–75.34°.
- 한계: 정답이 목이 아니라 흉추각, 폰–목 상대 각도 미반영, 몸통 각도 미고려, 얼굴 검출은 앱 안에서만 동작.

**Watanabe & Nakamura** (OzCHI 2025) — 모드 B 의 기반 (§10)
- 폰 기울기, 폰 대비 얼굴 각도, 목 굴곡을 분리. 폰이 고정돼 있으면 목을 숙일수록 영상에서 코–목 밑점 거리가 줄어든다.
- 정답: 측면 카메라 + 견봉·이주 AR 마커. 5명, 84,374 샘플. Extra Trees R² 0.70 / MAE 7.9°, 사용자별 R² 0.75 / MAE 6.9°. 0°·60° 극단에서 약함.
- 한계: 폰이 거의 수평이면 목 밑점 오검출, 추론은 GPU 서버, 서 있는 자세만 수집. 공개 코드 라이선스 미명시 → 방법만 참고.

**실사용 얼굴 가시성** (Khamis 등, CHI 2018): 실사용에서 전면 카메라에 얼굴 전체가 보이는 비율 약 29%. 버스트 실패가 잦을 수 있다는 근거.

---

## 참고문헌
1. Lee, H., Choi, Y.S., Lee, S., Shim, E. *Smart Pose: Mobile Posture-aware System for Lowering Physical Health Risk of Smartphone Users.* CHI EA 2013, 2257–2266. https://doi.org/10.1145/2468356.2468747
2. Watanabe, K., Nakamura, S. *Can We Prevent "Text Neck" Using Only a Smartphone? Real-Time Neck Angle Estimation and a Serious Game as a Case Study.* OzCHI 2025. https://doi.org/10.1145/3764687.3764720 · PDF https://dl.nkmr-lab.org/papers/605/paper.pdf · 코드 https://github.com/kntWT/posture-correction-backend/tree/ozchi-2025
3. Ahuja, K., Mayer, S., Goel, M., Harrison, C. *Pose-on-the-Go: Approximating User Pose with Smartphone Sensor Fusion and Inverse Kinematics.* CHI 2021. https://doi.org/10.1145/3411764.3445582
4. Arda, F., Nugroho, L.E., Widyawan. *Activity monitoring system in supine position for preventing unhealthy smartphone reading posture.* InAES 2017. https://doi.org/10.1109/INAES.2017.8068541 (초록만 확인)
5. Lawanont, W. et al. *Smartphone posture monitoring system to prevent unhealthy neck postures.* JCSSE 2015 / *Neck posture monitoring system based on image detection and smartphone sensors…* IEEJ 2018. https://doi.org/10.1002/tee.22778 (초록만 확인)
6. Lee, S., Kang, H., Shin, G. *Head flexion angle while using a smartphone.* Ergonomics 58(2), 2015. https://doi.org/10.1080/00140139.2014.967311
7. Khamis, M. et al. *Understanding Face and Eye Visibility in Front-Facing Cameras of Smartphones used in the Wild.* CHI 2018. https://doi.org/10.1145/3173574.3173854
8. Hansraj, K.K. *Assessment of stresses in the cervical spine caused by posture and position of the head.* Surg Technol Int 25, 2014.
9. Android Developers. *Foreground service types.* https://developer.android.com/develop/background-work/services/fg-service-types
