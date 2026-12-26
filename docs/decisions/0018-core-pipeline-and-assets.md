# 0018. 코어 파이프라인 6개와 에셋 규칙

- 날짜: 2026-12-23
- 상태: 확정 (이 PR을 제작자가 병합하면).
- 캐릭터 선택창과 강화 창은 대화창과 컨테이너 메뉴를 거치지 않고 자체 화면으로 만든다. `DataFolder`는 코덱 대신 읽는 함수를 받는다 (Superseded in part by 0021).
- NPC 대화는 자체 창에 나온다 (Superseded in part by 0029).
- 관련: 0003(기능 패키지는 `core`로만 만난다)과 0004(콘텐츠는 datapack JSON)를 구체화한다. 0012의 직업 선택, 돌파, 스킬 칸, NPC, 퀘스트가 모두 이 코어 위에 올라간다. 코어 1(프로필)의 첫 모양은 0017(직업 선택 시작 흐름)이 만든다. 0005의 "설계 문서는 하나"에 예외 하나를 둔다(아래 "에셋 목록").
- 출처: 제작자, 채널 대화(2026-12-23 12:53 KST) "직업 선택화면, 튜토리얼, 스킬, 강화소, 강화 창(이건 나중이 좋을듯), 인터렉션, NPC 등등등 할게 매우 많은데 내 생각엔 코어 파이프라인을 구축하고 확장하는 방식이 가장 좋을 것 같아"; 코어 6개 제안에 "응 좋긴 한데 여전히 복잡하네. 어떤 식으로 확장해야하지? 게임 에셋랑 리소스는 어떻하지"(12:58 KST); 확장 규칙과 에셋 규칙 제안에 "응 일단 이렇게 준비해줘"(12:58 KST).

## 결정

### 한 줄 규칙

새 기능은 보통 **JSON 파일 하나를 추가**해서 끝난다. 이미 있는 조건·효과·사건으로 표현할 수 없을 때만 **부품(조건, 효과, 사건 종류) 하나를 Java로 추가**하고, 그다음부터는 모든 기능이 그 부품을 JSON으로 쓴다.

### 코어 6개

코어는 기능 패키지가 아니라 `core` 아래의 하위 패키지다. `core`는 기능 패키지를 모르므로(0003) 0003의 경계 검사가 그대로 지켜진다. 아래 타입 이름은 설계 스케치이고, 구현할 때 바뀔 수 있다.

| # | 코어 | 패키지 | 맡는 것 |
|---|---|---|---|
| 1 | 플레이어 프로필 | `core.profile` (결정 0017) | 플레이어마다의 진행 상태를 한 곳에 저장하고 필요한 만큼 클라이언트에 보냄 |
| 2 | 데이터 레지스트리 | `core.data` | `data/rpgmod/<폴더>/*.json`을 코덱으로 읽고, 깨진 파일과 끊긴 참조를 보고 |
| 3 | 조건·효과 | `core.rule` | 스킬, 강화, 퀘스트 보상, 대화가 함께 쓰는 조건 부품과 효과 부품 |
| 4 | 이벤트 버스 | `core.event` | 처치, 획득, 대화, 지역 진입 같은 사건을 한 곳으로 모음 |
| 5 | 상호작용 | `core.interact` | 엔티티·블록 우클릭을 대화, 상점, 강화소 같은 동작으로 연결 |
| 6 | UI 틀 | `core.ui` | 서버가 결정하고 화면은 보여주기만 하는 공용 화면·요청 방식 |

#### 1. 플레이어 프로필

- 결정 0017(직업 선택)이 만든 것을 그대로 쓴다: 오버월드 SavedData `rpgmod:profiles` 하나에 UUID → `PlayerProfile`. 서버만 쓴다. 멀티플레이에서 보상이 개인이라는 0012를 여기서 지킨다.
- 저장 형식에 `version`을 둔다. 필드가 늘면 버전을 올리고 옛 형식을 새 형식으로 바꾸는 함수 하나를 더한다. 그래서 필드가 늘어도 이미 만든 월드가 깨지지 않는다.
- 코어가 아는 필드는 여러 기능이 함께 읽는 것만 둔다. 한 기능만 쓰는 상태(퀘스트 진행, 강화 단계 같은 것)는 그 기능이 자기 코덱으로 `sections`에 넣는다. 코어는 내용을 모르고 그대로 저장한다.
- 다른 기능은 `PlayerProfiles.of(server)`의 `get`과 `update`로 읽고 쓴다. 쓰기는 늘 서버에서 한다. 클라이언트에는 보낼 필요가 생긴 필드부터, 바뀐 것만 보낸다.

