# Momento UI R4 and R5 production deployment

Production passed all release checks on December 6, 2026. The NAS runs the API image for `06a4d1b` and serves the signed Android 1.0.30 APK.

## Source and CI

The working tree was clean. A normal SSH push fast-forwarded `origin/main` from `b2f220b57173655b8c3c4d91141e48a880a50597` through these four existing commits in order.

| Commit | Change |
|---|---|
| `b62ad8f878612ec71bf80408a0c51fcf3bbff36d` | Android and web navigation backgrounds |
| `e047afe452816f1e70223296f9d4cb6d9f908548` | Android client version 1.0.30 |
| `8321f9b2c95f20ce708b3abec9f3a68c7b6318f1` | iPad navigation background |
| `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` | Dark header tint |

The final SSH lookup confirmed `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` (`06a4d1b`) on `origin/main`. Both `frontend-audit` and `rust-audit` passed on this commit before the build. [GitHub Actions run 47628444391](https://github.com/yzard/momento/actions/runs/47628444391)

## Rollback and release images

| Item | Value |
|---|---|
| New rollback tag | `zhuoyin/momento:rollback-20261206-afd6fcb` |
| Previous production image ID | `sha256:7d0fa93a6813ccad339ad13ed8c9544483b833f633f82af3e812f748d3e10fed` |
| Release tags on Docker Hub | `zhuoyin/momento:20261206-06a4d1b`, `zhuoyin/momento:latest` |
| Release image ID on Arch and the NAS | `sha256:b3d9e5ea35e64cd22caaf0a431fa41c46af90155ae31bcd40a03291c23ee9f9e` |
| Docker Hub digest for both tags | `sha256:c8d1ab7ce60cbeaf5c1b6842114ecdb0d15facca2b5671da6fc89e729e52def9` |

Before the build, the running NAS image matched Arch tags `20261206-5d25238`, `20261206-afd6fcb` and `latest`. The new rollback tag matched that image ID on both hosts. The API-only build called the official Android release script. It skipped the LLM service. Docker Hub returned the same digest for both tags after publication.

## Signed Android APK

| Item | Value |
|---|---|
| Local path | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.30.apk` |
| Size | 16,923,276 bytes |
| SHA-256 | `6005594dac03877f318f004ce8681b42a10c8ceca6c1ce71160768ffad8c8a94` |
| Package from aapt | `io.github.yzard.momento` |
| Version name and code from aapt | `1.0.30` and `1000030` |
| Public download | [momento-android.apk](https://photos.zhuoyin.info/momento-android.apk) |

The public download matched the local APK byte for byte. The Docker Android tools confirmed a valid signature and a non-debuggable release. This was the only APK under `dist/android/`. The previous 1.0.29 APK had the same size and a different SHA-256, `4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2`. Its copy is in `/home/zyin/momento_notes/ui-r5/artifacts/`. No debug APK was present before the build.

## Production checks and cleanup

| Check | Observation |
|---|---|
| Public HTML | Both `GET /` and `GET /login` returned 200 and `text/html` with the HTML Accept header. |
| API authentication | Unauthenticated POST requests to `/api/v1/user/get` and `/api/v1/ai/status` returned 401 JSON with a `detail` field. |
| Sidebar | The public JavaScript applies `bg-background` to the desktop sidebar and omits `hairline-r`. |
| Header | The public CSS sets the dark background to black. Both header tint rules use `--background`. |
| API container | Compose recreated only `momento-api` with `--pull never` and `--no-deps`. The startup log included `Starting Momento API on 0.0.0.0:8000`. |
| Stability | The container reported `running`, exit code 0, and zero restarts at startup, before publication, and after cleanup. |
| NAS tags | After publication, cleanup removed the local dated tag and the new rollback tag. Only `zhuoyin/momento:latest` remains on the NAS. |
| Arch tags | Arch retains the release, latest, the new rollback, and all previous dated and rollback tags. |
| Caddy and other containers | Caddy kept its container ID, start time, and restart count. All containers except `momento-api` kept their IDs. The deployment left Caddy and its configuration untouched. |
| Protected snapshots | Both `database.before-faces-20260910.sqlite` and `database.before-faces-layout-fix-20260910.sqlite` retained their inode, size, and modification time. |

The deployment deleted no registry tags and printed no credentials. It used no force push, rebase, amend, or orphan removal. The final working tree was clean.

## Remaining device checks

iOS was unbuilt on Arch. The iPad navigation and header changes in `8321f9b` and `06a4d1b` still need verification on a Mac. The Fold remains untested. The web checks inspected the production bundles.

## Skill files opened

- `/home/zyin/.codex/skills/docker-build/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
