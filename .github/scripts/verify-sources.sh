#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
# Read the checked source's own validation plan, not the revision that dispatched a historical tag.
tasks=(detekt)
if [[ -f .github/source-checks ]]; then
    while IFS= read -r check || [[ -n "$check" ]]; do
        case "$check" in
            graphics-tests) tasks+=(:arc-opengl:compileTestKotlinDesktop :arc-opengles:compileTestKotlinDesktop) ;;
            host-native) tasks+=(:checkNative) ;;
            *) echo "Unknown Arc source check: $check" >&2; exit 2 ;;
        esac
    done <.github/source-checks
    if (( ${#tasks[@]} == 1 )); then echo 'The Arc source check plan is empty.' >&2; exit 2; fi
elif [[ ${GITHUB_EVENT_NAME:-} == workflow_dispatch && -n ${ARC_SOURCE_SHA:-} && -n ${GITHUB_WORKFLOW_SHA:-} &&
        ${ARC_SOURCE_SHA:-} != "${GITHUB_WORKFLOW_SHA:-}" ]]; then
    echo "::notice::This historical source predates the verification plan; running its original Detekt gate."
else
    echo "Missing .github/source-checks for the checked source." >&2
    exit 2
fi
printf 'Source verification tasks: %s\n' "${tasks[*]}"
log=$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/arc-source-check.XXXXXX")
trap 'rm -f -- "$log"' EXIT
for attempt in 1 2 3; do
    if ./gradlew --no-daemon --stacktrace --console=plain "${tasks[@]}" 2>&1 | tee "$log"; then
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
