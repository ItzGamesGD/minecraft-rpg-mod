# 0004. 콘텐츠는 datapack JSON

- 날짜: 2026-12-22
- 상태: 확정

## 결정
지역, 몹 레벨, 웨이포인트, NPC, 퀘스트, 대장간 레시피는 전부 datapack JSON(`data/rpgmod/...`)으로 두고, 코드는 그것을 읽어 동작시키는 엔진만 맡는다.
JSON이 깨지면 CI가 잡는다: Gradle `validateResourceJson`이 모든 JSON을 파싱하고, GameTest가 서버가 실제로 읽은 JSON을 확인한다.

## 이유
콘텐츠를 늘릴 때 코드를 고치지 않아도 되고, 잘못된 데이터가 게임까지 가기 전에 막힌다.
