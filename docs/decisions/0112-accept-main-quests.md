# 0112. 메인 퀘스트를 찾아가서 받는다

- 날짜: 2027-01-02
- 상태: 확정 (이 PR을 제작자가 병합하면)
- 관련: 0036(퀘스트), 0054(길드 의뢰), 0068(대장장이가 길드로 보냄), 0085(사연이 있는 의뢰), 0104(세 번째 플레이테스트), 0105(세계·인물 세 물음), 0107(인물·나라 이름), 0111 §4
- 출처: 제작자, 세 번째 플레이테스트(0104) 및 0111 §4에 남긴 방향 정리.

## 1. 무엇이 문제였나

- 메인 퀘스트가 끝나자마자 다음 메인 퀘스트가 저절로 시작되어, 플레이어가 숨 돌릴 틈 없이 다음 이야기에 쫓겼다.
- 그 사이 사연이 있는 의뢰를 주는 사람까지 먼저 말을 걸어, 메인 퀘스트와 의뢰가 동시에 겹쳐 퀘스트가 쏟아지는 느낌을 주었다.
- 화면 오른쪽 목표에도 진행 중인 목표와 다음 퀘스트 안내가 겹쳐 보였다.

## 2. 정한 것

1. **맡길 사람에게 찾아가서 받기 (`giver`):**
   - `quests/*.json`에 `"giver"` (`npc`, `hint`, `offer`, 선택 `lines`/`done`)를 적으면, 앞 퀘스트가 끝나도 그 퀘스트가 저절로 시작하지 않는다.
   - 1형(`lines`를 적음): `giver.npc`에게 말을 걸면 `lines`를 들려주고 `offer`를 누르는 순간 퀘스트가 시작된다(0단계가 대장간·장면 등인 퀘스트).
   - 2형(`lines`를 비우고 0단계가 `talked_to` 같은 `npc`): 0단계 대사를 먼저 들려준 뒤 `offer`를 누르면 수락과 함께 0단계가 완료되어 1단계로 이어진다(기존 `rpgmod:story` 참조와 세이브 단계 번호 유지).
   - `"giver"`를 적지 않은 퀘스트(`first_road`, `bandit_chief`)는 전처럼 저절로 시작한다. 그래야 0111의 훈련장 흐름(대장간 → 가렛 → 길드 → 의뢰 → +3 → 되갚기)이 끊어지지 않는다.
2. **끝날 때 안내 한 줄:** 퀘스트가 끝나고 다음 퀘스트에 `giver`가 있으면, 다음 퀘스트가 시작되지 않고 `message.rpgmod.quest.next` 카드와 `giver.hint` 한 줄로 어디로 가면 되는지만 알린다.
3. **사연이 있는 의뢰는 한가할 때만 다가온다:** `Requests.waits`(NPC 머리 위 느낌표와 먼저 다가오는 인사, 그리고 게시판을 거치지 않고 직접 말을 걸 때)는 지금 맡은 메인 퀘스트가 없을 때(`current(player).isEmpty()`)만 열린다. 게시판에서 직접 받는 것은 전과 같다.
4. **화면에 목표는 하나만 보인다:** `ObjectiveView`와 `ObjectiveHud`에서 보조 `waiting` 줄을 빼고, 진행 중인 의뢰 > 진행 중인 메인 퀘스트 > 다음 메인 퀘스트(`giver.hint`) 가운데 가장 앞선 하나만 표시한다.
5. **시들지 않는 꽃 해금 정렬:** `withered_flowers`(0085 §5)가 `village_nights` 완료와 `merchant_road` 수락 사이 빈 틈에 열리도록 해금 조건을 `quest_finished village_nights`로 맞추고, `forest_village.json`의 마르타 대사 `herbalist.9` 조건을 `until village_nights.thanks`로 좁혀 수락 전 `merchant_road` 구간을 가리지 않게 했다.

## 3. 숲 메인 퀘스트 맡기는 사람 표 (0105 세 물음 · 0107 이름)

