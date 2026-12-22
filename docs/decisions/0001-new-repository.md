# 0001. 새 repo에서 시작

- 날짜: 2026-12-22
- 상태: 확정

## 결정
MoreMinecrafts-Beta를 이어 쓰지 않고 새 repo `minecraft-rpg-mod`를 만든다. MoreMinecrafts에서는 빌드(build.gradle, gradle wrapper, gradle.properties), CI(`.github/workflows/build.yml`), GameTest 설정만 가져오고 콘텐츠 코드와 에셋은 가져오지 않는다.

## 이유
기존 repo를 쓰면 배포한 0.1.0-alpha 이력과 정리하지 못한 브랜치가 섞인다.
