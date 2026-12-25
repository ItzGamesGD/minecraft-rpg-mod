# NPC 스킨

NPC의 스킨을 코드로 그립니다(결정 0029). 결과는 `assets/rpgmod/textures/entity/npc/`에 들어가며 손으로 고치지 않습니다.

```
pip install numpy pillow
python tools/skins/build.py                    # 게임에 넣는 그림
python tools/skins/build.py --preview out.png  # 앞뒤 모습만 보기
```

- 64×64, 팔이 넓은(wide) 플레이어 모양입니다. 겉 레이어(모자, 겉옷, 소매, 바지)도 씁니다.
- `BOSSES`의 스킨은 한 단계 위 `textures/entity/`에 들어갑니다. 자기 모델이 오면 지웁니다(결정 0038).
- 새 사람은 함수 하나를 만들어 `PEOPLE`에 넣고, NPC JSON의 `skin`에 이름을 적습니다.
- 이름 없는 마을 사람(결정 0061)은 `citizen`에 옷, 머리, 모자를 골라 적은 것입니다. 표에 한 줄을 더하면 한 명이 늘어납니다.
- 무료 공유 사이트의 스킨은 쓰지 않습니다. CC0 표시가 붙어 있어도 만든 사람이 올린 것인지 확인할 수 없었습니다.
