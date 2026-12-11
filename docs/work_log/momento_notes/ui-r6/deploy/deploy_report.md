# Momento UI R6 production deployment

Momento Android 1.0.31 is live. The public APK matches the signed local file byte for byte. This batch changes the Android Map title and navigation rail during zoom. It includes no web or JavaScript product change.

## Source and CI

The working tree was clean before the push. A normal SSH push fast-forwarded `origin/main` from `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` through exactly two commits.

| Commit | Change |
|---|---|
| `b809ce0bc4e1e75726440703c8241c716be08539` | Use a floating Map title and keep the rail visible during zoom |
| `89157cea516a699588b52841a76787c3af22b237` | Bump the Android client to 1.0.31 |

The final remote SHA was `89157cea516a699588b52841a76787c3af22b237` (`89157ce`). The local tree was clean after deployment. The push used no force, rebase, or amend. The deployment added no commit.

GitHub Actions completed successfully on the final SHA. Both `frontend-audit` and `rust-audit` passed before the build. [Actions run 47635964557](https://github.com/yzard/momento/actions/runs/47635964557)

## Images and rollback

| Item | Value |
|---|---|
| Rollback tag | `zhuoyin/momento:rollback-20261206-06a4d1b` |
| Rollback image ID | `sha256:b3d9e5ea35e64cd22caaf0a431fa41c46af90155ae31bcd40a03291c23ee9f9e` |
| Release tags | `zhuoyin/momento:20261206-89157ce`, `zhuoyin/momento:latest` |
| Release image ID on Arch and NAS | `sha256:a9511e1b7a845b13a68f6991d4f7606e76e9c1d7f58ce2c850761903be4c5cca` |
| Docker Hub digest for both tags | `sha256:a2b4f43fc22bf0711fa3ed538ebede65bac9332d64c5afd3fa059ee4a2d14856` |

Before the build, the running NAS container, both local latest tags, and the Arch dated tag matched the expected rollback image ID. The deployment created and verified the rollback tag on both hosts. Arch retains that tag for recovery.

## Signed Android APK

| Item | Value |
|---|---|
| Local file | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.31.apk` |
| Public file | [Download the production APK](https://photos.zhuoyin.info/momento-android.apk) |
| Bytes | 16,923,276 |
| SHA-256 | `e4313a5ce5c5afb8d4f28af5caf6fb3025d53e156dd03f38515436617e5f5679` |
| Package from aapt | `io.github.yzard.momento` |
| versionName / versionCode | `1.0.31` / `1000031` |

The API-only wrapper called `build_android_client.sh release`. The image build embedded the single release APK. The repository's Android Docker shell ran `apksigner verify` and `aapt dump badging`. The signature passed. The public download had the same bytes, SHA-256, package, and version as the local APK.

The 1.0.30 APK archive is at `/home/zyin/momento_notes/ui-r6/artifacts/momento-client-android-1.0.30.apk`. Its SHA-256 is `6005594dac03877f318f004ce8681b42a10c8ceca6c1ce71160768ffad8c8a94`. There was no debug APK to archive.

## Production checks

Docker loaded both release tags on the NAS. Compose recreated only `momento-api` with `--pull never --force-recreate --no-deps`. The container logged `Starting Momento API on 0.0.0.0:8000`.

| Public request or observation | Result |
|---|---|
| GET `/` and `/login` with HTML Accept | Both returned 200 and HTML |
| Unauthenticated POST to `/api/v1/user/get` and `/api/v1/user/list` | Both returned 401 and JSON with a detail field |
| GET `/momento-android.apk` | 200, Android package content type, exact byte match |
| Container at startup, after HTTP checks, and after cleanup | Running, exit code 0, restart count 0, expected image |

## Publication and cleanup

After the health checks, Docker pushed the dated tag and then latest. Registry inspection returned the same digest for each tag. The NAS now has only `zhuoyin/momento:latest` for this repository. Arch retains the new dated tag, latest, the rollback, and all prior dated and rollback tags.

The other running NAS containers retained their IDs, including Caddy (`reverse_proxy`). The deployment left Caddy and the LLM service untouched. It deleted no registry tags and printed no credentials.

The deployment did not access or change the protected snapshots `database.before-faces-20260910.sqlite` and `database.before-faces-layout-fix-20260910.sqlite`.

## Remaining device checks

iOS was not built. The Fold still needs a physical Map zoom retest with auto-rotate locked.

## Skills opened

The requested directory `/home/zyin/.codex/skills` resolves to `/home/zyin/dev/skills`. The deployment read these exact files through that directory.

- `/home/zyin/.codex/skills/docker-build/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