```java
// core.profile, 0017에 있는 모양. 주석의 필드는 쓰는 기능이 붙을 때 더한다.
record PlayerProfile(Optional<String> classId, boolean kitGiven
                     /* , Set<String> flags, int level, Map<String, Integer> counters,
                        Map<String, Dynamic<?>> sections */) {
    static final int VERSION = 1;        // 저장할 때 함께 쓰는 형식 번호
}

final class PlayerProfiles extends SavedData {   // rpgmod:profiles
    PlayerProfile get(UUID player);
    void update(UUID player, UnaryOperator<PlayerProfile> change);
}
```

- **처음 범위:** 0017의 `classId`, `kitGiven`, `version`. 이것으로 코어 1의 첫 단계는 끝난다. `flags`, `counters`, `sections`, 레벨, 스킬 칸은 그걸 쓰는 첫 기능이 붙을 때 넣는다.

#### 2. 데이터 레지스트리

- 폴더 하나 = 코덱 하나. `DataFolder<T>`가 `data/rpgmod/<폴더>/**.json`을 서버 리소스 다시 읽기 때마다 읽어 id → 값으로 들고 있는다. id는 파일 경로(`skills/area_slash.json` → `rpgmod:area_slash`).
- 깨진 파일은 그 파일만 빼고 로그에 남긴다. 다른 폴더의 id를 가리키는 값(퀘스트가 가리키는 NPC, NPC가 가리키는 대화)은 다 읽은 뒤 한 번에 확인한다.
- GameTest 하나가 모든 `DataFolder`를 돌며 "깨진 파일 0개, 끊긴 참조 0개"를 확인한다. 폴더를 새로 만들면 등록만 하면 이 검사에 들어간다(0004의 "폴더별 스키마 검사"를 여기서 한꺼번에 한다).

```java
record DataFolder<T>(String folder, Codec<T> codec) {
    Optional<T> get(ResourceLocation id);
    Map<ResourceLocation, T> all();
}
```

- 처음 쓰는 폴더: `classes`(0017), 그다음 `skills`. 나머지(`npcs`, `dialogues`, `quests`, `smithing`)는 기능이 붙을 때.

#### 3. 조건·효과

- **조건:** "참인가?" 하나만 답한다. JSON에서 `{"type": "rpgmod:class", "class": "swordsman"}`처럼 쓴다. `all_of`, `any_of`, `not`으로 묶는다.
- **효과:** "일어나게 한다" 하나만 한다. `{"type": "rpgmod:damage_area", ...}`처럼 쓰고, 목록이면 차례로 실행한다.
- 조건과 효과는 `RuleContext`(서버, 플레이어, 대상, 위치, 원인)를 받는다. 종류마다 `MapCodec` 하나로 JSON을 읽는다.
- **부품은 그 데이터를 가진 쪽에 둔다.** 프로필만 보는 것(직업, 플래그, 카운터, 아이템 지급, 메시지)은 `core`에, 지역을 보는 것(`rpgmod:in_region`, `rpgmod:region_level_at_least`)은 지역을 가진 `zone`·`level`에, 전투 피해는 `combat`에 둔다. 기능은 `initialize`에서 자기 부품을 코어 레지스트리에 등록한다.

```java
interface Condition { boolean test(RuleContext ctx); }
interface Effect    { void apply(RuleContext ctx); }
// 등록: RuleTypes.condition(id, MapCodec<? extends Condition>), RuleTypes.effect(id, MapCodec<? extends Effect>)
```

- 처음 만드는 부품: 첫 사용처(검사 스킬, 숲 튜토리얼)에 필요한 것만. 예상: 조건 `class`, `has_flag`, `in_region` / 효과 `damage_area`(E1의 `circle`, `cone`, `dash` 모양), `give_item`, `set_flag`, `message`.

#### 4. 이벤트 버스

- 기능이 사건을 내보내고(`post`), 다른 기능이 듣는다(`listen`). 바닐라나 Fabric에 이미 있는 순간(처치, 줍기, 접속)은 그 콜백을 받아 사건으로 바꿔 내보낸다.
- 사건은 작은 record다: `MobKilled(player, entityType, tags, regionId)`, `ItemObtained(player, item, count)`, `TalkedTo(player, npcId)`, `EnteredRegion(player, regionId)`, `ClassChosen(player, classId)`, `SkillUsed(player, skillId)`.
- 퀘스트는 "사건 조건 + 횟수"로 된 단계 목록이다. 그래서 **튜토리얼은 퀘스트의 한 종류**다. 따로 튜토리얼 엔진을 만들지 않는다.

#### 5. 상호작용

