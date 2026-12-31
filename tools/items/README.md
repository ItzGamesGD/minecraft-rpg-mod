# 아이템 모델 만들기

무기, 방어구, 마계 마석, 웨이포인트의 Blockbench 파일을 게임이 읽는 모델로 바꿉니다(결정 0092). 결과는 손으로 고치지 않습니다.

```
pip install numpy pillow
python tools/items/build.py
```

원본은 `source/`에 있습니다. 모습을 바꾸려면 Blockbench로 원본을 고쳐 같은 이름으로 덮어쓰고 다시 돌립니다.

| 원본 | 결과 | 자리 |
|---|---|---|
| `swordsman_sword`, `_ascended`, `_cracked` | E, D, 금이 간 검 | `assets/rpgmod/items`, `models/item`, `textures/item` |
| `rune_sword_fire`, `_lightning`, `_wind`, `_ice` | 룬을 낀 검(결정 0103). D의 검(`_ascended`)은 같은 모델을 12% 키운 것 | 같음 |
| `violet_stone`, `paladin_mace`, `paladin_shield` | 손에 드는 것 | 같음 |
| `waypoint` | 받침, 수정, 속, 고리 둘. 따로 움직여야 해서 나눈다 | 같음 |
| `knight`, `paladin`, `rogue` | 몸에 입은 모습. 기사의 투구는 손에 드는 모습도 만든다 | `assets/rpgmod/worn`, `textures/entity/worn` |

- **D 등급의 검**은 같은 아이템입니다. `custom_model_data`의 첫 숫자가 1이면 긴 검이 나옵니다.
- **룬 검의 날에서 움직이는 불, 번개, 바람, 한기**는 여기에서 만들지 않습니다. 아이템의 `rpgmod:living_blade`가 게임에서 그립니다(`client/combat/fight/BladeLook`). 그림은 `tools/effects`가 만듭니다.
- **얼음 검**은 받은 원본이 없어 `python tools/items/ice_sword.py`가 `source/rune_sword_ice.bbmodel`을 만듭니다. 새 원본을 받으면 그 파일을 덮어쓰고 이 스크립트는 지웁니다.
- **손에 쥔 모습:** 검과 철퇴는 `GRIPS`에 적은 손잡이 높이와 크기로 스크립트가 계산합니다. 손잡이 가운데가 주먹에 오고, 끝은 앞을, 날(+x 쪽)은 베는 쪽을 향합니다. 방향은 `GRIP_SEEN` 하나로 모두 같이 바뀝니다. 1인칭 방향을 바꾸면 `client/combat/fight/HeldCut`의 `REST`도 같은 값으로 바꿉니다. 나머지는 Blockbench의 Display 값을 그대로 쓰고, 조준점을 가리는 것만 `SMALLER`에서 1인칭 크기를 줄입니다.
- **입은 모습**은 `client/gear/WornArmor`가 몸에 겹쳐 그립니다. 아이템의 `minecraft:equippable`에 `"asset_id": "rpgmod:knight"`처럼 적으면 됩니다.
- 게임 화면은 `-Drpgmod.itemview=true`로 돌리는 `ItemViewClientTest`가 찍습니다. `-Drpgmod.itemview.part=hold`는 쥔 모습만 옆, 앞, 뒤, 1인칭, 휘두르는 중으로 찍습니다.
- 마인크래프트 원본 그림은 읽지도 베끼지도 않습니다.

## 보스 핵의 장식

`python tools/items/skysword.py`는 하늘 대검 낙하 스킬(결정 0101)의 대검을 상자로 만듭니다. 결과는 `models/item/sky_sword.json`, `items/sky_sword.json`, `textures/item/sky_sword.png`입니다. 게임 화면은 `-Drpgmod.skillview=true`로 찍습니다.

`python tools/items/cores.py`는 원본 파일 없이 보스 핵 네 가지의 모습을 만듭니다(결정 0100). 모양은 스크립트 안에 상자로 적혀 있습니다. 결과는 갑옷에 겹쳐 그리는 `assets/rpgmod/worn_cores`, 창에 나오는 `models/item/core_<핵>.json`과 `items`, 함께 쓰는 그림 두 장입니다. 게임 화면은 `-Drpgmod.growthview=true -Drpgmod.growthview.part=ornaments`로 찍습니다.
