# 몹 모델

`source/<id>.bbmodel`(Blockbench 원본)을 게임이 읽는 파일로 바꿉니다(결정 0028).

```
pip install numpy pillow
python tools/mobs/build.py
```

- 나오는 것: `assets/rpgmod/mobs/<id>.json`(뼈대, 큐브, 움직임)과 `textures/entity/<id>.png`. 손으로 고치지 않습니다.
- 큐브만 읽습니다. 면마다 다른 UV, 돌아간 큐브, 뼈대 묶음, 회전·이동 키프레임을 그대로 옮깁니다.
- 움직임 이름은 `run`, `attack`, `jump`입니다. 뼈대에는 `root`, `body`, `head`가 있어야 합니다. 원본의 다른 이름은 `NAMES`에서 맞춥니다.
- 다른 몹으로 만드는 몹은 `FROM_OTHERS`에 적습니다. 고블린 우두머리는 전용 원본(`source/goblin_leader.bbmodel`)에 `STONES`가 보랏빛 돌을 박고, 돌만 그린 `_glow.png`는 어두운 곳에서도 빛납니다(결정 0058).
- 뼈대나 움직임이 없는 원본은 `RIGS`에 큐브 이름으로 뼈대를 나누고 다른 몹의 움직임을 빌립니다(이끼귀 고블린). 일부 움직임만 비어 있으면 `BORROW_MOVES`에서 빌립니다.
- `beasts.py`는 Blockbench 원본 없이 코드로 짐승 셋(그늘 늑대, 돌등 멧돼지, 외눈 늑대)의 모델과 그림을 만듭니다(결정 0088). `python tools/mobs/beasts.py`로 다시 만듭니다.
- `ruins.py`는 같은 방법으로 유적 지킴이와 타락한 엘프를 만듭니다(결정 0094). `python tools/mobs/ruins.py`로 다시 만듭니다. 엘프의 돌은 `stone_1`~`stone_3` 뼈대이고, 부서지면 게임이 그 뼈대를 감춥니다. 엘프의 자세는 움직임 파일이 아니라 `ElfModel`이 만듭니다.
- `orcs.py`는 같은 방법으로 오크 셋(방패병, 투창병, 백인장)과 백인장의 깃발을 만듭니다(결정 0091). `python tools/mobs/orcs.py`로 다시 만듭니다. 오크 전사(`orc_warrior`)는 `source/orc_warrior.bbmodel`을 `build.py`로 바꿉니다.