- 엔티티나 블록을 우클릭하면 그것에 붙은 상호작용 id를 찾아 동작 하나를 연다: 대화, 상점, 강화소. 동작도 종류마다 등록하는 부품이다.
- **NPC는 엔티티에 NPC id를 붙인 것이다.** NPC JSON이 모습, 이름, 서 있는 장소 자리, 상호작용을 정한다. NPC 전용 AI나 클래스를 처음부터 만들지 않는다.
- NPC가 서는 곳은 구역 레지스트리의 장소 자리 id(예: 숲 마을 `forest_town`)와 그 안의 상대 좌표로 적는다. 좌표를 따로 박지 않으니 지도 반지름이 바뀌어도 따라간다(0013).

#### 6. UI 틀

- 서버가 무엇을 보여줄지, 누른 것이 허용되는지 결정한다. 클라이언트는 그리기만 한다. 그래서 멀티플레이에서 클라이언트를 믿지 않아도 된다.
- 단계를 나눈다. 앞 단계로 되면 다음 단계로 가지 않는다.
  1. **바닐라 데이터 대화창**(`minecraft:dialog`): 버튼과 글만 필요한 화면. 직업 선택 화면(0017)이 이미 이 방식이다. 대화(NPC 말과 선택지)도 대화 JSON을 서버가 대화창으로 바꿔 띄운다. 클라이언트 코드가 없다.
  2. **서버 쪽 컨테이너 메뉴**: 아이템 칸이 필요한 화면(강화 창, 상점). 바닐라 화면 틀을 쓰고 서버가 칸을 관리한다.
  3. **자체 화면**: 위 둘로 안 될 때만. 그때도 요청은 두 종류뿐이다. 서버 → 클라이언트 "화면 id + 보여줄 값", 클라이언트 → 서버 "화면 id + 누른 동작 id". 서버는 받은 동작을 조건으로 다시 확인한다.

### JSON 예시

모두 같은 조건·효과 부품을 쓴다. 숫자, NPC, 플래그, 아이템 id는 모양을 보여 주는 예시이고 정한 콘텐츠가 아니다.

**스킬** `data/rpgmod/skills/area_slash.json` (E1의 범위 베기를 옮긴 모양)

```json
{
  "name": "skill.rpgmod.area_slash",
  "cooldown_ticks": 160,
  "requires": { "type": "rpgmod:class", "class": "swordsman" },
  "effects": [
    { "type": "rpgmod:damage_area", "shape": "circle", "range": 3.5, "damage": 10.0 }
  ]
}
```

**NPC** `data/rpgmod/npcs/forest_smith.json`와 대화 `data/rpgmod/dialogues/forest_smith.json`

```json
{
  "entity": "minecraft:villager",
  "name": "npc.rpgmod.forest_smith",
  "place": "forest_town", "offset": [6, 0, -4],
  "interaction": { "type": "rpgmod:dialogue", "dialogue": "rpgmod:forest_smith" }
}
```

```json
{
  "start": "hello",
  "nodes": {
    "hello": {
      "text": "dialogue.rpgmod.forest_smith.hello",
      "options": [
        { "text": "dialogue.rpgmod.forest_smith.upgrade",
          "requires": { "type": "rpgmod:has_flag", "flag": "forest_boss_down" },
          "effects": [ { "type": "rpgmod:open_station", "station": "rpgmod:forest_forge" } ] },
        { "text": "dialogue.rpgmod.bye" }
      ]
    }
  }
}
```

**퀘스트(튜토리얼)** `data/rpgmod/quests/tutorial_forest.json`

```json
{
  "category": "tutorial",
  "start_on": { "event": "rpgmod:class_chosen" },
  "stages": [
    { "event": "rpgmod:talked_to", "match": { "npc": "rpgmod:forest_elder" } },
    { "event": "rpgmod:mob_killed", "match": { "region": "forest" }, "count": 3 },
    { "event": "rpgmod:skill_used", "match": { "skill": "rpgmod:area_slash" } }
  ],
  "rewards": [ { "type": "rpgmod:give_item", "item": "minecraft:bread", "count": 4 },
               { "type": "rpgmod:set_flag", "flag": "tutorial_done" } ]
}
```

**강화 재료** `data/rpgmod/smithing/sword_breakthrough_1.json`

```json
{
  "weapon_class": "swordsman",
  "from_tier": 1, "to_tier": 2,
  "cost": [ { "item": "rpgmod:forest_boss_core", "count": 1 } ],
  "requires": { "type": "rpgmod:has_flag", "flag": "forest_liberated" },
  "effects": [ { "type": "rpgmod:unlock_skill_slot" } ]
}
```

### 확장하는 법

