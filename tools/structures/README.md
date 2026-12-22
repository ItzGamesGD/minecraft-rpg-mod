# Structure tools (mcbuild)

구조물을 코드로 그려 보는 도구입니다. MoreMinecrafts-Structure-Generator에서 가져왔습니다.

- `vendor/mcbuild/`: [harrynull/mcbuild](https://github.com/harrynull/mcbuild)의 스냅샷 (MIT, upstream commit은 `vendor/mcbuild/UPSTREAM_COMMIT`). 손으로 고치지 말고 `.github/workflows/vendor-mcbuild.yml`로 새로 받습니다. `src/mcbuild/assets/`의 블록 상태·텍스처는 Minecraft 클라이언트 리소스에서 뽑은 것이라 `vendor/mcbuild/src/mcbuild/assets/NOTICE.md`를 따릅니다.
- `tools/structures/blueprints/<이름>/blueprint.py`: mcbuild DSL로 쓴 구조물 하나 (`set_block`, `floor`, `walls`, `clear` 등, `vendor/mcbuild/src/mcbuild/dsl/REFERENCE.md` 참고).
- `tools/structures/blueprints/examples/ancient-city/`: MoreMinecrafts 고대 도시 복원 작업에서 승인된 모듈 10개를 참고용으로 그대로 가져왔습니다. 이 모드의 콘텐츠가 아닙니다.
- `tools/structures/render_blueprints.py`: 블루프린트를 돌려 `out/structures/<이름>/`에 `render.png`(4방향), `structure.schem`(Sponge v3), `report.json`을 만듭니다.

```
uv sync --frozen --project vendor/mcbuild
uv run --project vendor/mcbuild python tools/structures/render_blueprints.py
uv run --project vendor/mcbuild python tools/structures/render_blueprints.py examples/ancient-city/camp_1
```

PR에서 `tools/structures/**`나 `vendor/mcbuild/**`가 바뀌면 `.github/workflows/structures.yml`이 모든 블루프린트를 렌더하고 결과를 `structure-renders` 아티팩트로 올립니다.

아직 모드에 구조물을 넣는 경로(`.schem` → jar 안 `.nbt`)는 없습니다. 허브 구조물 작업 때 정합니다.
