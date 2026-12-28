#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
# Read the checked source's own validation plan, not the revision that dispatched a historical tag.
tasks=()
if [[ -f .github/source-checks ]]; then
    while IFS= read -r check || [[ -n "$check" ]]; do
        case "$check" in
            graphics-tests) tasks+=(:arc-opengl:compileTestKotlinDesktop :arc-opengles:compileTestKotlinDesktop) ;;
            audio-tests) tasks+=(:arc-extensions:arc-audio:arc-audio-openal:desktopTest) ;;
            host-native) tasks+=(:checkNative) ;;
            audit-style) tasks+=(auditStyle -Parc.style.strict=true) ;;
            *) echo "Unknown Arc source check: $check" >&2; exit 2 ;;
        esac
    done <.github/source-checks
    if (( ${#tasks[@]} == 0 )); then echo 'The Arc source check plan is empty.' >&2; exit 2; fi
elif [[ ${GITHUB_EVENT_NAME:-} == workflow_dispatch && -n ${ARC_SOURCE_SHA:-} && -n ${GITHUB_WORKFLOW_SHA:-} &&
        ${ARC_SOURCE_SHA:-} != "${GITHUB_WORKFLOW_SHA:-}" ]]; then
    echo "::notice::This historical source predates the verification plan; running its original Detekt gate."
else
    echo "Missing .github/source-checks for the checked source." >&2
    exit 2
fi
log=$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/arc-source-check.XXXXXX")
trap 'rm -f -- "$log"' EXIT

verify_tasks() {
    local attempt statuses delay
    printf 'Source verification tasks: %s\n' "$*"
    for attempt in 1 2 3; do
        if ./gradlew --no-daemon --stacktrace --console=plain "$@" 2>&1 | tee "$log"; then
            return 0
        else
            statuses=("${PIPESTATUS[@]}")
        fi
        if (( statuses[1] != 0 )); then return "${statuses[1]}"; fi
        if ! delay=$(node "$scripts/dependency-retry.mjs" "$log" "$attempt"); then return "${statuses[0]}"; fi
        echo "::notice::Temporary dependency download failure during source verification. Retrying in ${delay}s."
        sleep "$delay"
    done
    return 1
}

# Detekt needs Gradle on JDK 21. KSP loads the project's JVM 25 annotation processor inside Gradle.
if (( ${#tasks[@]} )) && [[ -f gradle.properties ]] && grep -qx 'javaVersion=25' gradle.properties; then
    verify_tasks detekt
    export JAVA_HOME="${JAVA_HOME_25_X64:?Missing JDK 25 for Arc compilation}"
    export PATH="$JAVA_HOME/bin:$PATH"
    verify_tasks "${tasks[@]}"
else
    verify_tasks detekt "${tasks[@]}"
fi
