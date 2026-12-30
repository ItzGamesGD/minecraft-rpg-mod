# 0093. 전체 화면 강화 창(룬 대장간)과 성장 순간 이펙트

- 날짜: 2026-12-30
- 상태: 확정 (이 PR을 제작자가 병합하면). 초안 시안 5종(A~E)을 제작자가 검토한 뒤, 공용 사각 창(`RpgScreen`)을 벗어나 A(대장간 모루)와 B(룬 마법진)를 합친 전체 화면 **룬 대장간(Rune Forge)**으로 재설계했다.
- 관련: 강화 규칙과 창(0021, 0024, 0051, 0076), 룬 장착·합성(0050, 0076), 레벨 업(0048, 0065), 기존 소리(0083), 무기·방어구 3D 모델(0092)을 따른다. 강화·돌파·룬·인챈트의 규칙과 숫자는 바꾸지 않는다.
- 출처: 제작자 지시(2026-12-30) — 강화 창 전체를 새 화면으로 바꾸고 그림 퀄리티를 크게 높여 "룬 대장간"으로 재제작하며, 강화·돌파·룬 장착/합성·레벨 업 순간의 시각 이펙트를 추가.

## 1. 전체 화면 룬 대장간 강화 창 (`client/gear/forge/`)

- 서버의 강화 규칙(`gear/smithing`)과 데이터(`SmithingView`)는 하나를 그대로 쓴다. `RpgScreen`에는 기본값 `true`인 `drawFrame()` 훅만 최소 추가해 다른 모든 창(`StatusScreen`, `RuneScreen` 등)은 100% 그대로 유지하고, `SmithingScreen`만 전체 화면 룬 대장간을 그린다.
- **기본값은 새 룬 대장간(`forge`)**이다. `/rpgmod ui smithing <forge|old>`로 예전 강화 창과 비교할 수 있으며, 설정은 클라이언트 개발 설정(`config/rpgmod-dev.properties`)에만 저장하고 플레이어 프로필(`PlayerProfile`)에는 남기지 않는다. 기존 시안 A~E 코드는 제거했다.
- **화면 구성과 반응형 배치 (`ForgeLayout`, `RuneForgeRenderer`, `ForgeActionButton`):**
  - 열면 게임 화면이 흐려지고 어두워지며 가장자리에서 대장간 배경(`forge_bg.png`)이 스며든다. 여는 연출(약 0.60초: 어두워짐 → 양옆 판넬 슬라이드 → 마법진 순차 점등 → 무기 모루 안착)과 짧은 닫는 연출(약 0.22초)을 넣었으며 클릭하면 즉시 끝난다.
  - 가운데: 룬이 새겨진 모루(`anvil.png`) 위에 0092의 3D 무기가 넓은 면을 보이며 떠서 좌우로 천천히 흔들리고, **마우스 왼쪽 드래그로 직접 돌려 볼 수 있다**(`ForgeWeaponRenderer`). 무기 설명은 왼쪽 판넬의 엠블럼과 이름에 마우스를 올릴 때만 나온다(가운데에 두면 창을 열자마자 장면을 가린다). 모루 밑 바닥에는 세 겹 마법진(`ring1`~`ring3`)과 중심 문양(`circle_core`)을 원근 기울임과 GPU 더하기 섞기(`ForgeAdditiveQuads`, `ForgeCircleRenderer`) + 외곽 번짐(bloom) 패스로 그린다.
  - 왼쪽 9분할 판넬(`panel.png`): 등급 엠블럼(`emblem.png` + 외곽선·빛이 들어간 등급 글자), 무기 이름, 현재 단계, `+1`~`+10` 룬 보석 칸(`gem_empty`/`gem_filled`).
  - 오른쪽 9분할 판넬(`panel.png`): 강화 전→후 공격력과 증가 막대, 해금 기술, 필요한 재료·골드(아이콘, 보유/필요, 부족 시 붉은색)와 안내 문구.
  - 아래 가운데: 망치 문양 전용 버튼(`ForgeActionButton` — 보통/호버/비활성/돌파 변형). 위 가운데: 장식 제목 막대(`title_bar.png`).
  - 게임이 허용하는 가장 작은 논리 크기 `320×240`(창 `640×480`)과 `427×240`(`854×480`)부터 큰 화면까지 글자와 숫자가 겹치지 않도록 자동 조절한다. 자리가 모자라면 제목, 재료 이름 순으로 줄이되 **재료와 골드는 한 줄도 빠지지 않고, 필요한 수는 잘리지 않는다.**