| 넣고 싶은 것 | 하는 일 |
|---|---|
| 새 스킬, NPC, 대화, 퀘스트, 튜토리얼 단계, 강화 단계 | JSON 파일 하나 (NPC는 대화 파일까지 둘) |
| 새 직업 | `classes/` 파일 하나와 그 직업의 스킬 파일들 |
| 없는 효과(예: 적 끌어당기기) | 효과 하나를 그 데이터를 가진 패키지에 Java로 추가하고 등록. 이후 모든 JSON에서 씀 |
| 없는 조건 | 위와 같음 |
| 없는 사건(예: 공명탑 활성화) | 사건 record 하나와 그 순간에 `post` 한 줄 |
| 새 화면 | 대화창 JSON으로 되는지 먼저, 안 되면 컨테이너 메뉴, 마지막에 자체 화면 |

### 만드는 순서와 범위

1·2·3 → 4 → 5·6 순서로 만든다. 각 코어는 첫 사용처(검사 + 숲)에 필요한 만큼만 만들고, 기능이 붙을 때 넓힌다. 쓰지 않을 구조를 미리 쌓지 않는다(MoreMinecrafts의 반성, DESIGN §2).

| 코어 | 첫 사용처 | 처음 범위 |
|---|---|---|
| 1 프로필 | 직업 선택 | `version`, `classId`, `kitGiven` (0017에서 만듦) |
| 2 레지스트리 | 직업, 검사 스킬 | `classes`, `skills` 폴더와 공용 검사 GameTest |
| 3 조건·효과 | 검사 스킬 3개 | 위 "처음 만드는 부품" |
| 4 이벤트 버스 | 숲 튜토리얼 퀘스트 | 튜토리얼이 쓰는 사건 몇 개 |
| 5 상호작용 | 숲 마을 NPC 한 명 | 대화 동작 하나 |
| 6 UI 틀 | 대화 | 1단계(바닐라 대화창)만 |

### 에셋 규칙: 이름 먼저, 모양 나중

- **고정 id:** 아이템, 몹, 이펙트, 아이콘마다 `rpgmod:swordsman_sword` 같은 id를 먼저 정한다. 코드와 JSON은 id만 본다. id는 영어 소문자와 `_`이고, 월드에 한 번 쓰이면 바꾸지 않는다. 보이는 이름은 번역 파일에 둔다.
- **바닐라 대체:** 아직 파일이 없을 때는 바닐라 물건이 대신 선다(지금 직업 무기가 철 검인 것처럼). 개발 규칙 §3의 자리 표시 규칙 그대로다.
- **임시 에셋:** 자체 텍스처나 모델이 필요해지면, 스크립트가 단색 텍스처와 회색 모델을 자동으로 만들어 넣는다. 게임은 바로 돈다. 스크립트는 첫 자체 에셋이 필요할 때 `tools/assets/`에 만든다.
- **에셋 목록:** `docs/design/ASSETS.md` 하나에 id마다 종류, 상태(`바닐라 대체`, `임시`, `완성`), 지금 대신 쓰는 것을 적는다. 남은 그림 작업이 한눈에 보인다. 스크립트가 생기면 CI가 "상태가 `임시`나 `완성`인 id마다 파일이 있고, 목록에 없는 에셋 파일은 없음"을 확인한다. `바닐라 대체`인 id는 파일이 없어도 된다.
- **교체:** 진짜 텍스처나 Blockbench 모델은 같은 파일 이름으로 덮어쓰고 목록의 상태만 `완성`으로 바꾼다. 코드와 JSON은 바뀌지 않는다.
- **금지:** 바닐라(Mojang) 텍스처와 모델은 커밋하지 않는다(0010, Minecraft EULA). 다른 사람의 에셋도 출처와 라이선스가 확인되기 전에는 넣지 않는다.
- 구조물 `.nbt`는 이미 코드로 만들어지므로(0015) 이 목록에 넣지 않는다.

### 에셋 목록 (0005의 예외)

0005는 설계 문서를 하나만 둔다. `ASSETS.md`는 설계가 아니라 id와 상태의 목록이라 따로 둔다. 무엇을 만들지, 어떻게 동작할지는 여전히 `DESIGN.md`와 결정 기록에만 쓴다. `ASSETS.md`에는 id, 종류, 상태, 대신 쓰는 것만 적는다.

## 정하지 않은 것

- 레벨, 스탯, 스킬 칸 수와 공식, 모든 숫자. 위 JSON의 숫자는 예시다.
- NPC와 퀘스트의 자리(DESIGN §4에서 아직 후보), 퀘스트 종류(메인, 발견, 길드 일일)의 구분.
- 강화 창의 모양(제작자: "나중이 좋을 듯").
- 프로필의 어떤 필드를 클라이언트에 보낼지. HUD가 생길 때 정한다.

## 확인

이 PR은 문서만 바꾼다. 코드가 없어 GameTest와 빌드 결과는 바뀌지 않는다. 각 코어를 만드는 PR이 위 "처음 범위"와 공용 데이터 검사 GameTest를 함께 넣는다.
