# 0008. MIT 라이선스와 MoreMinecrafts 운영 규칙 가져오기

- 날짜: 2026-12-22
- 상태: 확정

## 결정
제작자 요청(2026-12-22, "기존 repo에서 끌어올 수 있으면 그게 좋을 것 같은데")에 따라 MoreMinecrafts-Beta(main @ 953d85a)에서 다음을 가져와 이 프로젝트에 맞게 고친다.

- `LICENSE`: MoreMinecrafts와 같은 MIT (Copyright (c) 2026 ItzGamesGD). `fabric.mod.json`의 `license`도 `MIT`.
- `AGENTS.md`: MoreMinecrafts의 에이전트 규칙(WHAT=사람, HOW=에이전트, STOP & ASK, 수리 3회 제한, 완료 보고 형식)을 그대로 쓰고, 권한 문서 경로와 이 repo 전용 규칙(§10)만 바꾼다.
- `docs/AUTHORITY_INDEX.md`: MoreMinecrafts의 `CONTENT_AUTHORITY_INDEX.md` 역할을 하되, 0005에 맞춰 `DESIGN.md`와 결정 기록으로만 안내하는 짧은 문서.
- `docs/DEVELOPMENT_RULES.md`: `MOD_DEVELOPMENT_RULES.md`에서 Paper 이전 규칙을 빼고 기능 패키지 이름을 바꾼 것.
- `.github/workflows/secret-scan.yml`: 전체 이력 gitleaks 검사 (공개 전환 대비).
- `scripts/tooling/`, `.github/workflows/tooling-readiness.yml`: GameTest 등록 누락 검사와 통합 점검 도구. 그대로 복사.
- `.gitignore`: MoreMinecrafts 것에서 그 repo 전용 줄만 뺌 (0단계에서 반영).

## 이유
MoreMinecrafts에서 다듬은 규칙과 검사를 처음부터 다시 만들지 않기 위해서다. MoreMinecrafts 전용 내용(콘텐츠 권한 표, 프로브 실행, 콘텐츠 검사)은 가져오지 않는다.
