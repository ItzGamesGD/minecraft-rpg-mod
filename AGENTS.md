# AGENTS.md

이 repo에서 일하는 코딩 에이전트를 위한 규칙입니다.

1. 시작 전에 `docs/design/DESIGN.md`와 `docs/decisions/`를 읽는다. 무엇을 만들지(WHAT)는 사람이 정하고, 어떻게(HOW)는 에이전트가 정한다. 문서에 없는 게임플레이 결정이 필요하면 멈추고 묻는다.
2. 세션 하나 = 브랜치 하나 = PR 하나. 맡은 기능 패키지 밖은 고치지 않는다 (결정 0007). 병합은 하지 않는다.
3. 기능 패키지는 `core`와 자기 자신만 import한다. 다른 기능이 필요하면 `core`에 인터페이스를 두고 `RpgServices`로 쓴다 (결정 0003).
4. 콘텐츠는 `data/rpgmod/...` JSON으로 만든다. 엔진을 만들면 그 폴더의 스키마 검사를 GameTest에 추가한다 (결정 0004).
5. 설계가 바뀌면 `DESIGN.md`를 고치고, 새 결정은 다음 번호의 결정 기록으로 남긴다. 프롬프트·보고서 파일을 repo에 남기지 않는다 (결정 0005).
6. PR 전에 `./gradlew clean test build compileGametestJava runGameTest`가 통과해야 한다.
