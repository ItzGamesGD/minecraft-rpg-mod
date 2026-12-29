# 에셋 목록

모드가 쓰는 아이템, 몹, 이펙트, 아이콘의 id와 그림 상태를 적는 목록이다. 규칙은 결정 0018의 "에셋 규칙"과 `DESIGN.md` §6이다. 이 파일은 설계가 아니다. 무엇을 만들지는 `DESIGN.md`와 결정 기록에서 정한다.

## 상태

| 상태 | 뜻 |
|---|---|
| 바닐라 대체 | 자체 파일이 없고 바닐라 물건이 대신 선다 |
| 임시 | 스크립트가 만든 텍스처나 회색 모델이 있다 |
| 완성 | 진짜 텍스처나 모델로 바꿨다 |

새 id를 쓰기 시작하면 이 표에 한 줄을 더한다. 진짜 그림으로 바꾸면 같은 파일 이름으로 덮어쓰고 상태만 고친다. 바닐라(Mojang) 텍스처, 모델, 소리는 커밋하지 않는다.

## 목록

| id | 종류 | 상태 | 지금 대신 쓰는 것 | 쓰는 곳 |
|---|---|---|---|---|
| `rpgmod:swordsman_sword` | 아이템 (직업 무기) | 임시 | 철 검 + `custom_data` 표시, 모습은 아래의 검 그림 | 기사의 시작 무기 "모험가의 검" (결정 0017, 이름은 0020) |
| `rpgmod:iron_scrap` | 아이템 (강화 재료) | 바닐라 대체 | 철 조각 + `custom_data` 표시 | 모든 강화 단계 (결정 0024) |
| `rpgmod:item/swordsman_sword`, `swordsman_sword_cracked`, `swordsman_sword_fire_1`, `_fire_2`, `_lightning_1`, `_lightning_2` | 아이템 그림 (`textures/item`) | 임시 | `tools/icons/build.py`가 그린 그림 | 모험가의 검과 룬을 장착한 모습 (결정 0045, 0056) |
| `rpgmod:icon/dash_slash`, `area_slash`와 각각의 `_fire`, `_lightning` | 스킬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 화면 오른쪽 아래, 상태창 (결정 0045, 0049, 0056, 0065) |
| `rpgmod:icon/rune_fire_1`, `rune_fire_2`, `rune_lightning_1`, `rune_lightning_2` | 룬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 룬 보관함 (결정 0045, 0050) |
| `rpgmod:icon/gold`, `sapphire`, `crystal` (`_small`도) | 화폐 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림, 작은 것은 `tools/ui/build.py` | 지역 화폐 (결정 0045, 0051) |
| `rpgmod:icon/stat_*` | 스탯 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 체력, 공격, 방어, 마나, 체력과 마나 회복 (결정 0045) |
| `rpgmod:royal_smith`, `city_guard`(마을 경비병도), `village_chief`, `village_farmer` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 대장장이 (결정 0026), 수도 (결정 0029), 마을 (결정 0032) |
| `rpgmod:young_man` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 이장의 아들, 숲길의 청년 (결정 0057) |
| `rpgmod:mossear_goblin`, `oliveear_goblin`, `coinpouch_goblin` | 몹 | 완성 | 현서님이 준 Blockbench 모델 (`tools/mobs/source`). 소리는 바닐라 피글린 | 숲, 고블린의 소굴 (결정 0028) |
| `rpgmod:bandit` | 몹 | 임시 | 사람 몸 + `tools/skins/build.py`가 그린 스킨. 소리는 바닐라 변명자 | 산적 두목의 부하 (결정 0040) |
| `rpgmod:goblin_leader` | 보스 | 임시 | 현서님이 준 올리브귀 고블린 모델에 `tools/mobs/build.py`가 색을 어둡게 하고 보랏빛 돌을 박은 것. 소리는 바닐라 피글린 | 숲길의 첫 보스 (결정 0058) |
| `rpgmod:bandit_chief` | 보스 | 임시 | 사람 몸을 키운 모습 + `tools/skins/build.py`가 그린 스킨, 철 도끼. 소리는 바닐라 변명자. 3D 모델은 현서님이 맡기는 중 | 산적 두목 (결정 0038) |
| `rpgmod:health_potion` | 아이템 | 바닐라 대체 | 바닐라 물약 + 이름과 색 | 시작 장비, 상자, 이야기의 답례 (결정 0046, 0069) |
| 단단한 강철 | 재료 아이템 | 임시 | 앵무조개 껍데기에 철 주괴 모델을 씌움(철 주괴를 그대로 쓰면 바닐라 도전 과제가 뜬다) | 강화 재료 (결정 0051) |
| 웨이포인트 | 표시용 엔티티 | 임시 | 바닐라 블록(심층암, 석영, 금, 하늘색 유리, 바다 랜턴)을 줄이고 돌려서 씀 | 웨이포인트 (결정 0052) |
| 환전상 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 왕국의 환전상 (결정 0052) |
| `rpgmod:stoneclad_goblin` | 몹 | 임시 | 현서님이 준 올리브귀 고블린 모델에 `tools/mobs/build.py`가 회색 돌판과 보랏빛 줄을 입힌 것. 소리는 바닐라 피글린 | 지하 유적의 돌 갑옷 고블린 (결정 0070) |
| 순찰대장, 순찰대원 | 이야기의 사람 | 임시 | 기사와 수도 경비병의 스킨에 바닐라 무기와 방패 | 마을의 밤 (결정 0070) |
| 상인 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 수레를 모는 상인 (결정 0071) |
| 물약 상인 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림. 손에 든 병은 바닐라 드래곤의 숨결 | 왕국의 물약 상인 (결정 0077) |
| 상인의 수레 | 표시용 엔티티 | 임시 | 바닐라 블록(가문비나무, 통, 철, 자수정)을 줄이고 돌려서 쓰고, 바닐라 말이 끈다 | 끊긴 상인 길 (결정 0071) |
| `rpgmod:bandit_deputy` | 몹 | 임시 | 사람 몸을 1.18배로 키움 + `tools/skins/build.py`가 그린 스킨, 철 도끼. 소리는 바닐라 변명자 | 산적 부두목 (결정 0071) |
| `rpgmod:stone_mercenary` | 보스 | 임시 | 사람 몸을 1.22배로 키움 + `tools/skins/build.py`가 그린 스킨, 네더라이트 검. 돋아난 수정은 바닐라 자수정 군집 블록. 소리는 바닐라 변명자 | 돌에 물든 용병 (결정 0072) |
| 두건을 쓴 사람 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 돌을 사는 사람 (결정 0072) |
| `rpgmod:stonetouched_goblin` | 몹 | 임시 | 현서님이 준 올리브귀 고블린 모델에 `tools/mobs/build.py`가 보랏빛 돌을 돋게 한 것. 소리는 바닐라 피글린 | 돌이 돋은 고블린 (결정 0072) |
| 보랏빛 수정 | 재료 | 바닐라 대체 | 바닐라 자수정 조각 | 돌파 재료 (결정 0072) |
| `trading_stones` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 구조물 (바닐라 블록) | 거석의 원 (결정 0072) |
| `bandit_hideout` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 구조물 (바닐라 블록) | 산적의 은신처 (결정 0071) |
| `rpgmod:shade_wolf`, `stoneback_boar`, `one_eyed_wolf` | 몹 | 임시 | `tools/mobs/beasts.py`가 코드로 만든 모델과 그림. 소리는 바닐라 늑대와 호글린 | 마탑으로 가는 어두운 숲 (결정 0088) |
| `mage_apprentice`, `mage_apprentice_girl`, `mage_gardener`, `mage_elder`, `mage_elder_woman`, `mage_master` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 마탑의 마법사 (결정 0088, 0090) |
| `rpgmod:goblin_captain` | 몹 | 임시 | 올리브귀 고블린 모델을 1.45배로 키움. 소리도 고블린과 같음 | 고블린 대장 (결정 0053) |
| `goblin_hunting_ground` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 구조물 (바닐라 블록) | 고블린 사냥터 (결정 0053) |
| 길드 접수원 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 왕국의 길드 접수원 (결정 0054) |
| 던전 입구 | 표시용 엔티티 | 임시 | 바닐라 블록(석재 벽돌, 네더 차원문)을 줄이고 늘려서 씀 | 던전의 입구와 나가는 문 (결정 0055) |
| `test_dungeon_entry`, `hall`, `boss` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 방 (바닐라 블록) | 고블린 지하 유적 (결정 0055) |
| `training_ring` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 방 (바닐라 블록) | 왕국 훈련장의 안쪽 방 (결정 0063) |
| `rpgmod:sparring_knight` | 몹 | 임시 | 사람 몸 + 기사 NPC의 스킨, 철 검. 소리는 바닐라 변명자 | 기사의 시험 (결정 0063) |
| `rpgmod:panel`, `title`, `button*`, `inset`, `slot`, `pip*`, `arrow`, `bar*`, `hud_plate`, `banner`, `ring*`, `key`, `dot` | 창 그림 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 모든 모드 창 (결정 0024), 체력, 마나, 경험치 바 (결정 0046, 0048), HUD와 알림 (결정 0065) |
| `minecraft:hud/hotbar*` | 핫바 (`assets/minecraft/textures/gui/sprites/hud`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 핫바 그림을 대신함 (결정 0065) |
| `minecraft:container/inventory` | 인벤토리 창 (`assets/minecraft/textures/gui/container`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 인벤토리 창 그림을 대신함 (결정 0066) |
| `minecraft:container/generic_54`, `crafting_table` | 상자와 제작대 창 (`assets/minecraft/textures/gui/container`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 상자와 제작대 창 그림을 대신함 (결정 0074) |
| `MoveCues`의 `WARNING`, `DODGE`, `DODGED`, `GUARD`, `PARRIED`, `COUNTER`, `DAZED`, `ROAR`, `BROKEN`, `FINISHED` | 이펙트 | 바닐라 대체 | 바닐라 파티클. 소리는 아래의 `combat.*` | 회피, 패링, 공격 예고 (결정 0034), 보스 (결정 0038) |
| `Effect`의 `SLASH`, `WAVE`, `THRUST`, `SLAM`, `GLINT`, `HIT`, `HEAVY_HIT`, `PARRY`, `VANISH` | 이펙트 | 임시 | 그림 없이 코드로 그린 빛 (`client/combat/fight/FightEffects`) | 칼빛, 찌르기, 땅의 물결, 예고의 별, 타격, 패링, 사라짐 (결정 0082) |
| `GroundMark` | 이펙트 | 임시 | 그림 없이 코드로 그린 붉은 줄과 원 | 막을 수 없는 공격이 닿을 땅 (결정 0082) |
| 보스와 산적의 새 공격 동작 | 애니메이션 | 임시 | 사람 몸을 코드로 움직인 자세 (`client/combat/fight/Stances`) | 보스마다 다른 공격 (결정 0082) |
| 산적 두목의 습격 | 소리 | 바닐라 대체 | 순찰대의 뿔피리(염소 뿔). 검이 튕기는 소리는 `combat.parry` | 왕국으로 가는 길 (결정 0067) |
| 산적의 상자 | 블록 그림 | 바닐라 대체 | 상자 하나와 여는 소리. 편지와 보랏빛 돌은 글로만 나온다 | 산적의 공터 (결정 0068) |
| `rpgmod:duelist` | 몹 (E1 정예) | 바닐라 대체 | 위더 스켈레톤 + 돌 검 | E1 전투 실험 (PR #7) |
| `rpgmod:dash_slash` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | E1 전투 실험 (PR #7) |
| `rpgmod:area_slash` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |
| `rpgmod:heavy_strike` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |
| `props`의 소품 40개 (수레 짐, 방어벽, 구멍, 수정, 게시판, 깃발 등) | 표시용 엔티티 | 임시 | `tools/props/build.py`가 바닐라 블록을 줄이고 돌려서 만든 것 | 이야기가 보이는 세계 (결정 0081) |
| `peddler`, `peddler_robbed`, `hunter`, `hunter_hurt`, `patrolman_hurt`, `surveyor`, `courier` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 행상, 사냥꾼, 다친 순찰대원, 조사원, 심부름꾼 (결정 0081) |
| `combat.swing`, `swing_heavy`, `hit`, `hit_heavy`, `finisher`, `guard`, `parry`, `dodge`, `dodged`, `blocked`, `broken` | 소리 (`sounds/combat`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 휘두르기, 타격, 막기, 회피 (결정 0083) |
| `combat.warning_yellow`, `warning_red`, `smash`, `rise`, `heavy_step`, `vanish`, `axe_thrown`, `axe_caught` | 소리 (`sounds/combat`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 공격의 예고, 보스의 공격 (결정 0083) |
| `skill.dash`, `wave`, `gather`, `flames`, `blast`, `spark`, `thunder` | 소리 (`sounds/skill`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 스킬과 룬, 검기 (결정 0083) |
| `world.stone`, `quest.done`, `quest.level_up`, `ui.click` | 소리 (`sounds/world`, `quest`, `ui`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 보랏빛 돌, 완료와 레벨 업의 가락, 버튼 (결정 0083) |
| `music.village`, `music.kingdom`, `music.boss` | 음악 (`sounds/music`) | 임시 | `tools/sounds/build.py`가 만든 곡 | 숲속 마을, 왕국, 보스와 밤 습격 (결정 0083) |

구조물 `.nbt`는 코드로 만들어지므로(결정 0015) 여기에 넣지 않는다.
