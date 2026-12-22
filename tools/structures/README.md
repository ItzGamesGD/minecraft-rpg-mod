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

아직 모드에 구조물을 넣는 경로(`.schem` → jar 안 `.nbt`)는 없습니다. 허브 구조물 작업 때 정합니다.
