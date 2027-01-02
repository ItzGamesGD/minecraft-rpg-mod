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
| `rpgmod:swordsman_sword` | 아이템 (직업 무기) | 완성 | 철 검 + `custom_data` 표시, 모습은 아래의 검 모델 | 기사의 시작 무기 "모험가의 검" (결정 0017, 이름은 0020) |
| `rpgmod:iron_scrap` | 아이템 (강화 재료) | 바닐라 대체 | 철 조각 + `custom_data` 표시 | 모든 강화 단계 (결정 0024) |
| `rpgmod:swordsman_sword`(E와 D), `swordsman_sword_cracked` | 아이템 모델 (`items`, `models/item`) | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`) | 모험가의 검 (결정 0092) |
| `rpgmod:rune_sword_fire`, `rune_sword_lightning`, `rune_sword_wind` | 아이템 모델 (`models/item`, `items`의 `swordsman_sword_<룬>_1`, `_2`) | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`). 검날의 이펙트는 코드가 그린다(`client/combat/fight/LivingBlade`, `BladeLook`) | 화염, 전기, 질풍 룬을 낀 검 (결정 0103) |
| `rpgmod:rune_sword_ice` | 아이템 모델 (같음) | 완성 | 제작자가 준 Blockbench 모델(서리날개)을 원화에 맞춰 다시 만든 것 (`tools/items/source`). 검날의 이펙트는 위와 같음 | 얼음 룬을 낀 검 (결정 0103) |
| `rpgmod:violet_stone` | 아이템 모델 | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`) | 보랏빛 돌 (결정 0092) |
| `rpgmod:knight_helmet` | 아이템과 입은 모습 (`worn`) | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`). 바탕은 가죽 투구, 방어력 없음 | 기사의 시작 장비, 직업 선택창 (결정 0092) |
| 기사의 흉갑, 각반 | 아이템과 입은 모습 (`worn`) | 바닐라 대체 | 가죽 흉갑과 가죽 바지에 바닐라 철 갑옷 모습 + `custom_data` 표시. 투구와 한 벌인 모델이 필요하다 | 기사의 시작 장비, 갑옷 성장 (결정 0096) |
| `rpgmod:core_goblin_horn`, `core_bandit_pauldron`, `core_stone_heart`, `core_broken_stone` | 갑옷에 달리는 장식 (`worn_cores`), 창의 그림 (`items`, `models/item`) | 완성 | `tools/items/cores.py`가 상자로 만든 모습 | 보스 핵 (결정 0100) |
| `rpgmod:paladin`, `rogue`, `paladin_mace`, `paladin_shield` | 입은 모습, 아이템 모델 | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`). 도적의 무기는 아직 바닐라 금 검 | 직업 선택창 (결정 0092) |
| `rpgmod:sky_sword` | 스킬에 나오는 물건의 모델 (`items`, `models/item`) | 임시 | `tools/items/skysword.py`가 상자로 만든 대검 | 하늘 대검 낙하 (결정 0101) |
| `rpgmod:icon/leap_smash`, `wide_sweep`, `sky_sword`, `dash_slash`, `area_slash`(지금 자리에는 없음)와 그 `_fire`, `_lightning`(지금 자리에는 없음), 룬 스킬의 `fire_1_thrust`처럼 룬과 이름을 붙인 24개 | 스킬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 화면 오른쪽 아래, 상태창 (결정 0045, 0049, 0056, 0065, 0102, 0103) |
| `rpgmod:icon/rune_fire_1`, `rune_fire_2`, `rune_lightning_1`, `rune_lightning_2`, `rune_wind_1`, `rune_wind_2`, `rune_ice_1`, `rune_ice_2` | 룬 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 룬 보관함 (결정 0045, 0050, 0103) |
| `rpgmod:icon/gold`, `sapphire`, `crystal` (`_small`도) | 화폐 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림, 작은 것은 `tools/ui/build.py` | 지역 화폐 (결정 0045, 0051) |
| `rpgmod:icon/stat_*` | 스탯 아이콘 (`textures/gui/sprites/icon`) | 임시 | `tools/icons/build.py`가 그린 그림 | 체력, 공격, 방어, 마나, 체력과 마나 회복 (결정 0045) |
| `rpgmod:royal_smith`, `city_guard`(마을 경비병도), `village_chief`, `village_farmer` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 대장장이 (결정 0026), 수도 (결정 0029), 마을 (결정 0032) |
| `rpgmod:young_man` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 이장의 아들, 숲길의 청년 (결정 0057) |
| `rpgmod:mossear_goblin`, `oliveear_goblin`, `coinpouch_goblin` | 몹 | 완성 | 현서님이 준 Blockbench 모델 (`tools/mobs/source`). 소리는 바닐라 피글린 | 숲, 고블린의 소굴 (결정 0028) |
| `rpgmod:bandit` | 몹 | 임시 | 사람 몸 + `tools/skins/build.py`가 그린 스킨. 소리는 바닐라 변명자 | 산적 두목의 부하 (결정 0040) |
| `rpgmod:goblin_leader` | 보스 | 완성 | 제작자가 준 Blockbench 모델(`tools/mobs/source`)에 `tools/mobs/build.py`가 보랏빛 돌을 박은 것. 달리기와 내려찍기는 고블린 대장의 움직임을 빌리고, 돌진은 코드가 그린다. 소리는 바닐라 피글린 | 숲길의 첫 보스 (결정 0058, 모습은 0113) |
| `rpgmod:bandit_chief` | 보스 | 임시 | 사람 몸을 키운 모습 + `tools/skins/build.py`가 그린 스킨, 철 도끼. 소리는 바닐라 변명자. 3D 모델은 현서님이 맡기는 중 | 산적 두목 (결정 0038) |
| `rpgmod:health_potion` | 아이템 | 바닐라 대체 | 바닐라 물약 + 이름과 색 | 시작 장비, 상자, 이야기의 답례 (결정 0046, 0069) |
| 단단한 강철 | 재료 아이템 | 임시 | 앵무조개 껍데기에 철 주괴 모델을 씌움(철 주괴를 그대로 쓰면 바닐라 도전 과제가 뜬다) | 강화 재료 (결정 0051) |
| `rpgmod:waypoint_base`, `_crystal`, `_core`, `_ring_outer`, `_ring_inner` | 표시용 엔티티 | 완성 | 제작자가 준 Blockbench 모델 (`tools/items/source`) | 웨이포인트 (결정 0052, 모습은 0092) |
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
| `rpgmod:orc_warrior` | 몹 | 완성 | 제작자가 준 Blockbench 모델(`tools/mobs/source`). 소리는 바닐라 피글린 야수 | 사파이어 채굴장 (결정 0091, 모습은 0113) |
| `rpgmod:orc_shield`, `orc_javelin`, `orc_centurion` | 몹 | 임시 | `tools/mobs/orcs.py`가 코드로 만든 모델과 그림. 달리기는 올리브귀 고블린의 움직임을 빌린다. 소리는 바닐라 피글린 야수 | 사파이어 채굴장 (결정 0091) |
| `rpgmod:orc_banner` | 몹 | 임시 | `tools/mobs/orcs.py`가 만든 깃발 | 백인장이 꽂는 깃발 (결정 0091) |
| `rpgmod:fallen_elf` | 보스 | 임시 | `tools/mobs/ruins.py`가 코드로 만든 모델과 그림. 던지는 돌은 바닐라 자수정 조각. 소리는 바닐라 환술사와 자수정 | 타락한 엘프 (결정 0094) |
| `rpgmod:ruin_keeper` | 몹 | 임시 | `tools/mobs/ruins.py`가 코드로 만든 모델과 그림 | 유적 지킴이 (결정 0094) |
| `rpgmod:ruin_goblin` | 몹 | 임시 | 제작자가 준 올리브귀 고블린 모델에 `tools/mobs/build.py`가 돌판을 두른 것. 소리는 바닐라 피글린 | 돌을 두른 고블린 (결정 0094) |
| `mage_apprentice`, `mage_apprentice_girl`, `mage_gardener`, `mage_elder`, `mage_elder_woman`, `mage_master` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 마탑의 마법사 (결정 0088, 0090) |
| `rpgmod:goblin_captain` | 몹 | 완성 | 제작자가 준 Blockbench 모델(`tools/mobs/source`). 소리는 고블린과 같음 | 고블린 대장 (결정 0053, 모습은 0113) |
| `goblin_hunting_ground` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 구조물 (바닐라 블록) | 고블린 사냥터 (결정 0053) |
| 길드 접수원 | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 왕국의 길드 접수원 (결정 0054) |
| 던전 입구 | 표시용 엔티티 | 임시 | 바닐라 블록(석재 벽돌, 네더 차원문)을 줄이고 늘려서 씀 | 던전의 입구와 나가는 문 (결정 0055) |
| `test_dungeon_entry`, `hall`, `boss` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 방 (바닐라 블록) | 고블린 지하 유적 (결정 0055) |
| `old_ruin_entry`, `hall`, `stones`, `spikes`, `heart` | 구조물 | 임시 | `tools/structures/rpg/ruin.py`가 만든 방 (바닐라 블록) | 고대 유적 (결정 0094) |
| `training_ring` | 구조물 | 임시 | `tools/structures/rpg/grounds.py`가 만든 방 (바닐라 블록) | 왕국 훈련장의 안쪽 방 (결정 0063) |
| `rpgmod:sparring_knight` | 몹 | 임시 | 사람 몸 + 기사 NPC의 스킨, 철 검. 소리는 바닐라 변명자 | 기사의 시험 (결정 0063) |
| `rpgmod:panel`, `title`, `button*`, `inset`, `slot`, `pip*`, `arrow`, `bar*`, `hud_plate`, `banner`, `ring*`, `key`, `dot` | 창 그림 (`textures/gui/sprites`) | 임시 | `tools/ui/build.py`가 그린 그림 | 모든 모드 창 (결정 0024), 체력, 마나, 경험치 바 (결정 0046, 0048), HUD와 알림 (결정 0065) |
| `minecraft:hud/hotbar*` | 핫바 (`assets/minecraft/textures/gui/sprites/hud`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 핫바 그림을 대신함 (결정 0065) |
| `minecraft:container/inventory` | 인벤토리 창 (`assets/minecraft/textures/gui/container`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 인벤토리 창 그림을 대신함 (결정 0066) |
| `minecraft:container/generic_54`, `crafting_table` | 상자와 제작대 창 (`assets/minecraft/textures/gui/container`) | 임시 | `tools/ui/build.py`가 그린 그림 | 게임의 상자와 제작대 창 그림을 대신함 (결정 0074) |
| `MoveCues`의 `WARNING`, `DODGE`, `DODGED`, `GUARD`, `PARRIED`, `COUNTER`, `DAZED`, `ROAR`, `BROKEN`, `FINISHED` | 이펙트 | 바닐라 대체 | 바닐라 파티클. 소리는 아래의 `combat.*` | 회피, 패링, 공격 예고 (결정 0034), 보스 (결정 0038) |
| `Effect`의 `SLASH`, `WAVE`, `THRUST`, `SLAM`, `GLINT`, `HIT`, `HEAVY_HIT`, `PARRY`, `VANISH` | 이펙트 | 임시 | 그림 없이 코드로 그린 빛 (`client/combat/fight/FightEffects`) | 칼빛, 찌르기, 땅의 물결, 예고의 별, 타격, 패링, 사라짐 (결정 0082) |
| `rpgmod:blade_`, `slash_`, `wide_slash_`, `burst_`, `counter_`, `finisher_`, `thrust_`, `rush_`, `trail_`, `ring_`에 `fire`, `lightning`, `wind`, `ice`를 붙인 그림과 룬 하나만의 그림 (`flame_fire`, `blaze_fire`, `cracks_fire`, `pop_lightning`, `web_lightning`, `gust_wind`, `mist_ice`, `crystal_ice` 등) | 이펙트 (`textures/effect`) | 임시 | `tools/effects/build.py`가 그린 그림 | 네 룬의 스킬과 평타, 검날의 불과 번개와 바람과 한기, 땅과 몸의 불, 굳거나 언 적 (결정 0102, 0103) |
| `GroundMark` | 이펙트 | 임시 | 그림 없이 코드로 그린 붉은 줄과 원 | 막을 수 없는 공격이 닿을 땅 (결정 0082) |
| 보스와 산적의 새 공격 동작 | 애니메이션 | 임시 | 사람 몸을 코드로 움직인 자세 (`client/combat/fight/Stances`) | 보스마다 다른 공격 (결정 0082) |
| 산적 두목의 습격 | 소리 | 바닐라 대체 | 순찰대의 뿔피리(염소 뿔). 검이 튕기는 소리는 `combat.parry` | 왕국으로 가는 길 (결정 0067) |
| 산적의 상자 | 블록 그림 | 바닐라 대체 | 상자 하나와 여는 소리. 편지와 보랏빛 돌은 글로만 나온다 | 산적의 공터 (결정 0068) |
| `rpgmod:duelist` | 몹 (E1 정예) | 바닐라 대체 | 위더 스켈레톤 + 돌 검 | E1 전투 실험 (PR #7) |
| `rpgmod:heavy_strike` | 스킬 아이콘 | 바닐라 대체 | 아이콘 없음 | 기사 스킬 (E1) |
| `foreman`, `miner_boy`, `farmer_woman` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 광부 반장, 막내 광부, 농부 (결정 0091) |
| `props`의 소품 63개 (수레 짐, 방어벽, 구멍, 수정, 게시판, 깃발 등) | 표시용 엔티티 | 임시 | `tools/props/build.py`가 바닐라 블록을 줄이고 돌려서 만든 것 | 이야기가 보이는 세계 (결정 0081) |
| `peddler`, `peddler_robbed`, `hunter`, `hunter_hurt`, `patrolman_hurt`, `surveyor`, `courier` | NPC 스킨 (`textures/entity/npc`) | 임시 | `tools/skins/build.py`가 그린 그림 | 행상, 사냥꾼, 다친 순찰대원, 조사원, 심부름꾼 (결정 0081) |
| `combat.swing`, `swing_heavy`, `hit`, `hit_heavy`, `finisher`, `guard`, `parry`, `dodge`, `dodged`, `blocked`, `broken` | 소리 (`sounds/combat`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 휘두르기, 타격, 막기, 회피 (결정 0083) |
| `combat.warning_yellow`, `warning_red`, `smash`, `rise`, `heavy_step`, `vanish`, `axe_thrown`, `axe_caught` | 소리 (`sounds/combat`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 공격의 예고, 보스의 공격 (결정 0083) |
| `skill.dash`, `wave`, `gather`, `flames`, `blast`, `spark`, `thunder`, `kindle`, `gust`, `whirlwind`, `freeze`, `shatter` | 소리 (`sounds/skill`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 스킬과 룬, 검기 (결정 0083, 0102, 0103) |
| `world.stone`, `quest.done`, `quest.level_up`, `ui.click` | 소리 (`sounds/world`, `quest`, `ui`) | 임시 | `tools/sounds/build.py`가 만든 소리 | 보랏빛 돌, 완료와 레벨 업의 가락, 버튼 (결정 0083) |
| `music.village`, `music.kingdom`, `music.hunt`, `music.boss` | 음악 (`sounds/music`) | 임시 | `tools/sounds/build.py`가 만든 곡 | 숲속 마을, 왕국, 보스와 밤 습격 (결정 0083), 사냥터 (결정 0104) |
| `rpgmod:enhance_spark`, `breakthrough_ring`, `rune_infuse`, `rune_infuse_fire`, `rune_infuse_lightning`, `rune_infuse_wind`, `rune_infuse_ice`, `level_up` | 입자 (`particles`, `textures/particle`) | 임시 | `tools/vfx/build.py`가 그린 6프레임 임시 그림 (`core/GrowthParticles`) | 강화 성공, 돌파, 룬 장착·해제·합성, 레벨 업 (결정 0093, 0103) |
| `rpgmod:vfx/breakthrough_ring`, `vfx/level_up` | 3D 효과 모델 (`vfx`, `textures/vfx`) | 임시 | `tools/vfx/build.py`가 만든 큐브 모델과 텍스처 (`client/growth/GrowthModels`) | 돌파 고리, 레벨 업 빛기둥 (결정 0093) |
| `rpgmod:vfx/ui_slot_glow`, `vfx/ui_combine_flash` | UI 이펙트 스프라이트 (`textures/gui/sprites/vfx`) | 임시 | `tools/vfx/build.py`가 그린 임시 그림 | 룬 장착·합성 빛남 연출 (결정 0093) |
| `forge/forge_bg`, `panel`(9분할), `title_bar`, `anvil`, `button_enhance*`, `button_break*`, `emblem`, `gem_empty`, `gem_filled` | 룬 대장간 UI 그림 (`textures/gui/sprites/forge`) | 작업본 | 세션 내 AI 이미지 생성으로 제작해 긴 변 1024px 이하 투명/배경 처리 후 배치(원본 미커밋) | 전체 화면 룬 대장간 강화 창 본체 (결정 0093) |
| `forge/ring1`, `ring2`, `vfx_pillar` | 룬 대장간 더하기 섞기 텍스처 (`textures/gui/forge`) | 작업본 | 세션 내 AI 이미지 생성(검정 배경→휘도 알파 RGBA, 512px/682px) | 바닥 마법진 1·2겹, 돌파 빛기둥 (결정 0093) |
| `forge/ring3`, `circle_core`, `vfx_sparks`, `vfx_flash`, `hammer_strike`, `ember_soft` | 룬 대장간 더하기 섞기 텍스처 (`textures/gui/forge`) | 임시 | `tools/vfx/build.py`가 2배 슈퍼샘플링+다단 가우시안 블룸으로 그린 512px/128px 임시 그림 | 바닥 마법진 3겹·중심, 불티·섬광·빛 망치·불씨 (결정 0093) |

### 등급 색 (임시)

룬 대장간 강화 창과 성장 이펙트에서 쓰는 E~S 등급 색이다 (`GrowthVfx.GRADE_COLORS`, `ForgeGrade`, 결정 0093). 제작자가 확정하기 전까지 **임시** 값이다.

| 등급 | 상태 | 기본 색 (RGB) | 어두운 배경 (RGB) | 강조 색 (RGB) | 느낌 |
|---|---|---|---|---|---|
| E | 임시 | `#B8BFC8` | `#2F3540` | `#E6EBF2` | 차가운 철·은회색 |
| D | 임시 | `#5EE082` | `#123822` | `#B8F8CC` | 선명한 비취 초록 |
| C | 임시 | `#4EA8FF` | `#102C4F` | `#B8E0FF` | 사파이어 하늘파랑 |
| B | 임시 | `#C07BFF` | `#331654` | `#E8CAFF` | 자수정 보라 |
| A | 임시 | `#FFC847` | `#4D3208` | `#FFF2B6` | 찬란한 태양 금빛 |
| S | 임시 | `#FF5C6C` | `#4F101D` | `#FFE49E` | 신화 홍옥과 샴페인 금빛 |

