# 몹 모델

`source/<id>.bbmodel`(Blockbench 원본)을 게임이 읽는 파일로 바꿉니다(결정 0028).

```
python tools/mobs/build.py
```

- 나오는 것: `assets/rpgmod/mobs/<id>.json`(뼈대, 큐브, 움직임)과 `textures/entity/<id>.png`. 손으로 고치지 않습니다.
- 큐브만 읽습니다. 면마다 다른 UV, 돌아간 큐브, 뼈대 묶음, 회전·이동 키프레임을 그대로 옮깁니다.
- 움직임 이름은 `run`, `attack`, `jump`입니다. 뼈대에는 `root`, `body`, `head`가 있어야 합니다. 원본의 다른 이름은 `NAMES`에서 맞춥니다.
- 뼈대나 움직임이 없는 원본은 `RIGS`에 큐브 이름으로 뼈대를 나누고 다른 몹의 움직임을 빌립니다(이끼귀 고블린).
