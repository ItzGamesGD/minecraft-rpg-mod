# Minecraft RPG mod 설계 문서

이 문서는 하나만 두고 항상 최신으로 고쳐 씁니다 (결정 0005). 왜 그렇게 정했는지는 `docs/decisions/`에 남깁니다. 어떤 문서가 권한인지는 `docs/AUTHORITY_INDEX.md`, 에이전트 규칙은 `AGENTS.md`를 봅니다.

- 상태: 0단계 (뼈대). 게임플레이 구현 없음.
- 표시 이름: Minecraft RPG mod (컨셉 확정 전 임시). mod id `rpgmod`는 이름이 바뀌어도 유지.
- 라이선스: MIT (결정 0008).

## 1. 목표

오픈월드 액션 RPG 마인크래프트 Fabric 모드. 참고작은 원신, 명조, Silverpalace.

강제 경로는 최소로 두고, 플레이어가 야생을 탐험하다 NPC와 몹을 만나며 진행합니다.

## 2. MoreMinecrafts에서 얻은 반성점

- 자율성이 크면 콘텐츠가 금방 바닥나고, 결국 콘텐츠 "양" 위주로 개발하게 된다.
- 그래서 이번에는 지역 하나를 끝까지 재밌게 만든 뒤에만 넓힌다 (결정 0006의 재미 관문).
- 세션끼리 같은 기능을 다르게 만드는 일을 막기 위해 세션 운용 규칙을 둔다 (결정 0007).
- 프롬프트 파일이 쌓이지 않게, 설계는 이 문서 하나와 번호 붙은 결정 기록으로만 관리한다 (결정 0005).

## 3. 세계 구조

- **허브:** 모드 전용 차원(void 또는 flat). 처음 들어갈 때 jar에 들어 있는 `.nbt` 구조물을 배치. 설정은 JSON config.
- **구역 레지스트리:** 월드 SavedData에 구역 id → 범위, 종류, 티어를 저장 (`zone` 패키지).
- **마을:** 고정 좌표 마을. 바닐라 마을은 끄는 쪽을 추천 (미확정).
- **지역 레벨:** 구역마다 레벨이 있어 몹, 보상, 권장 장비가 따라감 (`level` 패키지).
- **웨이포인트:** 공명탑 방식, 활성화하면 이동 가능 (`waypoint` 패키지).

## 4. 콘텐츠 후보

| 후보 | 패키지 |
|---|---|
| 직업과 스킬 트리 | `combat` |
| 지역 보스 재료로 하는 대장간 돌파 | `gear` |
| NPC | `npc` |
| 퀘스트 (메인, 발견, 길드 일일) | `quest` |
| 지역 레벨 사냥터와 정예 캠프 | `level`, `combat` |
| 필드 보스 | `combat` |

후보일 뿐이며, 무엇을 넣을지는 1단계에서 지역 하나로 시험해 보고 정합니다.

## 5. 코드 구조

- 단일 Gradle 모듈, 기능별 패키지: `core`, `zone`, `level`, `waypoint`, `npc`, `quest`, `combat`, `gear` (결정 0003).
- 기능 패키지는 `core`와 자기 자신만 import. 서로 필요한 기능은 `core`에 인터페이스를 두고 `RpgServices`에 등록해서 씀. Gradle 작업 `validatePackageBoundaries`가 어기면 빌드를 실패시킴.
- 기능 패키지마다 `RpgModule` 하나. 새 기능은 `RpgModules.all()`에 한 줄 추가.

## 6. 데이터

- 콘텐츠는 datapack JSON, 코드는 엔진만 (결정 0004).
- 예약된 폴더 (`core/RpgContent.java`): `data/rpgmod/zones`, `region_levels`, `waypoints`, `npcs`, `quests`, `smithing`.
- 검증: Gradle `validateResourceJson`(모든 JSON 파싱)과 GameTest `SkeletonGameTests.contentJsonLoadsAsObjects`(실제 서버가 읽은 JSON 확인). 폴더별 스키마 검사는 그 폴더를 읽는 엔진을 만들 때 추가.

## 7. 단계

0. 뼈대: repo, CI, 패키지 구조, 이 문서. ← 지금
1. 한 지역 완성: 구역 레지스트리, 지역 레벨, 웨이포인트 하나, 마을 하나, 정예 캠프, 필드 보스.
2. **재미 관문:** 직접 플레이해서 재밌다고 판단될 때만 다음 지역으로.

## 8. 아직 정하지 않은 것

- 바닐라 마을 끄기 여부
- 허브 차원을 void로 할지 flat으로 할지
