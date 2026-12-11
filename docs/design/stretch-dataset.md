# 스트레칭 동작 데이터셋 사용 안내

> 다음 구현(알림 뒤 동작 제안, 루틴 구성, 부위 제외, 카메라 확인)에서 이 데이터셋을 가져다 쓰기 위한 안내다.
> 동작을 왜 이렇게 정했는지(출처·기준)는 [stretch-catalog.md](stretch-catalog.md)에 있다.

---

## 1. 데이터셋 한눈에

| 항목 | 값 |
| --- | --- |
| 동작(`Exercise`) | 31개 — 정적 24, 동적 7 / 한쪽씩 13, 양쪽 18 |
| 변형(`Variant`) | 93개 — 동작마다 약·중·강 |
| 카테고리 | `NECK` 16개, `FULL_BODY` 28개 (둘 다 속한 동작 13개) |
| 그림 | 114장 (`res/drawable/stretch_*.xml`) |
| 루틴(`Routine`) | 기본 루틴 3개 (D_n 앉아서, D_s 앉아서, D_s 서서) |
| 언어 | 모든 글이 한국어·영어 |

**한 단위 = 변형 하나.** 화면에 동작 하나를 보여 주는 데 필요한 것(이름, 어떻게 하는지, 몇 초·몇 회, 그림, 쓰는 부위)이 `Exercise` + `Variant` 한 쌍에 다 있다.

---

## 2. 불러오기

```kotlin
val catalog = StretchCatalog.load(context)   // assets/stretch_catalog.json을 읽어 파싱
```

- `load`는 부를 때마다 JSON을 다시 읽는다. 앱에서 한 번 불러 두고 같은 객체를 쓴다.
- 코드 위치: `TTS/app/src/main/java/com/example/tts/stretch/catalog/` (`CatalogModel.kt`, `StretchCatalog.kt`)
- 단위 테스트에서는 `StretchCatalog.parse(File("src/main/assets/stretch_catalog.json").readText())`로 읽는다.

---

## 3. 구조

```
StretchCatalog
├─ exercises: List<Exercise>            동작 31개
│   ├─ id, name, type, sided, workingSide
│   ├─ categories, targets
│   ├─ intensityAxes, repsUnit, cautions
│   └─ variants: Map<Intensity, Variant>  LOW · MEDIUM · HIGH
│        ├─ posture, rom
│        ├─ holdSec, reps, sets
│        ├─ involved: List<InvolvedRegion>
│        └─ images: List<String>
├─ routines: List<Routine>              category, posture, items: List<RoutineItem(exerciseId, intensity, side, reps)>
├─ generalCautions: List<Caution>       모든 동작 공통 주의사항
├─ sources: Map<String, SourceInfo>     출처 정보(표시용)
└─ coverageExceptions                   동작이 3개 미만인 부위와 이유
```

조회 함수

| 함수 | 결과 |
| --- | --- |
| `catalog.exercise("c02")` | id로 동작 하나(없으면 `null`) |
| `catalog.forCategory(Category.NECK)` | 그 카테고리의 동작 목록. 둘 다 속한 동작은 양쪽에 나온다 |
| `exercise.variant(Intensity.MEDIUM)` | 그 강도의 변형 |
| `variant.involvedWhenDoing(Side.LEFT)` | 하는 쪽을 넣으면 `WORKING`·`OPPOSITE`를 실제 왼쪽·오른쪽으로 바꾼 부위 목록 |
| `text.get(context)` | `LocalizedText`를 앱에서 고른 언어로 |

---

## 4. 필드

### 4.1 `Exercise` (동작)

