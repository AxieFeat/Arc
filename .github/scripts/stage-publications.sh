#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
staging=$1
version=$2
egl_gradle=()
egl_verify=()
# Historical sources do not contain this versioned native ABI or its publication gate.
if [[ -f arc-native/src/main/headers/ArcEglBridge.h ]]; then
    egl_bridge=backend/window/arc-egl/build/generated/native/macos-universal/libArcEGLBridge.dylib
    if [[ ! -s "$egl_bridge" ]]; then
        echo 'Missing reviewed macOS EGL bridge artifact for staged publication.' >&2
        exit 1
    fi
    egl_gradle+=(-Parc.egl.requirePackagedNative=true)
    egl_verify+=("$egl_bridge")
fi
for attempt in 1 2 3; do
    repository="$staging/attempt-$attempt"
    log="$staging/attempt-$attempt.log"
    mkdir -- "$repository"
    if ./gradlew --no-daemon --stacktrace --console=plain -I "$scripts/staged-publications.init.gradle" \
        "-Dmaven.repo.local=$repository" "-PpublishingVersion=$version" "${egl_gradle[@]}" \
        :writeArcPublicationManifest publishToMavenLocal 2>&1 | tee "$log"; then
        node "$scripts/verify-staged-publications.mjs" "$repository" "$version" "${egl_verify[@]}"
        exit 0
    else
        statuses=("${PIPESTATUS[@]}")
    fi
    if (( statuses[1] != 0 )); then exit "${statuses[1]}"; fi
    if ! delay=$(node "$scripts/dependency-retry.mjs" "$log" "$attempt"); then exit "${statuses[0]}"; fi
    echo "::notice::Temporary dependency download failure during local staging. Retrying in ${delay}s."
    sleep "$delay"
done
exit 1
