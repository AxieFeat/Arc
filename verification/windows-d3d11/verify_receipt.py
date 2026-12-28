"""Require named real Windows no-GPU Direct3D fixtures and their x64 executables."""
import argparse
import hashlib
import json
from pathlib import Path
import platform
import re
import struct
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
COMMON = "backend/render/arc-d3d-common"
D3D11 = "backend/render/arc-d3d11"
REQUIRED_SUITES = {
    (COMMON, "arc.d3d.D3dLibraryCacheTest"): {
        "oneSuccessfulLoadPerBackend",
        "retriesFailedLoad",
        "concurrentLoadIsDeduplicated",
        "retriesAfterRecursiveLoad",
    },
    (D3D11, "arc.d3d11.BridgeTest"): {"rejectInvalidWindow"},
    (D3D11, "arc.d3d11.PanamaBridgeTest"): {
        "selectsExplicitProfile",
        "usesSliceCapacityAndCursor",
        "validatesReadBeforeAccess",
        "rejectsVirtualThreads",
        "clearPairPreservesRawWords",
        "actualInvalidWindowNoGpu",
        "actualStatusAndBooleanOutput",
    },
}
NATIVE_TESTS = {
    "attachmentBindingsTest", "bufferCopyTest", "constantUploadTest",
    "panamaCallTest", "pipelineBindingsTest", "rawBufferViewsTest",
}
DLL = D3D11 + "/build/generated/native/windows-x64/arc-d3d11.dll"


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def digest(data):
    return {"bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}


def verify_pe(data, expect_dll):
    # PE32+ x86-64, not mere presence of a nonempty file or extension.
    require(len(data) >= 64 and data[:2] == b"MZ", "Missing DOS executable header.")
    offset, = struct.unpack_from("<I", data, 0x3C)
    require(64 <= offset <= len(data) - 26 and data[offset:offset + 4] == b"PE\0\0", "Missing PE header.")
    machine, sections = struct.unpack_from("<HH", data, offset + 4)
    optional_size, flags = struct.unpack_from("<HH", data, offset + 20)
    require(machine == 0x8664 and sections > 0 and optional_size >= 112 and
            offset + 24 + optional_size + sections * 40 <= len(data) and (flags & 0x0002) != 0,
            "Expected x64 PE executable image.")
    magic, = struct.unpack_from("<H", data, offset + 24)
    require(magic == 0x20B and bool(flags & 0x2000) == expect_dll, "Wrong PE32+ image kind.")
    return digest(data)


def case_name(name):
    # Gradle Kotlin Multiplatform desktop JUnit display identity, not a generic suffix stripper.
    match = re.fullmatch(r"([A-Za-z][A-Za-z0-9_]*)\(\)\[desktop\]", name)
    require(match is not None, "Wrong desktop JUnit testcase identity.")
    return match.group(1)


def verify_suite(raw, class_name, expected, loaded_sha=None):
    suite = ET.fromstring(raw)
    desktop_name = class_name.rsplit(".", 1)[-1] + "[desktop]"
    require(suite.tag == "testsuite" and suite.get("name") == desktop_name, "Wrong desktop JUnit suite identity.")
    cases = suite.findall("testcase")
    for attribute in ("failures", "errors", "skipped"):
        require(suite.get(attribute) == "0", "Failed, errored or skipped required suite: " + class_name)
    require(suite.get("tests") == str(len(cases)), "JUnit count differs from actual cases: " + class_name)
    seen = set()
    for case in cases:
        require(case.get("classname") == class_name, "Foreign JUnit testcase.")
        name = case_name(case.get("name", ""))
        require(name and name not in seen, "Duplicate or missing testcase name.")
        require(not any(case.find(tag) is not None for tag in ("failure", "error", "skipped")),
                "Required testcase was not executed successfully: " + name)
        seen.add(name)
    require(expected <= seen, "Missing exact required testcases: " + ", ".join(sorted(expected - seen)))
    result = {**digest(raw), "class": class_name, "suite": desktop_name, "tests": sorted(seen)}
    if loaded_sha is not None:
        output = "\n".join(element.text or "" for element in suite.findall("system-out"))
        matches = re.findall(r"(?m)^D3D11_PANAMA_LOADED_RESOURCE_SHA256=([a-f0-9]{64})\r?$", output)
        require(matches == [loaded_sha], "The exercised classloader DLL resource differs from the compiled DLL.")
        result["loadedResourceSha256"] = loaded_sha
    return result


def verify_artifacts(root):
    modules = root / D3D11
    fixtures = modules / "src/test/cpp"
    actual_sources = {path.relative_to(fixtures).with_suffix("").as_posix() for path in fixtures.rglob("*Test.cpp")}
    require(actual_sources == NATIVE_TESTS, "Native test source inventory differs; update the reviewed gate explicitly.")
    binaries = {}
    for name in sorted(NATIVE_TESTS):
        relative = D3D11 + "/build/native-tests/" + name + ".exe"
        binaries[relative] = verify_pe((root / relative).read_bytes(), expect_dll=False)
    libraries = {DLL: verify_pe((root / DLL).read_bytes(), expect_dll=True)}

    suites = {}
    for (module, klass), expected in sorted(REQUIRED_SUITES.items()):
        relative = module + "/build/test-results/desktopTest/TEST-" + klass + ".xml"
        loaded_sha = libraries[DLL]["sha256"] if klass == "arc.d3d11.PanamaBridgeTest" else None
        suites[relative] = verify_suite((root / relative).read_bytes(), klass, expected, loaded_sha)
    return {"nativeTests": binaries, "bridgeLibraries": libraries, "requiredSuites": suites}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", required=True)
    parser.add_argument("--compiler-version", required=True)
    parser.add_argument("--receipt", type=Path, required=True)
    args = parser.parse_args()
    require(re.fullmatch(r"[a-f0-9]{40}", args.source) is not None, "Invalid source commit.")
    actual = subprocess.check_output(["git", "-C", str(ROOT), "rev-parse", "HEAD"], text=True).strip()
    require(actual == args.source, "Receipt does not match the actual checked-out commit.")
    require(platform.system() == "Windows" and platform.machine().lower() in {"amd64", "x86_64"},
            "Actual Windows x64 process is required.")
    require(0 < len(args.compiler_version) < 200 and not any(c in args.compiler_version for c in "\r\n\0"),
            "Missing or malformed compiler identification.")
    receipt = {
        "source": actual,
        "scope": "windows-x64-no-gpu",
        "hardwareQualified": False,
        "compilerVersion": args.compiler_version,
        **verify_artifacts(ROOT),
    }
    # The receipt contains only reviewed relative artifact identities, named tests and SHA-256 hashes.
    with args.receipt.open("x", encoding="utf-8", newline="\n") as file:
        json.dump(receipt, file, indent=2, sort_keys=True)
        file.write("\n")
    print("Verified Windows x64 no-GPU receipt for", actual)


if __name__ == "__main__":
    main()
