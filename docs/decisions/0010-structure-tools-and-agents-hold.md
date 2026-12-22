# 0010. 구조물 도구(mcbuild, 블루프린트) 가져오기와 AGENTS.md 보류

- 날짜: 2026-12-22
- 상태: 확정

## 결정
현서님 요청(2026-12-22, "mcbuild랑 blueprints도 혹시 모르니 가져오고, agents md 본문은 일단 주석 달아서 게임 콘셉트가 확정되면 다시 검토하기로 하자")에 따라:

- MoreMinecrafts-Structure-Generator(main @ 7bd65ce)에서 `vendor/mcbuild/`(harrynull/mcbuild @ 34ce863 스냅샷, MIT)를 그대로 가져오고, 새로 받는 `vendor-mcbuild.yml`은 손으로만 돌리게(main 직접 푸시 없음) 바꾼다.
- 같은 repo의 승인된 고대 도시 모듈 블루프린트 10개를 `tools/structures/blueprints/examples/ancient-city/`에 참고용으로 둔다. 이 모드의 콘텐츠가 아니다.
- 고대 도시 전용 검사를 뺀 범용 렌더러 `tools/structures/render_blueprints.py`와, 블루프린트가 바뀐 PR에서 돌아가는 `structures.yml`을 더한다.
- `AGENTS.md` 본문은 주석으로 막고 맨 위에 보류 표시를 둔다. 게임 콘셉트가 확정되면 다시 검토한다. 그때까지 에이전트는 현서님 지시와 확정된 결정 기록을 따른다.

## 이유
구조물(허브, 마을, 보스 아레나)을 코드로 그리고 미리 보는 도구가 이미 있으니 다시 만들 필요가 없다. 에이전트 규칙은 콘셉트에 따라 달라질 수 있어 지금 굳히지 않는다.

## 남은 것
`.schem`을 모드 jar 안 `.nbt` 구조물로 바꾸는 경로는 허브 구조물 작업 때 정한다.
