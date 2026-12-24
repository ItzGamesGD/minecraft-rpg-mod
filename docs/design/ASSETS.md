# 에셋 목록

모드가 쓰는 아이템, 몹, 이펙트, 아이콘의 id와 그림 상태를 적는 목록이다. 규칙은 결정 0018의 "에셋 규칙"과 `DESIGN.md` §6이다. 이 파일은 설계가 아니다. 무엇을 만들지는 `DESIGN.md`와 결정 기록에서 정한다.

## 상태

| 상태 | 뜻 |
|---|---|
| 바닐라 대체 | 자체 파일이 없고 바닐라 물건이 대신 선다 |
| 임시 | 스크립트가 만든 텍스처나 회색 모델이 있다 |
| 완성 | 진짜 텍스처나 모델로 바꿨다 |

새 id를 쓰기 시작하면 이 표에 한 줄을 더한다. 진짜 그림으로 바꾸면 같은 파일 이름으로 덮어쓰고 상태만 고친다. 바닐라(Mojang) 텍스처와 모델은 커밋하지 않는다.

## 목록

| id | 종류 | 상태 | 지금 대신 쓰는 것 | 쓰는 곳 |
|---|---|---|---|---|
| `rpgmod:swordsman_sword` | 아이템 (직업 무기) | 바닐라 대체 | 철 검 + `custom_data` 표시 | 기사의 시작 무기 "모험가의 검" (결정 0017, 이름은 0020) |
| `rpgmod:iron_scrap` | 아이템 (강화 재료) | 바닐라 대체 | 철 조각 + `custom_data` 표시 | 모든 강화 단계 (결정 0024) |
| `rpgmod:item/swordsman_sword`, `swordsman_sword_fire_1`, `_fire_2`, `_lightning_1`, `_lightning_2` | 아이템 그림 (`textures/item`) | 임시 | `tools/icons/build.py`가 그린 그림. 아직 게임에 연결하지 않음 | 모험가의 검과 룬을 장착한 모습 (결정 0045) |
| `rpgmod:icon/dash_slash`, `area_slash` | 스킬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림. 아직 게임에 연결하지 않음 | 기사 스킬 (결정 0045) |
| `rpgmod:icon/rune_fire_1`, `rune_fire_2`, `rune_lightning_1`, `rune_lightning_2` | 룬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림. 아직 게임에 연결하지 않음 | 룬 (결정 0045) |
| `rpgmod:icon/gold`, `sapphire`, `crystal` | 화폐 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림. 아직 게임에 연결하지 않음 | 지역 화폐 (결정 0045) |
| `rpgmod:icon/stat_*` | 스탯 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림. 아직 게임에 연결하지 않음 | 체력, 공격, 방어, 마나, 체력과 마나 회복 (결정 0045) |
| `rpgmod:royal_smith`, `city_guard`(마을 경비병도), `village_chief`, `village_farmer` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 대장장이 (결정 0026), 수도 (결정 0029), 마을 (결정 0032) |
| `rpgmod:mossear_goblin`, `oliveear_goblin`, `coinpouch_goblin` | 몹 | 완성 | 현서님이 준 Blockbench 모델 (`tools/mobs/source`). 소리는 바닐라 피글린 | 숲, 고블린의 소굴 (결정 0028) |
| `rpgmod:bandit` | 몹 | 임시 | 사람 몸 + `tools/skins/build.py`가 그린 스킨. 소리는 바닐라 변명자 | 산적 두목의 부하 (결정 0040) |
| `rpgmod:bandit_chief` | 보스 | 임시 | 사람 몸을 키운 모습 + `tools/skins/build.py`가 그린 스킨, 철 도끼. 소리는 바닐라 변명자. 3D 모델은 현서님이 맡기는 중 | 산적 두목 (결정 0038) |
| `rpgmod:health_potion` | 아이템 | 바닐라 대체 | 바닐라 물약 + 이름과 색 | 시작 장비, 상자 (결정 0046) |
| `rpgmod:skill_*` | 스킬 아이콘 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 핫바 옆, 상태창 (결정 0049) |
| `rpgmod:rune_*` | 룬 아이콘 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 룬 보관함 (결정 0050) |
| 룬을 장착한 무기 | 아이템 모델 | 임시 | 바닐라 금 검과 다이아몬드 검을 가리키기만 함 | 화염, 전기 (결정 0050) |
| `rpgmod:sapphire`, `rpgmod:crystal` (`_small`도) | 화폐 아이콘 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 화폐 (결정 0051) |
| 단단한 강철 | 재료 아이템 | 임시 | 앵무조개 껍데기에 철 주괴 모델을 씌움(철 주괴를 그대로 쓰면 바닐라 도전 과제가 뜬다) | 강화 재료 (결정 0051) |
| 웨이포인트 | 표시용 엔티티 | 임시 | 바닐라 블록(심층암, 석영, 금, 하늘색 유리, 바다 랜턴)을 줄이고 돌려서 씀 | 웨이포인트 (결정 0052) |
| 환전상 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 왕국의 환전상 (결정 0052) |
| `rpgmod:goblin_captain` | 몹 | 임시 | 올리브귀 고블린 모델을 1.45배로 키움. 소리도 고블린과 같음 | 고블린 대장 (결정 0053) |
| `goblin_hunting_ground` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 구조물 (바닐라 블록) | 고블린 사냥터 (결정 0053) |
| 길드 접수원 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 왕국의 길드 접수원 (결정 0054) |
| 던전 입구 | 표시용 엔티티 | 임시 | 바닐라 블록(석재 벽돌, 네더 차원문)을 줄이고 늘려서 씀 | 던전의 입구와 나가는 문 (결정 0055) |
| `test_dungeon_entry`, `hall`, `boss` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 방 (바닐라 블록) | 고블린 지하 유적 (결정 0055) |
| `rpgmod:panel`, `title`, `button*`, `inset`, `slot`, `pip*`, `arrow`, `coin*`, `bar*` | 창 그림 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 모든 모드 창 (결정 0024), 체력, 마나, 경험치 바 (결정 0046, 0048) |
| `MoveCues`의 `WARNING`, `DODGE`, `DODGED`, `GUARD`, `PARRIED`, `COUNTER`, `DAZED`, `ROAR`, `BROKEN` | 소리와 이펙트 | 바닐라 대체 | 바닐라 소리와 파티클 | 회피, 패링, 공격 예고 (결정 0034), 보스 (결정 0038) |
| `rpgmod:duelist` | 몹 (E1 정예) | 바닐라 대체 | 위더 스켈레톤 + 돌 검 | E1 전투 실험 (PR #7) |
| `rpgmod:dash_slash` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |
| `rpgmod:area_slash` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |
| `rpgmod:heavy_strike` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |

구조물 `.nbt`는 코드로 만들어지므로(결정 0015) 여기에 넣지 않는다.
