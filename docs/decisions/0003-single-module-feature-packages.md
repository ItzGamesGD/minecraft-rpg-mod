# 0003. 단일 모듈과 기능별 패키지

- 날짜: 2026-12-22
- 상태: 확정

## 결정
Gradle 모듈은 하나. 코드는 기능별 패키지로 나눈다: `zone`, `level`, `waypoint`, `npc`, `quest`, `combat`, `gear`, 그리고 공통 `core`.
기능끼리는 `core`의 인터페이스로만 부른다 (`RpgServices`에 등록하고 찾아 씀). 기능 패키지가 다른 기능 패키지를 import하면 `validatePackageBoundaries`가 빌드를 실패시킨다.
커지면 그때 gradle 모듈로 쪼갠다.

## 이유
처음부터 모듈을 나누면 빌드가 복잡해진다. 경계만 지켜 두면 나중에 쪼개기 쉽다.