| 필드 | 타입 | 뜻 | 예 (`c02`) |
| --- | --- | --- | --- |
| `id` | `String` | 고유 id. **번호가 비어 있다**(c25 c26 c32–c35 없음) | `"c02"` |
| `name` | `LocalizedText` | 이름 | 목 옆으로 당기기 / Neck side pull |
| `type` | `ExerciseType` | `STATIC`(자세 유지) · `DYNAMIC`(반복 움직임) | `STATIC` |
| `sided` | `Boolean` | 한쪽씩 하는 동작인지. `true`면 오른쪽·왼쪽 두 번 한다 | `true` |
| `workingSide` | `LocalizedText?` | 한쪽 동작에서 "하는 쪽"이 무엇인지. 양쪽 동작은 `null` | 머리를 기울이는 쪽, 당기는 손 |
| `categories` | `List<Category>` | `NECK`(D_n 알림용), `FULL_BODY`(D_s 알림용) 중 하나 이상 | `[NECK, FULL_BODY]` |
| `categoryNotes` | `Map<Category, LocalizedText>` | 그 카테고리에 넣은 이유 | – |
| `targets` | `List<BodyRegion>` | 늘이는 부위. **첫 번째가 주 목표** | `[NECK, SHOULDER]` |
| `intensityAxes` | `List<IntensityAxis>` | 강도에 따라 바뀌는 값. 정적 `[ROM, HOLD]`, 동적 `[ROM, REPS]` | `[ROM, HOLD]` |
| `repsUnit` | `RepsUnit` | `reps`를 세는 단위(§5.3) | `PER_SIDE` |
| `cautions` | `List<Caution>` | 이 동작만의 주의사항(지금은 `c04`만 있음) | `[]` |
| `sources` | `List<SourceRef>` | 출처(표시나 참고용) | – |
| `variants` | `Map<Intensity, Variant>` | 약·중·강 변형. 항상 3개 | – |

### 4.2 `Variant` (강도별 변형)

| 필드 | 타입 | 뜻 | 예 (`c02` 중) |
| --- | --- | --- | --- |
| `posture` | `Posture` | `SITTING` · `STANDING` · `BOTH`(둘 다 가능). **강도마다 다를 수 있다**(`c30`·`c36`은 약만 앉아서) | `BOTH` |
| `rom` | `LocalizedText` | 어떻게 하는지 한 줄 설명(화면 안내 문구로 그대로 쓸 수 있음) | 하는 쪽 손을 머리 위에 얹고 옆으로 지그시 당김 |
| `holdSec` | `Int?` | 자세를 유지하는 초. 동적 동작은 `null` | `15` |
| `reps` | `Int` | 반복 횟수. 단위는 `repsUnit` | `2` |
| `sets` | `Int` | 세트 수. 지금은 모두 1 | `1` |
| `involved` | `List<InvolvedRegion>` | 움직이거나 힘이 들어가는 **모든** 부위와 좌우(§5.1). `targets`를 항상 포함 | 목 MIDLINE, 어깨 OPPOSITE, 어깨·팔꿈치·손목 WORKING |
| `images` | `List<String>` | 그림 리소스 이름. 정적 1장, 동적 2장(시작·끝) | `["stretch_c02_medium_1"]` |
| `adjusted`, `basis` | `Boolean`, `List<SourceRef>` | 출처에 그 강도가 그대로 있는지와 근거(참고용) | – |

### 4.3 `Routine`

| 필드 | 뜻 |
| --- | --- |
| `id`, `name` | 루틴 id와 이름 |
| `category` | 어느 알림용인지: `NECK`(D_n) · `FULL_BODY`(D_s) · `null` |
| `posture` | 루틴 전체를 하는 자세: `SITTING` · `STANDING` · `null`(상관없음). 모든 항목의 변형이 이 자세로 할 수 있다 |
| `items` | 순서대로 할 `RoutineItem` 목록 |

`RoutineItem`

| 필드 | 뜻 |
| --- | --- |
| `exerciseId`, `intensity` | 할 동작과 강도 |
| `side` | 한쪽 동작은 `LEFT`/`RIGHT`(쪽마다 항목이 하나씩 있음), 양쪽 동작은 `null` |
| `reps` | 이 루틴에서 쓸 반복 횟수. `null`이면 변형의 `reps`를 쓴다. 짧은 쉬는 시간용으로 줄일 때 쓴다(변형의 `reps` 이하) |

기본 루틴 — 20~30분마다 하는 짧은 스트레칭용. 흔히 아는 동작으로, 카메라 판정 '가능'인 동작만 썼다.

| id | 알림 · 자세 | 구성 (정적 1회, 동적 5회) | 시간 |
| --- | --- | --- | --- |
| `neck_sitting` | `NECK` · 앉아서 | c01 → c02 오·왼 → c06 → c08 오·왼 → c14 (모두 중) | 약 1분 40초 |
| `full_body_sitting` | `FULL_BODY` · 앉아서 | c14 중 → c21 중 오·왼 → c22 중 오·왼 → c30 **약**(발을 의자에 올림) 오·왼 | 약 1분 35초 |
| `full_body_standing` | `FULL_BODY` · 서서 | c14 → c21 오·왼 → c24 → c30 오·왼 → c37 (모두 중) | 약 1분 45초 |

알림 종류와 지금 자세로 고르기:

```kotlin
val routine = catalog.routines.first { it.category == Category.FULL_BODY && it.posture == Posture.STANDING }
```

