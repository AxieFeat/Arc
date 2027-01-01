"""Run after stageConsumer. Each negative case changes only a disposable runtime variant."""

import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
STAGED = ROOT / "build/consumer"
WRAPPER = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")


def run(directory, version, *tasks, failure=None):
    command = [str(WRAPPER), "-p", str(directory / "application"), f"-ParcVersion={version}", *tasks]
    result = subprocess.run(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    print(result.stdout, flush=True)
    if failure is None:
        result.check_returncode()
    elif result.returncode == 0 or failure not in result.stdout or ":checkRuntime FAILED" not in result.stdout:
        raise AssertionError(f"Expected checkRuntime to fail with {failure!r}")
    return result.stdout


def reject(version, coordinate, failure):
    print(f"Injecting {coordinate} into arc-core-desktop runtime", flush=True)
    with tempfile.TemporaryDirectory() as temporary:
        directory = Path(temporary)
        shutil.copytree(STAGED, directory, dirs_exist_ok=True, ignore=shutil.ignore_patterns("build", ".gradle", ".kotlin"))
        module = directory / "repository/arc/engine/arc-core-desktop" / version / f"arc-core-desktop-{version}.module"
        metadata = json.loads(module.read_text(encoding="utf-8"))
        runtime, = (variant for variant in metadata["variants"] if variant["name"] == "desktopRuntimeElements-published")
        group, name, revision = coordinate.split(":")
        runtime["dependencies"].append({"group": group, "module": name, "version": {"requires": revision}})
        module.write_text(json.dumps(metadata), encoding="utf-8")
        return run(directory, version, "checkRuntime", failure=failure)


def verify(version):
    run(STAGED, version, "checkNoProvider", "checkRuntime")
    run(STAGED, version, "checkRuntime", "-Pfull=true")
    reject(version, "ch.qos.logback:logback-core:1.6.6", "Unexpected logback-core requesters")
    output = reject(version, "org.slf4j:slf4j-simple:2.0.20", "Expected only the Logback service provider")
    for provider in ("ch.qos.logback.classic.spi.LogbackServiceProvider", "org.slf4j.simple.SimpleServiceProvider"):
        if provider not in output:
            raise AssertionError(f"Missing provider in diagnostic: {provider}")
    reject(version, "ch.qos.logback:logback-classic:1.6.6", "Unexpected logback-classic requesters")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 verification/test_logging_consumer.py <staged-version>")
    verify(sys.argv[1])
    print("Logging checks passed for the unbound consumer, both executable profiles and three expected failures.")
