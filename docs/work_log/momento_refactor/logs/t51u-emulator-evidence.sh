set -eu
phase=$1
inputs=build/android/workspace/src/android/app/build/outputs/connected_android_test_additional_output
./build_android_client.sh instrumented-test > "/home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t51u-$phase-emulator.log" 2>&1 &
job=$!
while kill -0 "$job" 2>/dev/null; do
 if [[ -d "$inputs" ]]; then
  while IFS= read -r -d '' f; do
    cp -u -- "$f" "/home/zyin/dev/momento/docs/work_log/momento_refactor/period_locate/${phase}_$(basename "$f")" || true
  done < <(find "$inputs" -path '*/period/*' -type f -print0)
 fi
 sleep .1
done
wait "$job"