---

## 5. 값의 뜻

### 5.1 부위와 좌우

`BodyRegion` 13개. 데이터에는 화면용 한국어 이름이 없으니 UI에서 아래 이름을 쓴다.

| 값 | 이름 | 좌우 | `targets`에 오는 동작 수 |
| --- | --- | --- | --- |
| `NECK` | 목 | 가운데 | 6 |
| `SHOULDER` | 어깨 | 좌우 | 13 |
| `CHEST` | 가슴 | 좌우 | 7 |
| `UPPER_BACK` | 등 윗부분 | 가운데 | 7 |
| `SIDE_TRUNK` | 옆구리 | 좌우 | 4 |
| `LOWER_BACK` | 허리 | 가운데 | 7 |
| `ELBOW_ARM` | 팔꿈치·팔 | 좌우 | 3 |
| `WRIST_HAND` | 손목·손 | 좌우 | 4 |
| `HIP_GLUTE` | 고관절·엉덩이 | 좌우 | 4 |
| `FRONT_THIGH` | 허벅지 앞 | 좌우 | 2 |
| `BACK_THIGH` | 허벅지 뒤 | 좌우 | 3 |
| `KNEE` | 무릎 | 좌우 | 1 |
| `CALF_ANKLE` | 종아리·발목 | 좌우 | 1 |

`InvolvedRegion.side`(`SideRef`)

| 값 | 뜻 | 쓰는 곳 |
| --- | --- | --- |
| `MIDLINE` | 가운데 부위(목·등 윗부분·허리) | 모든 동작 |
| `WORKING` | 하는 쪽 | 한쪽 동작(`sided = true`) |
| `OPPOSITE` | 반대쪽 | 한쪽 동작 |
| `LEFT` · `RIGHT` · `BOTH` | 왼쪽 · 오른쪽 · 양쪽 | 양쪽 동작(`sided = false`) |

- 한쪽 동작은 `involvedWhenDoing(Side.RIGHT)` / `(Side.LEFT)`로 실제 좌우를 얻는다. 결과에는 `WORKING`·`OPPOSITE`가 남지 않는다.
- 양쪽 동작은 `involvedWhenDoing(null)`(값이 그대로 나옴).

### 5.2 강도

| 값 | 정적 동작 | 동적 동작 |
| --- | --- | --- |
| `LOW` | 범위 작게 · 10초 × 2회 | 범위 작게 · 5회 |
| `MEDIUM` | 출처의 기본 동작 · 15초 × 2회 | 출처의 기본 동작 · 8회 |
| `HIGH` | 끝 범위까지 · 20초 × 2회 | 크게 · 10회 |

- 강도가 올라가도 덜 힘들어지는 값은 없다(약 ≤ 중 ≤ 강).
- 강도마다 `involved`가 다를 수 있다. 예를 들어 약은 손을 쓰지 않고 중부터 손으로 당기면, 중·강에만 팔 부위가 들어간다.

### 5.3 반복 단위 (`repsUnit`)

| 값 | 뜻 | 동작 |
| --- | --- | --- |
| `PER_SIDE` | 쪽마다 `reps`회 (오른쪽 `reps`회 + 왼쪽 `reps`회) | 한쪽 동작 전부 |
| `PER_DIRECTION` | 방향마다 `reps`회 (원 그리기: 한 방향 + 반대 방향) | c05 c07 c18 c24 |
| `TOTAL` | 모두 합쳐 `reps`회 | 나머지 |

---

## 6. 자주 쓰는 방법

아래 코드는 사용 예시다. 아직 앱에 들어 있는 함수는 아니다.

### 6.1 알림 종류에 맞는 후보

```kotlin
val candidates = catalog.forCategory(if (isNeckAlert) Category.NECK else Category.FULL_BODY)
```

### 6.2 지금 자세에서 할 수 있는 변형

```kotlin
fun Variant.fits(now: Posture) = posture == Posture.BOTH || posture == now   // now: SITTING 또는 STANDING
```

### 6.3 못 쓰는 부위가 있는 사용자

사용자가 고른 부위를 `(부위, 좌우)`로 저장하고(가운데 부위는 좌우 없음), 변형의 `involved`와 비교한다. 한쪽 동작은 **쪽마다 따로** 판단한다. 그래서 오른쪽 어깨를 못 쓰면 오른쪽만 빠지고 왼쪽은 남을 수 있다.

