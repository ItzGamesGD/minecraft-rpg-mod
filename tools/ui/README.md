# 창 그림 만들기

모드 창의 틀, 버튼, 칸, 보석을 코드로 그립니다(결정 0024). 결과는 `src/main/resources/assets/rpgmod/textures/gui/sprites/`에 들어가며 손으로 고치지 않습니다.

```
pip install numpy pillow
python tools/ui/build.py                      # 게임에 넣는 그림 (walnut)
python tools/ui/build.py --theme dwarf        # 다른 색으로
python tools/ui/build.py --preview out.png    # 세 가지 색 비교 그림만
```

- 재질마다 높이를 그리고 왼쪽 위에서 빛을 비춰, 재질의 색 4~6단계 중 하나로 칠합니다. 그래서 테두리, 못, 덩굴무늬의 빛 방향이 같고 정해진 색만 나옵니다.
- 1픽셀이 게임 화면의 GUI 1픽셀입니다. 글자, 아이템과 굵기가 같습니다.
- 틀과 버튼은 9조각으로 늘어납니다. 모서리는 그대로이고 변과 가운데는 반복됩니다. 테두리 값은 함께 나오는 `.mcmeta`에 있습니다.
- 새 색은 `THEMES`에 한 묶음을 더하면 됩니다. 새 그림은 그리는 함수를 만들어 `PIECES`에 넣습니다.
- 마인크래프트 원본 그림은 읽지도 베끼지도 않습니다.

그림을 다른 도구나 사람이 만들어도 같은 파일 이름으로 덮어쓰면 코드를 고치지 않고 바뀝니다.
