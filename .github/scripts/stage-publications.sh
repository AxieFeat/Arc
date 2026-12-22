#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
staging=$1
version=$2
for attempt in 1 2 3; do
    repository="$staging/attempt-$attempt"
    log="$staging/attempt-$attempt.log"
    mkdir -- "$repository"
    if ./gradlew --no-daemon --stacktrace --console=plain -I "$scripts/staged-publications.init.gradle" \
        "-Dmaven.repo.local=$repository" "-PpublishingVersion=$version" \
        :writeArcPublicationManifest publishToMavenLocal 2>&1 | tee "$log"; then
        node "$scripts/verify-staged-publications.mjs" "$repository" "$version"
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