```kotlin
data class BlockedPart(val region: BodyRegion, val side: Side?)   // 가운데 부위는 side = null

fun Variant.allowed(doing: Side?, blocked: Set<BlockedPart>): Boolean =
    involvedWhenDoing(doing).none { r ->
        when (r.side) {
            SideRef.MIDLINE -> BlockedPart(r.region, null) in blocked
            SideRef.LEFT -> BlockedPart(r.region, Side.LEFT) in blocked
            SideRef.RIGHT -> BlockedPart(r.region, Side.RIGHT) in blocked
            SideRef.BOTH -> Side.entries.any { BlockedPart(r.region, it) in blocked }
            SideRef.WORKING, SideRef.OPPOSITE -> error("already resolved")
        }
    }
// 양쪽 동작: variant.allowed(null, blocked)
// 한쪽 동작: variant.allowed(Side.RIGHT, blocked), variant.allowed(Side.LEFT, blocked)
```

강도마다 `involved`가 다르다. 약은 손을 쓰지 않는 동작이 많아서(예: c02 약은 손 없이 고개만 기울임), 위 단계가 막혀도 약은 할 수 있는 경우가 있다.

### 6.4 걸리는 시간

```kotlin
fun Exercise.seconds(v: Variant, reps: Int = v.reps, secPerRep: Int = 2): Int {
    val sides = if (sided) 2 else 1
    val directions = if (repsUnit == RepsUnit.PER_DIRECTION) 2 else 1
    val once = v.holdSec ?: secPerRep            // 동적 동작은 1회 시간이 데이터에 없음 → 가정값
    return once * reps * v.sets * sides * directions
}
```

- 정적: `holdSec × reps`(한쪽 동작은 × 2). 예: c02 중 = 15초 × 2회 × 2쪽 = 60초.
- 루틴 항목은 한쪽씩 따로 들어 있으므로, 항목 하나의 시간은 `sides`를 1로 보고 `item.reps ?: v.reps`를 쓴다.
- 동적: 1회에 걸리는 시간은 데이터에 없다. 구현에서 정해야 한다.

### 6.5 화면에 보여 주기

```kotlin
val title = exercise.name.get(context)
val howTo = variant.rom.get(context)
val resId = context.resources.getIdentifier(variant.images[0], "drawable", context.packageName)
imageView.setImageResource(resId)
imageView.scaleX = if (exercise.sided && doing == Side.LEFT) -1f else 1f
```

- 그림은 **하는 쪽 = 오른쪽**으로 그려져 있다. 왼쪽을 할 때는 좌우 반전(`scaleX = -1`)한다. 양쪽 동작은 반전하지 않는다.
- 동적 동작의 그림 2장은 `images[0]` = 시작, `images[1]` = 끝 자세다. 번갈아 보여 주면 움직임이 된다.
- 그림 색은 앱 색 토큰을 써서 다크 모드에서도 맞게 바뀐다.
- 한쪽 동작은 `workingSide`로 "오른쪽(머리를 기울이는 쪽)"처럼 어느 쪽인지 알려 준다.
- 주의사항: `catalog.generalCautions`(공통 3개) + `exercise.cautions`.

### 6.6 루틴 항목을 화면 단위로 풀기

```kotlin
routine.items.map { item ->
    val e = catalog.exercise(item.exerciseId)!!
    val v = e.variant(item.intensity)
    Step(e, v, item.side, item.reps ?: v.reps)        // side: 한쪽 동작만 LEFT/RIGHT, reps: 루틴 값 우선
}
// data class Step(val exercise: Exercise, val variant: Variant, val side: Side?, val reps: Int)
```

---

## 7. 데이터가 보장하는 것

`StretchCatalogTest`가 매번 확인하므로, 사용하는 쪽에서 다시 검사하지 않아도 된다.

- 동작 id는 겹치지 않고, 동작마다 `LOW`·`MEDIUM`·`HIGH`가 모두 있다.
- `holdSec`은 정적 동작에만 있다(동적은 `null`).
- `intensityAxes`에 적힌 값만 강도에 따라 커지고, 나머지(정적의 `reps`, 동적의 `holdSec` 등)는 같다.
- 가운데 부위는 항상 `MIDLINE`이다. 한쪽 동작은 `WORKING`·`OPPOSITE`·`MIDLINE`만, 양쪽 동작은 `LEFT`·`RIGHT`·`BOTH`·`MIDLINE`만 쓴다.
- `targets`의 부위는 모든 변형의 `involved`에 들어 있다.
- `images`의 이름은 모두 실제 그림 파일이 있다(정적 1장, 동적 2장).
- `NECK` 동작은 주 목표(`targets` 첫 번째)가 목·어깨·가슴·등 윗부분이다.
- 루틴은 있는 동작만 가리키고, 한쪽 동작에만 `side`가 있으며, 루틴 카테고리에 속한 동작만 쓴다.
- 루틴에 `posture`가 있으면 모든 항목의 변형을 그 자세로 할 수 있고, 루틴의 `reps`는 1 이상 변형의 `reps` 이하다.
- 기본 루틴 3개(`neck_sitting`, `full_body_sitting`, `full_body_standing`)가 있다.

