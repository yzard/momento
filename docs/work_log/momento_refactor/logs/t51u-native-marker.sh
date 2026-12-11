set -euo pipefail
for phase in before after; do
  sha=$(git rev-parse HEAD)
  if [[ $phase == before ]]; then sha=10638781b824ec27696e750ac7ad1bf6cff0a5ee; fi
  (
  root=$(mktemp -d "$TMPDIR/t51u-stills-XXXXXXXX")
  trap 'python -c "import shutil, sys; shutil.rmtree(sys.argv[1])" "$root"' EXIT
  git archive "$sha" build_android_client.sh docker src/android tests/android tests/common | tar -x -C "$root"
  target=tests/android/instrumented/io/github/yzard/momento/feature/viewer/PeriodCaptureTest.kt
  cp /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/T51uNativeMarkerCapture.kt "$root/$target"
  sed -i '/testInstrumentationRunner = /a\        testInstrumentationRunnerArguments["class"] = "io.github.yzard.momento.feature.viewer.PeriodCaptureTest#periodAndMap"' "$root/src/android/app/build.gradle.kts"
  (cd "$root" && bash /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t51u-emulator-evidence.sh "$phase-marker")
  )
done