구조물 `.nbt`는 코드로 만들어지므로(결정 0015) 여기에 넣지 않는다.

## 바꿀 순서 (제안)

2026-12-29에 코드와 게임 화면을 보고 조사했다. 위의 표에서 "임시"와 "바닐라 대체"인 것 가운데 눈에 많이 띄는 것부터 적는다. 순서는 제안이다.

![지금 모습](../자료/디자인-작업/모델과-이펙트-바꿀-곳.jpg)

### 모델

| 순서 | 무엇 | 지금 모습 | 필요한 것 |
|---|---|---|---|
| 1 | 모험가의 검 | **바꿈** (0092) | 룬의 불꽃과 번개는 아직 스크립트가 그린 것 |
| 2 | 오크 네 종류 (0091) | 전사는 **바꿈** (0113). 나머지 셋은 코드로 만든 임시 모델 | 몸 하나에 무기와 갑옷만 다르게: 방패병, 투창병, 백인장 |
| 3 | 돌에 물든 용병 | 사람 몸을 키움. 검은 네더라이트 검, 돌은 자수정 블록 | 갑옷 입은 검사. 2단계에 몸에서 돋는 마석, 전용 대검 |
| 4 | 고블린 우두머리 | **바꿈** (0113) | 전용 달리기, 내려찍기, 돌진 움직임 |
| 5 | 돌 갑옷 고블린 | 올리브귀 고블린에 돌무늬를 칠함 | 몸과 따로 떨어져 깨지는 돌 갑옷 |
| 6 | 고블린 대장 | **바꿈** (0113) | 없음 |
| 7 | 산적, 산적 부두목 | 사람 몸에 스킨 | 전용 몸. 급하지 않다 |
| 8 | 돌이 돋은 고블린 | 올리브귀 고블린에 보랏빛 돌을 박음 | 5번의 돌 갑옷과 다르게, 몸을 뚫고 자란 마석 |
| 9 | 그늘 늑대, 돌등 멧돼지, 외눈 늑대 | 코드로 만든 임시 모델. 화면에서 어색하지는 않다 | 급하지 않다. 외눈 늑대는 크기 말고도 다른 점 |
| 10 | 백인장의 깃발 | 코드로 만든 임시 모델 | 2번과 함께 만들면 된다 |
| 11 | 시험 상대 기사 | 사람 몸에 기사 스킨 | 급하지 않다 |
| 12 | 타락한 엘프 (0094) | 코드로 만든 임시 모델. 두건, 지팡이, 몸에 돋은 돌 셋 | 세 돌이 따로 떨어지는 몸, 두건을 벗은 얼굴 |
| 13 | 유적 지킴이 (0094) | 코드로 만든 임시 모델 | 앞은 단단하고 등에 돌이 박힌 석상 |
| 보류 | 산적 두목 | 사람 몸에 스킨 | 제작자가 맡긴 모델을 기다린다 |