---

## 8. 동작 목록

- **자세**: 앉 = 의자에 앉아서, 서 = 서서, 앉/서 = 둘 다.
- **카테고리**: N = `NECK`, F = `FULL_BODY`.
- **약/중/강**: 정적은 유지 시간 × 반복, 동적은 반복 횟수.
- **카메라**: 휴대폰을 정면에 두고 앉아서(머리~허리) 또는 서서(머리~무릎) 찍을 때 동작을 확인할 수 있는지.
  - 가능: 핵심 움직임과 강도 차이가 정면에서 보인다.
  - 부분: 자세는 알아볼 수 있지만 강도를 가르는 움직임이 앞뒤 방향이다.
  - 불가: 핵심 움직임이 가려지거나 인식하기 어렵다(c10 손이 등 뒤, c20 손가락, c31 발을 잡은 손이 몸 뒤).

| id | 이름 | 유형 | 자세 | 한쪽 (하는 쪽) | targets | 카테고리 | 약/중/강 | 카메라 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `c01` | 목 앞으로 숙이기 | 정적 | 앉/서 | – | 목, 등 윗부분 | N F | 10/15/20초 × 2회 | 가능 |
| `c02` | 목 옆으로 당기기 | 정적 | 앉/서 | ○ 머리를 기울이는 쪽, 당기는 손 | 목, 어깨 | N F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c03` | 목 대각선 앞으로 당기기 | 정적 | 앉/서 | ○ 시선이 향하는 쪽, 당기는 손 | 목, 어깨 | N | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c04` | 목 뒤로 젖히기 | 정적 | 앉/서 | – | 목, 가슴 | N | 10/15/20초 × 2회 | 가능 |
| `c05` | 목 천천히 돌리기 | 동적 | 앉/서 | – | 목 | N F | 5/8/10회 (방향마다) | 가능 |
| `c06` | 어깨 올렸다 내리기 | 동적 | 앉/서 | – | 어깨, 목 | N F | 5/8/10회 | 가능 |
| `c07` | 어깨에 손 얹고 팔꿈치로 원 그리기 | 동적 | 앉/서 | – | 어깨, 가슴, 등 윗부분 | N F | 5/8/10회 (방향마다) | 부분 |
| `c08` | 팔 가슴 앞으로 당기기 | 정적 | 앉/서 | ○ 늘이는 팔 | 어깨, 등 윗부분 | N F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c09` | 팔 머리 뒤로 접어 팔꿈치 당기기 | 정적 | 앉/서 | ○ 늘이는 팔 | 어깨, 팔꿈치·팔, 옆구리 | N F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c10` | 등 뒤로 손 맞잡고 가슴 펴기 | 정적 | 앉/서 | – | 가슴, 어깨 | N F | 10/15/20초 × 2회 | 불가 |
| `c11` | 팔 직각으로 들고 뒤로 당기기 | 정적 | 앉 | – | 가슴, 등 윗부분 | N | 10/15/20초 × 2회 | 부분 |
| `c12` | 머리 뒤 깍지 끼고 상체 뒤로 젖히기 | 정적 | 앉 | – | 가슴, 등 윗부분 | N F | 10/15/20초 × 2회 | 부분 |
| `c13` | 깍지 끼고 팔 앞으로 밀며 등 둥글게 | 정적 | 앉/서 | – | 등 윗부분, 어깨 | N F | 10/15/20초 × 2회 | 부분 |
| `c14` | 깍지 끼고 두 팔 위로 뻗기 | 정적 | 앉/서 | – | 어깨, 옆구리, 등 윗부분 | N F | 10/15/20초 × 2회 | 가능 |
| `c15` | 양팔 벌리고 하늘 보며 가슴 내밀기 | 정적 | 서 | – | 가슴, 허리 | N F | 10/15/20초 × 2회 | 가능 |
| `c16` | 손등 허리에 대고 팔꿈치 앞으로 당기기 | 정적 | 서 | ○ 허리에 댄 팔 | 어깨 | N F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c17` | 손바닥 펴고 손가락 몸쪽으로 젖혀 당기기 | 정적 | 앉/서 | ○ 늘이는 손 | 손목·손, 팔꿈치·팔 | F | 10/15/20초 × 2회 (쪽마다) | 부분 |
| `c18` | 손 깍지 끼고 손목 돌리기 | 동적 | 앉/서 | – | 손목·손 | F | 5/8/10회 (방향마다) | 부분 |
| `c19` | 손등 맞대고 누르기 | 정적 | 앉/서 | – | 손목·손, 팔꿈치·팔 | F | 10/15/20초 × 2회 | 가능 |
| `c20` | 손가락 쫙 폈다 구부리기 | 동적 | 앉/서 | – | 손목·손 | F | 5/8/10회 | 불가 |
| `c21` | 팔 위로 뻗고 옆으로 굽히기 | 정적 | 앉/서 | ○ 늘어나는 옆구리, 든 팔 | 옆구리, 어깨 | F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c22` | 몸통 비틀기 | 정적 | 앉/서 | ○ 돌아가는 쪽 | 허리, 옆구리 | F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c23` | 허리 손으로 받치고 뒤로 젖히기 | 정적 | 서 | – | 허리, 가슴 | F | 10/15/20초 × 2회 | 부분 |
| `c24` | 무릎 살짝 굽히고 허리 원 그리기 | 동적 | 서 | – | 허리, 고관절·엉덩이 | F | 5/8/10회 (방향마다) | 가능 |
| `c27` | 한 발 앞에 두고 허리 숙이기 | 정적 | 서 | ○ 앞에 둔 다리 | 허벅지 뒤, 종아리·발목 | F | 10/15/20초 × 2회 (쪽마다) | 부분 |
| `c28` | 다리 교차하고 상체 숙이기 | 정적 | 서 | ○ 뒤쪽, 늘어나는 다리 | 허벅지 뒤, 허리 | F | 10/15/20초 × 2회 (쪽마다) | 부분 |
| `c29` | 등 뒤 깍지 끼고 허리 숙이기 | 정적 | 서 | – | 허벅지 뒤, 허리, 어깨 | F | 10/15/20초 × 2회 | 부분 |
| `c30` | 무릎 가슴 쪽으로 당기기 | 정적 | 약 앉 · 중·강 서 | ○ 당기는 다리 | 고관절·엉덩이 | F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c31` | 발등 잡아 엉덩이 쪽으로 당기기 | 정적 | 서 | ○ 당기는 다리 | 허벅지 앞 | F | 10/15/20초 × 2회 (쪽마다) | 불가 |
| `c36` | 다리 넓게 벌리고 어깨 밀어 넣으며 비틀기 | 정적 | 약 앉 · 중·강 서 | ○ 밀어 넣는 어깨 쪽 | 고관절·엉덩이, 허리, 어깨 | F | 10/15/20초 × 2회 (쪽마다) | 가능 |
| `c37` | 팔 앞으로 뻗고 무릎 굽혔다 펴기 | 동적 | 서 | – | 무릎, 허벅지 앞, 고관절·엉덩이 | F | 5/8/10회 | 가능 |

강도별 설명(`rom`)과 쓰는 부위(`involved`)는 JSON이나 [stretch-catalog.md §8](stretch-catalog.md#8-동작별-상세)에서 볼 수 있다.

---

## 9. 쓸 때 알아 둘 점

- **id 번호는 연속이 아니다.** c25 c26 c32–c35는 카메라로 확인할 수 없어 뺐다(데이터는 `tools/stretch_figures/excluded/`에 따로 있음).
- **부위별 동작 수가 적은 부위**: 허벅지 앞 2개, 무릎 1개, 종아리·발목 1개. 허벅지 뒤 3개는 모두 카메라 '부분'이다. 이 부위를 꼭 넣는 루틴은 선택지가 적다.
- **동적 동작 1회 시간**은 데이터에 없다(§6.4).
- **부위 이름**은 데이터에 없다(§5.1의 표를 UI 문자열로 쓴다).
- **루틴은 기본 루틴 3개만** 있다. 사용자에 맞춰 루틴을 짜거나 추천하는 로직은 아직 없다.
- 데이터를 바꾸면 `StretchCatalogTest`가 규칙을 다시 확인한다. 그림은 `tools/stretch_figures/poses.py`를 고쳐 다시 만든다.
