# Play loop capture

결정 0009의 "필요할 때만 쓰는" 전체 플레이루프 캡처입니다. 실제 클라이언트가 전용 서버에 접속해 단계를 차례로 돌고, 단계마다 스크린샷을 찍은 뒤 월드를 떠납니다. 판정은 하지 않고, 단계가 예외 없이 끝났는지만 확인합니다.

## 돌리는 법

- GitHub Actions에서 **Play loop capture** 워크플로를 수동 실행합니다. `steps`에 `all` 또는 `join,walk`처럼 단계 id를 쉼표로 적습니다. (수동 실행 버튼은 이 워크플로가 main에 병합된 뒤에 보입니다.)
- 플레이루프 코드(`src/gametest/java/dev/itzgamesgd/rpgmod/gametest/playloop/`), 이 폴더, 워크플로 파일을 고친 PR에서는 자동으로 돕니다. 다른 PR에서는 돌지 않습니다.
- 결과는 실행 페이지의 Artifacts에 `playloop-capture-<run id>`로 올라옵니다: `screenshots/`, `index.md`(단계와 스크린샷 목록), `contact-sheet.png`(모음 이미지), `client.log`. `e1` 단계를 돌렸으면 `e1-summary.md`(판별 요약, 실행 페이지 Summary에도 나옴), `e1-logs/`(판별 JSON과 `summary.csv`), `video/`(방식별 1판째 화면 녹화 mp4)도 함께 올라옵니다.
- `e1`은 실제 전투를 6판 하므로 수십 분 걸립니다. 빠르게 보려면 `steps`에 `join,walk,look,inventory`를 적습니다.
- 로컬: `JAVA_TOOL_OPTIONS="-Drpgmod.playloop=true" ./gradlew runClientGameTest` (화면이 있는 컴퓨터에서).

## 지금 있는 단계

어떤 단계를 고르든 먼저 월드 준비(낮 고정, 맑음, 몹 스폰 끔, 서바이벌, 회색 시험장)를 한 번 합니다. 화면은 한국어로 찍습니다(`-Drpgmod.playloop.lang=en_us`로 바꿀 수 있음). `class` 단계를 고르지 않으면 준비 때 검사를 대신 골라 직업 선택 화면이 다른 단계의 사진을 가리지 않게 합니다.

| id | 하는 일 |
|---|---|
| `class` | 처음 접속하면 스스로 열리는 직업 선택 화면 한 장, 검사를 골라 서버가 기록했는지와 직업 무기가 손에 있는지 확인, 무기 든 모습과 인벤토리 각 한 장 |
| `join` | 접속 직후 모드와 기능 모듈이 켜졌는지 확인, 한 장 |
| `walk` | 앞으로 걷기 키 2초, 서버에서 3블록 이상 움직였는지 확인, 한 장 |
| `look` | 시험장 가운데에서 네 방향, 네 장 |
| `inventory` | 인벤토리 화면 열고 한 장, 닫기 |
| `e1` | 실험 E1: 봇이 `parry_groggy`, `dodge_counter`를 3판씩 싸움(n판째는 두 방식 모두 시드 `1000+n`). 1판째는 녹화하고, 패턴마다 텔레그래프 한가운데, 첫 그로기·반격, 결과를 찍음. 판마다 `RPG_E1_BOT_RUN` 한 줄 |

마지막 단계가 끝나면 월드를 떠나고 클라이언트가 종료됩니다.

## 단계 추가하기 (실험마다)

1. `PlayLoopStep`을 구현하는 클래스 하나를 `playloop` 패키지에 만듭니다. `loop.shot("무엇")`으로 찍고, 꼭 일어나야 하는 일이 안 일어나면 `AssertionError`를 던집니다.
2. `PlayLoopSteps.all()`의 알맞은 자리에 한 줄을 넣습니다.
3. 시험장 옆에 필요한 회색 블록 구역은 그 단계 안에서 만듭니다 (`PlayLoop.buildPlatform()` 참고). 단계는 혼자 골라 돌려도 되게, 앞 단계가 남긴 상태에 기대지 않습니다.

로그 표식: `RPG_PLAYLOOP_STEP_START <id> <설명>`, `RPG_PLAYLOOP_SHOT <id> <파일>`, `RPG_PLAYLOOP_STEP_OK <id> <ms>`, `RPG_PLAYLOOP_COMPLETE steps=<n> shots=<n>`. `playloop_index.py`가 이 줄로 색인과 모음 이미지를 만듭니다.

### E1 봇이 하는 일과 못 하는 일

`E1Bot`은 서버 틱마다 `E1Runtime.snapshot`으로 판을 읽고, 키가 보내는 것과 같은 `/rpgmod input` 명령과 좌클릭과 같은 기본 공격(근접 거리 안에서만)으로만 움직입니다. 규칙은 고정입니다: 정예에게 다가가 바라보고, 텔레그래프마다 시드에 따라 제때(약 70%), 너무 일찍(12%), 안 막음(나머지) 중 하나를 정해 패링 또는 회피를 누릅니다. 반격 창이 열리면 치고, 스킬은 준비되면 쓰고, 강타는 정예가 빈틈일 때(회복·경직·그로기) 씁니다. 나머지는 기본 공격입니다.

봇은 판 사이에 배우지 않으므로 "3판째가 1판째보다 빠름"은 사람 기준의 의미가 없고, 재미나 "한 판 더"는 판정하지 못합니다. 그건 사람이 직접 해 봐야 합니다.

출처: MoreMinecrafts-Beta main @ 953d85a의 `ReleaseEyesClientCapture.java`, `scripts/release-validation/eyes_index.py`, `.github/workflows/release-validation-eyes.yml`.
