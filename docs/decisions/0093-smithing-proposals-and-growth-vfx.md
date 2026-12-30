# 0093. 강화 창 시안 5종과 성장 순간 이펙트

- 날짜: 2026-12-30
- 상태: 확정 (이 PR을 제작자가 병합하면). 시안 A~E는 제작자가 고르기 위한 비교용이며, 채택한 시안 하나만 남기고 다듬는 작업은 후속 PR에서 진행한다.
- 관련: 강화 규칙과 창(0021, 0024, 0051, 0076), 룬 장착·합성(0050, 0076), 레벨 업(0048, 0065), 기존 소리(0083), 무기·방어구 3D 모델(0092)을 따른다. 강화·돌파·룬·인챈트의 규칙과 숫자는 바꾸지 않는다.
- 출처: 제작자 지시(2026-12-30) — 강화 창 시안 5종을 서로 다른 방향으로 먼저 비교하게 하고, 강화·돌파·룬 장착/합성·레벨 업 순간의 시각 이펙트를 추가.

## 1. 강화 창 그리기 층과 시안 5종

- 서버의 강화 규칙(`gear/smithing`)과 데이터(`SmithingView`)는 하나를 그대로 쓰고, 클라이언트 `client/gear/smithing/` 아래 그리기 층(`SmithingLook`, `SmithingContext`, `SmithingAnimation`, `WeaponPreviewRenderer`)을 나누어 시안 A~E가 같은 상태를 받아 각자 그린다.
- **기본값은 기존 강화 창(`default`)**이다. `/rpgmod ui smithing <default|a|b|c|d|e>`로 전환하며, 선택값은 클라이언트 개발 설정 파일(`config/rpgmod-dev.properties`)에만 저장하고 플레이어 프로필(`PlayerProfile`)에는 남기지 않는다.
- 다섯 시안 모두 0092의 3D 무기 모델을 `WeaponPreviewRenderer`(`PictureInPictureRenderer`)로 창 안에서 회전시켜 보여 주며, 재료 부족·준비 완료·버튼 호버·강화 성공(1.9초)·돌파(2.35초)·최대 단계·E/S 등급 차이를 모두 표현한다.
- 연출 중 화면 아무 곳이나 클릭하면 즉시 완료되어 연속 강화를 방해하지 않는다. 광과민 방지를 위해 전체 화면 백색 점멸이나 빠른 깜박임은 쓰지 않는다.
- **시안 방향:**
  - **A. 대장간 모루 (`ForgeAnvilLook`):** 모루 위에 놓인 3D 검, 망치질마다 튀는 불티와 쇳물빛, 단계가 오를수록 달아오르는 칼날.
  - **B. 룬 마법진 (`RuneCircleLook`):** 장비 뒤에서 반대로 도는 다층 마법진, 성공 시 바깥→안쪽 점등과 에너지 수렴.
  - **C. 별자리 길 (`StarPathLook`):** +1~+10 별자리 경로, 호버 시 다음 별 점선 예고, 성공 시 유성이 다음 별을 점화하고 돌파 시 새 별자리가 열림.
  - **D. 용광로와 주조 (`FurnaceCastLook`):** 하단 쇳물 게이지와 상단 도가니, 성공 시 쇳물 주입 후 증기와 함께 식으며 빛나는 주조 연출.
  - **E. 무대 연출 (`StageShowcaseLook`):** 어두운 배경과 세로 스포트라이트 속 회전 3D 무기, 성공 시 등급 색 빛무리와 굵은 숫자(`+N`/등급) 하강.

## 2. 등급 색(임시)

E~S 등급 색은 `GrowthVfx.GRADE_COLORS`와 `SmithingGrade`에 임시로 두고 `docs/design/ASSETS.md`에 기록한다.
- E `#B8BFC8`, D `#5EE082`, C `#4EA8FF`, B `#C07BFF`, A `#FFC847`, S `#FF5C6C` (강조 `#FFE49E`).

## 3. 성장 순간 이펙트

- **입자(`core/GrowthParticles.java`):** `assets/rpgmod/particles/`와 `textures/particle/`에 6종(`enhance_spark`, `breakthrough_ring`, `rune_infuse`, `rune_infuse_fire`, `rune_infuse_lightning`, `level_up`)을 등록한다. 룬 장착·해제·합성 시 룬 속성에 맞는 변형을 고르고, 전용 변형이 없으면 `rune_infuse` 기본 입자에 속성 색을 입힌다.
- **3D 효과 모델(`client/growth/GrowthModels.java`):** `assets/rpgmod/vfx/breakthrough_ring.json`, `level_up.json`을 0092의 `MobModelFile.parse`로 읽어 세상 속에 약 1초간 띄운다.
- **적용 대상과 동기화(`core/vfx/GrowthVfx.java`, `client/growth/GrowthWorldEffects.java`):** 강화 성공, 돌파(보랏빛 가루와 기존 소리 조합 다듬기 포함), 룬 장착·빼기, 룬 합성(결과 칸 `ui_slot_glow`/`ui_combine_flash`), 레벨 업(기존 `Notices.large`와 `RpgSounds.LEVEL_UP` 유지)에 적용하며, 반경 48블록 내 다른 플레이어에게도 보이게 전송한다.
- **개발용 재생 명령:** `/rpgmod vfx growth <enhance_spark|breakthrough_ring|rune_infuse|rune_infuse_fire|rune_infuse_lightning|rune_unequip|rune_combine|level_up>`.
- **임시 그림 도구:** 외부 첨부가 없어 `tools/vfx/build.py`가 임시 입자·3D 모델·UI 스프라이트 58개를 생성하고 `--check`로 일치 여부를 검사한다. 바닐라 텍스처와 새 소리 파일(`SoundEvents`)은 추가하지 않는다.

## 4. 확인한 것

- `tools/vfx/build.py --check`, JUnit(`GrowthVfxAssetsTest`), GameTest(`GrowthVfxGameTests`: 성공 시에만 제때 전송·거절 시 미전송·개발 명령 프로필 무변경), 클라이언트 캡처(`GrowthVfxClientTest`: 시안 5종 전체 장면·프레임 GIF·비교 시트·룬 창 빛남·세상 속 이펙트).
