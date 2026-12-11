# Momento 1.0.29 production deployment

Production passed the release checks at 2026-12-06 01:10:33 EST. The NAS runs the API image built from commit `179b7de39f53168c8170c87146ba463983c20348`.

## Source and build

The normal fast-forward push moved `origin/main` from `70a748c` to `179b7de`. The working tree was clean at completion. Both `rust-audit` and `frontend-audit` passed for the release commit. [GitHub Actions](https://github.com/yzard/momento/actions/runs/47615812366)

The build used the requested API-only wrapper and the repository Android release entrypoint. The wrapper skipped the LLM build. The dated tag and `latest` on Arch and NAS matched image ID `sha256:76dc99525f586ad7d83ccbf43573cb998a136981fb1215631dab338d117ef204` before NAS tag cleanup.

| Android artifact | Bytes | SHA-256 |
| --- | ---: | --- |
| `momento-client-android-1.0.29.apk` | 16923276 | `4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2` |
| `momento-client-android-1.0.29.aab` | 16344522 | `dffe8372553d773aafcba87b07e6834e171945ba9916722cc79b18ef2317b443` |

The containerized Android tools reported `package: name='io.github.yzard.momento' versionCode='1000029' versionName='1.0.29'`. The APK signature passed verification and the manifest contains no debuggable flag.

The previous release APK and AAB are in `/home/zyin/momento_refactor/dist-android-1.0.28/`. Before the release build, a byte comparison verified the debug copy at `/home/zyin/momento_notes/ui-r2/artifacts/momento-android-1.0.28-debug.apk`. The release script then cleared `dist/android/debug`.

## Production checks

Docker loaded both image tags onto the NAS. Compose recreated only `momento-api` with `--pull never --force-recreate --no-deps`. The new container logged `Starting Momento API on 0.0.0.0:8000`.

Public origin was `https://photos.zhuoyin.info`.

- GET / 200 HTML
- GET /login 200 HTML
- POST /api/v1/media/get-batch 401 JSON with detail
- POST /api/v1/timeline/markers 401 JSON with detail
- GET /momento-android.apk 200, 16923276 bytes, SHA-256 4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2, matches signed local APK byte for byte
- Served JavaScript contains data-nav-arrow in /assets/index-HSq8sccP.js

The first login probe omitted the Accept header and returned 404. The route expects a request that accepts HTML. A separate curl attempt encountered a connection reset. The completed HTTPS checks above used Python and requested `text/html` for both pages.

The NAS reported container `a1becf746922bd99ab738380564e8d9b94f9d145e5a1c33cfca451d142cf856d` running with exit code 0 and zero restarts. Its start time and restart count matched at startup, after public health checks and after NAS tag cleanup.

## Publication and rollback

After the public checks passed, Docker Hub accepted `zhuoyin/momento:20261206-179b7de` and `zhuoyin/momento:latest`. Separate registry lookups returned `sha256:884612075370e5084463ea04f26b5ee8775ecb07a005b7611adfb517162077c1` for both tags.

Before the build, both hosts tagged the previous running image `sha256:501cd061e601ab57e6d18f32444ebb7d82330b270bc9668cc95e7584d2353db7` as `zhuoyin/momento:rollback-20261206-70a748c`. Arch retains this rollback tag. After registry verification, the NAS removed its dated and rollback tags. Its only tag for this repository is now `zhuoyin/momento:latest`.

## Skill files opened

- `/home/zyin/.codex/skills/docker-build/SKILL.md` resolves to `/home/zyin/dev/skills/docker-build/SKILL.md`.
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md` resolves to `/home/zyin/dev/skills/add-modify-codebase/SKILL.md`.
- `/home/zyin/.codex/skills/project-structure/SKILL.md` resolves to `/home/zyin/dev/skills/project-structure/SKILL.md`.
- `/home/zyin/.codex/skills/general-coding/SKILL.md` resolves to `/home/zyin/dev/skills/general-coding/SKILL.md`.

Additional skill reference opened at `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`.