| 순서 | 퀘스트 | 맡기는 사람 | 방식 | 왜 여기 있나 / 플레이어 없이 무슨 일이 일어나나 / 끝나면 무엇이 남나 (0105) |
| --- | --- | --- | --- | --- |
| 10 | `first_road` (솔렌으로 가는 길) | — (자동 시작) | 자동 | 깨어난 숲길에서 고블린에게 쫓기는 테오를 만나 숲속 마을과 솔렌 성문까지 이어지는 첫 길. 숲속 마을은 고블린 습격 속에 버티고 성문 경비병 오든은 산적 피해를 기록한다. 끝나면 테오의 선물과 성문 앞 회복, 산적 두목에게 진 기억이 남는다. |
| 15 | `guild_start` (다시 싸울 준비) | 대장장이 바르트 (`royal_smith`) | 1형 | 솔렌 서쪽 대장간에서 날을 고치며 훈련장과 길드를 잇는다. 모험가와 순찰대의 부러진 검을 벼리며 강철을 기다린다. 끝나면 +3 검, 가렛의 회피·패링 수업 해금, 길드 의뢰 경험이 남는다. |
| 20 | `bandit_chief` (빼앗긴 편지) | — (자동 시작) | 자동 | +3 검을 벼린 바르트가 0111 흐름대로 바로 되갚으러 보낸다. 산적 두목은 공터에서 훔친 물건을 쌓고 있다. 끝나면 베른 이장의 편지 회수, 길드 정식 의뢰 연결, 첫 룬이 남는다. |
| 30 | `undercroft` (땅속의 고블린) | 접수원 엘시 (`guild_clerk`) | 2형 | 솔렌 길드 창구에서 모험가들의 보고를 모아 숲과 유적 일을 연결한다. 산적 상자에서 나온 보랏빛 돌과 사냥터 옆 지하 유적 소식을 정리하고 있다. 끝나면 돌 갑옷 고블린 크로그의 존재와 "+10과 돌파"라는 바르트의 과제가 남는다. |
| 35 | `village_nights` (마을의 밤) | 이장 베른 (`village_chief`) | 2형 | 숲속 마을 회관 앞에서 밤마다 몰려오는 고블린을 막을 사람을 찾는다. 순찰대와 테오, 경비병 브란이 밤마다 마을을 지키며 버틴다. 끝나면 테오의 북문 경비병 배치와 파헤쳐진 보랏빛 돌 상자가 남는다. |
| 37 | `merchant_road` (끊긴 상인 길) | 이장 베른 (`village_chief`) | 2형 | 마을에 둔 돌 상자가 고블린을 다시 부를까 걱정하며, 묶인 상인 밀로의 수레를 솔렌으로 보내려 한다. 밀로는 열흘째 북문 앞에서 산적을 두려워해 출발하지 못한다. 끝나면 강철이 대장간에 들어가고, 부두목 은신처에서 문양이 찍힌 장부를 회수한다. |
| 38 | `stone_buyer` (돌을 산 사람) | 상인 밀로 (`merchant`) | 2형 | 솔렌 시장에서 장사를 하며 돌 상자의 문양을 가장 먼저 알아본다. 밀로는 잃어버린 돌의 거래처를 스스로 캐내려 한다. 끝나면 용병 가일에게서 얻은 보랏빛 수정과 두건 쓴 인물(엘프)의 흔적이 남는다. |
| 39 | `spreading_stones` (번지는 돌) | 접수원 엘시 (`guild_clerk`) | 1형 | 숲속 마을에서 날아온 급보를 접수하고 사냥터의 돌 변이를 알린다. 사냥터의 사냥꾼들이 다쳐 들어오고 테오가 솔렌으로 뛰어온다. 끝나면 테오가 쥐고 있던 돌 조각을 스스로 내려놓고, 유적의 크로그를 막아야 할 이유가 분명해진다. |
| 40 | `breakthrough` (검의 한계) | 대장장이 바르트 (`royal_smith`) | 1형 | 모은 보랏빛 수정을 날에 입히기 위해 검을 +10까지 다진다. 대장간에서는 밀로가 가져온 강철로 벼림을 이어 간다. 끝나면 돌 갑옷을 벨 수 있는 돌파된 검이 남는다. |
| 41 | `undercroft_again` (돌 갑옷 깨뜨리기) | 대장장이 바르트 (`royal_smith`) | 2형 | 완성한 돌파 검을 쥔 플레이어에게 크로그의 갑옷을 깨고 오라고 보낸다. 지하 유적 안에서는 크로그가 고블린들에게 계속 돌을 나누어 준다. 끝나면 크로그의 패배와 마법사 글씨가 새겨진 갑옷 조각이 남는다. |
| 42 | `mage_tower` (마탑으로 가는 길) | 접수원 엘시 (`guild_clerk`) | 1형 | 길드가 마탑에 보낸 편지의 답장을 전하며 남쪽 마탑으로 보낸다. 마법사 세드릭은 3층에서 갑옷 조각과 돌의 정체를 조사하고 있다. 끝나면 마석의 정체(마왕의 마나), 무기 인챈트, 엘프의 글씨 단서가 남는다. |
| 43 | `sapphire_mine` (빼앗긴 채굴장) | 접수원 엘시 (`guild_clerk`) | 2형 | 마탑의 유적 추적을 기다리는 사이 들어온 솔렌 채굴장 급보를 맡긴다. 광부 반장 브루노가 동문 밖에서 사흘째 안내를 기다리고 있고, 코넬은 솔렌 금고의 사파이어 부족을 걱정한다. 끝나면 채굴장 탈환, 오크가 마석을 북쪽으로 보낸 단서, 코넬과 길드의 채굴장 의뢰가 남는다. |