- **그대로 두어도 되는 것:** 고블린 세 종류(이끼귀, 올리브귀, 동전주머니)는 정식 모델이다. 마을과 왕국 사람은 스킨으로 충분하다.
- **아직 아무것도 없는 것:** 오크 대장, 엘프의 여왕. 이야기가 거기까지 가면 필요하다.
- **바닐라 물건이 대신 서는 것:** 철 조각, 단단한 강철, 물약, 보랏빛 수정, 적이 드는 도끼와 검, 날아가는 투창. 수레와 웨이포인트, 던전 입구는 여유가 있을 때 바꾼다.

### 이펙트

| 순서 | 무엇 | 지금 모습 | 필요한 것 |
|---|---|---|---|
| 1 | 마석 (솟는 돌, 깨지는 돌, 돋는 돌) | 자수정 블록과 마녀의 분홍 × 가루 | 솟아오르는 마석, 깨지는 조각, 보랏빛 기운. 이야기의 중심이라 가장 급하다 |
| 2 | 룬 스킬에 섞인 바닐라 가루 | 없앴다(결정 0102). 새 스킬은 바닐라 가루를 쓰지 않는다 | 끝 |
| 3 | 검기 | 코드로 그린 빛에 파란 바닐라 별 | 날아가는 검기. 룬이 없을 때, 불, 번개 |
| 4 | 돌파와 강화 성공 | 소리와 글뿐이다 | 검에 빛이 감기는 장면. 돌파는 더 크게 |
| 5 | 레벨 업 | 글과 소리뿐이다 | 몸을 감싸고 오르는 빛 |
| 6 | 싸움의 신호 | 예고와 부추김은 주민의 화난 표시, 그로기는 전기 가루 | 예고, 부추김, 그로기, 회피 성공의 전용 표시 |
| 7 | 고블린과 짐승의 공격 | 모두 같은 모양의 빛에 색만 다르다 | 할퀴기, 물어뜯기, 도끼 자국 |
| 8 | 웨이포인트, 던전 문, 인챈트 | 바닐라 가루와 구름 | 하늘빛 이동, 문 열림, 인챈트가 듣는 순간 |

- **그대로 두는 것:** 룬이 없을 때의 기본 베기(제작자가 지금이 좋다고 함), 붉은 땅 예고, 패링의 둥근 빛.

### 파일을 받을 때의 형식

- **몹 모델:** Blockbench 원본(`.bbmodel`). 큐브만 쓰고 텍스처는 128×128 이하. 뼈대에 `root`, `body`, `head`가 있고 움직임은 `run`, `attack`, `jump`. 올리브귀 고블린 파일과 같은 방식이면 `tools/mobs/build.py`가 그대로 읽는다. 보스는 큰 공격마다 움직임이 하나씩 더 있으면 좋다.
- **이펙트:** 배경이 투명한 PNG. 같은 크기의 프레임 6~8장을 옆으로 이어 붙인 한 장. 한 프레임은 큰 베기 224×224, 작은 타격 96×96이나 112×112 정도다.
