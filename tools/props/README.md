# 소품

이야기를 보여 주는 소품(수레, 울타리, 구덩이, 돌 따위)을 코드로 만듭니다(결정 0081). 결과는 `data/rpgmod/props/`에 들어가며 손으로 고치지 않습니다.

```
python3 tools/props/build.py            # 파일 쓰기
python3 tools/props/build.py --check    # 쓰지 않고 지금 파일과 같은지만 보기
```

- 소품은 바닐라의 블록과 아이템을 원하는 크기와 각도로 그린 것입니다(display entity). 건물의 블록은 바꾸지 않으며, 새 텍스처도 쓰지 않습니다.
- 새 소품은 `@prop`이 붙은 함수 하나입니다. 자리는 소품 바닥의 가운데에서 왼쪽, 위, 앞으로 잰 블록 수입니다.
- `wall`을 더하면 지나갈 수 없는 자리가 생깁니다. 돌려 놓아도 상자는 돌지 않으니, 긴 것은 여러 개로 나눕니다.
- 어디에 언제 놓이는지는 `data/rpgmod/sights/`가 정합니다. 어디에도 쓰지 않는 소품이 있으면 `SightFilesTest`가 실패합니다.
- 모두 한 번에 보려면 `-Drpgmod.sightview=true -Drpgmod.sightview.part=props`로 클라이언트 테스트를 돌립니다.