## 4. 전에 하던 사람 (세이브 호환)

- 프로필에 0112 규칙으로 저장됐다는 표시(`Progress.GIVERS`, 섹션 `quest_givers`, 기본값 `false`)를 둔다.
- 새 세이브는 처음 접속·생성·초기화(`ServerPlayConnectionEvents.JOIN`, `Quests.reset`, `Quests.accept`)부터 `quest_givers = true`를 가진다.
- `quest_givers` 표시가 없는 옛 세이브(클래스를 골랐거나 퀘스트 기록이 있음)를 처음 불러올 때, 그 시점의 다음 메인 퀘스트 하나만 `accepted = true`로 바꾸고 `quest_givers = true`를 남긴다(`Quests.migrate`). 덕분에 `lines`가 있는 네 퀘스트(`guild_start`, `spreading_stones`, `breakthrough`, `mage_tower`)의 0단계에서 아직 아무것도 세지 않았던(`stage == 0, count == 0`) 세이브도 다시 수락하지 않고 그대로 이어 간다.
- 그 퀘스트가 끝난 뒤 그다음 메인 퀘스트(`accepted == false`)부터는 `quest_givers = true`가 남아 있으므로 새 규칙대로 맡길 사람에게 찾아가 수락한다.
- 또한 `Progress`의 `accepted`와 `Progress.started()`(`accepted || stage > 0 || count > 0 || tried`)도 함께 두어 이미 단계·처치·도전이 진행된 기록 역시 수락 없이 이어 간다.

## 5. 확인

- JUnit: `QuestTest.aQuestWithAGiverWaitsUntilAccepted`(새 세이브 표시와 수락 전후), `QuestTest.anOldSaveWithoutMarkerContinuesAtStageZeroWithoutAccepting`(표시 없는 옛 세이브가 `stage 0, count 0`에서도 바로 `current`로 이어지고 다음 퀘스트부터 수락을 기다림), `QuestTest.giverValidationRefusesMissingFieldsAndSupportsFirstStage`, `RequestTest.aFavorWaitsWhileAMainQuestIsActive`, `KoreanTextTest`, `QuestTest` 언어 키 검사.
- GameTest: `QuestGameTests`(`first_road` 종료 후 안내와 `royal_smith` 수락으로 `guild_start` 시작, `bandit_chief` → `undercroft`, `merchant_road` → `stone_buyer`, `stone_buyer` → `spreading_stones` → `breakthrough` → `undercroft_again`, 0111의 `oneThingLeadsToTheNextInTheKingdom` 그대로 통과), `FavorGameTests`(메인 퀘스트 진행 중에는 접근하지 않고 완료 후에만 접근, 메인 퀘스트 중 게시판에서 받은 의뢰는 skip 없이 맡긴 사람에게 이어짐).
- CI: `./gradlew clean test build compileGametestJava runGameTest`, `server-smoke`, `client-smoke`.
