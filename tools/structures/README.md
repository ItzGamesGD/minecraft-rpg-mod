# Structure tools (mcbuild)

구조물을 코드로 그려 보는 도구입니다. MoreMinecrafts-Structure-Generator에서 가져왔습니다.

- `vendor/mcbuild/`: [harrynull/mcbuild](https://github.com/harrynull/mcbuild)의 스냅샷 (MIT, upstream commit은 `vendor/mcbuild/UPSTREAM_COMMIT`). 손으로 고치지 말고 `.github/workflows/vendor-mcbuild.yml`로 새로 받습니다. 블록 텍스처·블록 상태와 upstream 스크린샷은 Mojang 리소스라 repo에 없습니다(`vendor/mcbuild/src/mcbuild/assets/NOTICE.md`).
- `tools/structures/blueprints/<이름>/blueprint.py`: mcbuild DSL로 쓴 구조물 하나 (`set_block`, `floor`, `walls`, `clear` 등, `vendor/mcbuild/src/mcbuild/dsl/REFERENCE.md` 참고).
- `tools/structures/blueprints/examples/ancient-city/`: MoreMinecrafts 고대 도시 복원 작업에서 승인된 모듈 10개를 참고용으로 그대로 가져왔습니다. 이 모드의 콘텐츠가 아닙니다.
- `tools/structures/extract_assets.py`: 마인크래프트 클라이언트 jar에서 블록 텍스처와 블록 상태를 꺼내 mcbuild가 읽는 `vendor/mcbuild/src/mcbuild/assets/textures/block/`, `.../blockstates/`에 둡니다(둘 다 `.gitignore`). jar는 `--jar 경로`(또는 `MC_CLIENT_JAR`), Gradle 빌드 때 Loom이 받아 둔 jar, 런처의 `.minecraft/versions/26.3/26.3.jar` 순으로 찾고, `--download`를 주면 Mojang 공식 매니페스트에서 받아 SHA-1을 확인합니다. 같은 jar로 이미 꺼냈으면 건너뜁니다.
- `tools/structures/render_blueprints.py`: 블루프린트를 돌려 `out/structures/<이름>/`에 `render.png`(4방향), `structure.schem`(Sponge v3), `report.json`을 만듭니다.

```
python tools/structures/extract_assets.py   # 처음 한 번 (jar가 없으면 --download)
uv sync --frozen --project vendor/mcbuild
uv run --project vendor/mcbuild python tools/structures/render_blueprints.py
uv run --project vendor/mcbuild python tools/structures/render_blueprints.py examples/ancient-city/camp_1
```

PR에서 `tools/structures/**`나 `vendor/mcbuild/**`가 바뀌면 `.github/workflows/structures.yml`이 Mojang에서 클라이언트 jar를 받아(캐시) 텍스처를 꺼낸 뒤 모든 블루프린트를 렌더하고, 결과를 `structure-renders` 아티팩트로 14일간 올립니다.

## 게임에 나오는 구조물 (`rpg/`)

`RPG` 세계의 구조물은 `tools/structures/rpg/`의 코드로 만듭니다(결정 0015). 위의 블루프린트와는 따로입니다.

- `places.py`: 장소 자리에 서는 15곳(`shelved=True`인 것은 게임에 넣지 않음). `wild.py`: 지역에 흩어지는 48종. `parts.py`, `kit.py`: 같이 쓰는 부품과 도구. `loot.py`: 상자 전리품(자리 표시).
- 좌표: 가운데가 (0, 0), y 0이 땅 표면 블록, 앞은 남쪽.
- 실내(결정 0030): `rooms.py`가 방을 찾고 `furnish.py`가 꾸밉니다. 빌더에서 가구를 직접 놓지 않아도 됩니다. 장소의 색은 `furnish.py`의 `THEMES`, 비워 둘 곳은 `BARE`에 적습니다.
- 새 구조물은 `wild.py`에 `@wild("id", "이름", "지역", ..., weight=2)` 함수를 하나 더하고 `build.py`를 돌리면 끝입니다. 자바 코드는 고치지 않습니다.
- `build.py`가 쓰는 `src/main/resources/data/rpgmod/`의 `structure/`, `worldgen/structure/`, `worldgen/structure_set/`, `loot_table/chests/`는 손으로 고치지 않습니다. 돌릴 때마다 새로 씁니다.

```
pip install numpy pillow
python3 tools/structures/rpg/build.py                          # 모두 다시 만들기
python3 tools/structures/rpg/build.py --check                  # 코드와 파일이 같은지 (CI도 확인)
python3 tools/structures/rpg/build.py --preview out/rpg goblin_den   # 그림으로 보기
```

방 안을 게임에서 찍어 보려면:

```
xvfb-run -a ./gradlew runClientGameTest "-Drpgmod.rooms=$(cd tools/structures/rpg && python3 views.py imperial_capital:6 witch_hut:1)"
```

블루프린트(`.schem`)를 게임에 넣는 경로는 아직 없습니다.
