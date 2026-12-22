#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
log=$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/arc-source-check.XXXXXX")
trap 'rm -f -- "$log"' EXIT
for attempt in 1 2 3; do
    if ./gradlew --no-daemon --stacktrace --console=plain detekt 2>&1 | tee "$log"; then
        exit 0
    else
        statuses=("${PIPESTATUS[@]}")
    fi
    if (( statuses[1] != 0 )); then exit "${statuses[1]}"; fi
    if ! delay=$(node "$scripts/dependency-retry.mjs" "$log" "$attempt"); then exit "${statuses[0]}"; fi
    echo "::notice::Temporary dependency download failure during source verification. Retrying in ${delay}s."
    sleep "$delay"
done
exit 1
