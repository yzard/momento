# Momento 1.0.28 production deployment

OK. The NAS runs Momento 1.0.28. The public APK matches the signed release, and both Docker Hub tags resolve to the same digest. Completed 2026-12-06T00:36:48-05:00.

## Source and build

The previous run pushed `origin/main` from `7553fca` through the UI commit `4603e8f` to `70a748c` by fast-forward. FINAL_SHA is `70a748cc647fd2b4cf0f20a473cef9c2fd2d1b15`. Both dependency audits passed on that commit. The resume used the clean checkout and made no further commit or Git push. [Push log](git-push.log) · [CI results](dependency-security.json)

The API-only wrapper called the repository Android release entrypoint. It built the signed APK, app bundle, and API image. It skipped the LLM service. [Build log](build.log)

| Docker reference | Image ID |
|---|---|
| Arch and NAS rollback before the build, `zhuoyin/momento:rollback-20261205-7553fca` | `sha256:b711d0449ec46887336939f8288650ba042fc2e22b116e04784336e405031cda` |
| Arch release, `zhuoyin/momento:20261206-70a748c` and `zhuoyin/momento:latest` | `sha256:501cd061e601ab57e6d18f32444ebb7d82330b270bc9668cc95e7584d2353db7` |
| NAS running container and final `zhuoyin/momento:latest` | `sha256:501cd061e601ab57e6d18f32444ebb7d82330b270bc9668cc95e7584d2353db7` |

## Android artifacts

| Item | Result |
|---|---|
| Signed APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.28.apk` |
| Package | `io.github.yzard.momento` |
| Version name and code from aapt | `1.0.28`, `1000028` |
| Size | 16,923,276 bytes |
| SHA-256 | `0544381579e4494612dbed26f90bd90bee65ff9f7ff8747ac357135193e36928` |
| APK signature | `apksigner verify` passed in the repository Android container. |
| App bundle | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.28.aab` |

Before the build, the operator copied the 1.0.27 debug APK to `/home/zyin/momento_notes/ui-r2/artifacts/momento-android-1.0.27-debug.apk` and compared both files byte for byte. The release script then cleared the debug output directory. The prior release APK and app bundle are in `/home/zyin/momento_refactor/dist-android-1.0.27/`. [Debug checksum](debug-archive.sha256) · [Release APK evidence](apk.txt)

## Production checks

Docker loaded the two release tags on NAS. Compose recreated only `momento-api` with `--pull never --force-recreate --no-deps`. The new container logged `Starting Momento API on 0.0.0.0:8000`. It remained running with exit code 0 and zero restarts through publication and cleanup. [Startup](startup.txt) · [Final container state](container-final.txt)

Public origin: `https://photos.zhuoyin.info`.

```text
GET / 200 HTML
GET /login 200 HTML
POST /api/v1/media/get-batch 401 JSON with detail
POST /api/v1/timeline/markers 401 JSON with detail
GET /momento-android.apk 200 16923276 bytes, SHA-256 0544381579e4494612dbed26f90bd90bee65ff9f7ff8747ac357135193e36928
```

## Registry and cleanup

After the public checks passed, Docker pushed the dated tag first and then latest. Separate Hub lookups returned the push digest for each tag.

| Docker Hub tag | Digest |
|---|---|
| `zhuoyin/momento:20261206-70a748c` | `sha256:67a22c3767a027e63974f9b07e7bc3e3dd29ccf4a03e577487bdb94fb1138ae4` |
| `zhuoyin/momento:latest` | `sha256:67a22c3767a027e63974f9b07e7bc3e3dd29ccf4a03e577487bdb94fb1138ae4` |

After publication, NAS removed its local dated and rollback tags. Its sole `zhuoyin/momento` tag is `latest`. Arch retains the rollback tag. A rollback from Arch requires transferring the old image to NAS. [Rollback evidence](rollback-tags.txt) · [Final NAS tags](nas-final-tags.txt)

The deployment did not change Caddy, remove orphans, delete registry tags, or operate on the protected database snapshots. No credentials were printed. The final process inventory found only this session's Codex process among reviewer, codex, and agy.

The production checks covered public HTTP responses, APK delivery, and container stability during the deployment. Android installation and authenticated UI use were outside those checks.

## Skills opened

- `/home/zyin/.codex/skills/docker-build/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