- **연출과 광과민 방지 (`ForgeAnimation`, `ForgeVfxRenderer`):**
  - 강화 성공(1.95초, 클릭 시 즉시 완료): 검이 모루 윗면에 눕는다 → 왼쪽에서 손잡이 끝을 잡은 빛의 망치가 들렸다가 점점 빠르게 돌아 내려와 때리는 면이 날 한가운데에 닿는다 → 그 자리에서 불티(`vfx_sparks`)와 국소 섬광(`vfx_flash`)이 튀고 망치가 되튄다 → 날을 따라 열기가 돌고 검이 다시 떠오른다 → 바닥 안쪽 마법진 보랏빛 점등 및 외곽 파동 → 왼쪽 단계 보석 점등 번쩍 → 무기 위로 큰 `+N` 하강.
  - 돌파(2.55초, 클릭 시 즉시 완료): 세 고리 동시 가속 회전 → 검이 곧게 서고 그 **뒤로** 빛기둥(`vfx_pillar`, `ForgePillarRenderer`)과 룬 글자가 떠오름 → 등급 엠블럼 균열·재조립 → 새 등급 무기가 넓은 면을 보이며 멈추고, 검을 가리지 않는 모루 아래쪽에 `E → D`.
  - 등급별 차이(E→S): E는 은은한 불씨와 1고리 중심, 등급이 오를수록 켜지는 고리 수·불티 밀도·모루 테두리 빛·배경 열기가 짙어지고 S에서는 세 고리 전부와 떠오르는 룬 글자가 함께 빛난다.
  - 전체 화면 백색 점멸이나 빠른 깜박임을 쓰지 않고, 빛을 무기와 마법진 둘레로 제한한다. 빛은 아래 그림에 더해지기만 하고 검을 가리지 않는다.
  - 소리는 새 파일이나 `SoundEvents`를 추가하지 않고 기존 바닐라·`RpgSounds`를 겹쳐 사용한다. 강화하는 사람에게는 망치가 닿는 순간의 소리만 들리고(건너뛰면 그때), 서버는 같은 소리를 둘레의 다른 사람에게만 낸다.

## 2. 등급 색(임시)

E~S 등급 색은 `GrowthVfx.GRADE_COLORS`와 `ForgeGrade`에 임시로 두고 `docs/design/ASSETS.md`에 기록한다.
- E `#B8BFC8`, D `#5EE082`, C `#4EA8FF`, B `#C07BFF`, A `#FFC847`, S `#FF5C6C` (강조 `#FFE49E`).

## 3. 성장 순간 이펙트

- **입자(`core/GrowthParticles.java`):** `assets/rpgmod/particles/`와 `textures/particle/`에 6종(`enhance_spark`, `breakthrough_ring`, `rune_infuse`, `rune_infuse_fire`, `rune_infuse_lightning`, `level_up`)을 등록한다. 룬 장착·해제·합성 시 룬 속성에 맞는 변형을 고르고, 전용 변형이 없으면 `rune_infuse` 기본 입자에 속성 색을 입힌다.
- **3D 효과 모델(`client/growth/GrowthModels.java`):** `assets/rpgmod/vfx/breakthrough_ring.json`, `level_up.json`을 0092의 `MobModelFile.parse`로 읽어 세상 속에 약 1초간 띄운다.
- **적용 대상과 동기화(`core/vfx/GrowthVfx.java`, `client/growth/GrowthWorldEffects.java`):** 강화 성공, 돌파(보랏빛 가루와 기존 소리 조합 다듬기 포함), 룬 장착·빼기, 룬 합성(결과 칸 `ui_slot_glow`/`ui_combine_flash`), 레벨 업(기존 `Notices.large`와 `RpgSounds.LEVEL_UP` 유지)에 적용하며, 반경 48블록 내 다른 플레이어에게도 보이게 전송한다.
- **개발용 재생 명령:** `/rpgmod vfx growth <enhance_spark|breakthrough_ring|rune_infuse|rune_infuse_fire|rune_infuse_lightning|rune_unequip|rune_combine|level_up>`.
- **그림 도구와 출처:** 주요 룬 대장간 UI·배경·모루·고리1·2·빛기둥은 고해상도 AI 생성 그림을 게임용 크기(긴 변 1024px 이하)로 다듬어 `textures/gui/sprites/forge/`와 `textures/gui/forge/`에 배치했고, 나머지 더하기 섞기 임시 부품 6종과 성장 이펙트 임시 자산은 `tools/vfx/build.py`가 생성하며 `--check`로 검사한다. 바닐라 텍스처와 새 소리 파일(`SoundEvents`)은 추가하지 않는다.

## 4. 확인한 것

- `tools/vfx/build.py --check`, JUnit(`GrowthVfxAssetsTest`), GameTest(`GrowthVfxGameTests`: 성공 시에만 제때 전송·거절 시 미전송·개발 명령 프로필 무변경), 클라이언트 캡처(`GrowthVfxClientTest`: 평소·재료 부족·호버·열기 연출·강화 4장면/GIF·돌파 4장면/GIF·E/C/S 등급·640×480·854×480(재료 세 가지와 새 기술, 돌파)·2560×1440·예전 창·다른 창 유지 확인·룬 창 빛남·세상 속 이펙트, 직접 시각 검수 2회 이상).
