"""Bounded diagnostic metadata for the exact required JUnit XMLs; never a qualification receipt."""
import argparse
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

from verify_receipt import ROOT, REQUIRED_SUITES, digest

MAX_XML_BYTES = 1024 * 1024
MAX_CASES = 256


def safe_identity(value):
    return value if re.fullmatch(r"[A-Za-z0-9_.$()\[\]-]{1,256}", value or "") else "<invalid>"


def inspect(root):
    results = {}
    for module, klass in sorted(REQUIRED_SUITES):
        relative = module + "/build/test-results/desktopTest/TEST-" + klass + ".xml"
        path = root / relative
        if not path.is_file() or path.is_symlink():
            results[relative] = {"status": "missing"}
            continue
        if path.stat().st_size > MAX_XML_BYTES:
            results[relative] = {"status": "oversized"}
            continue
        data = path.read_bytes()
        summary = digest(data)
        try:
            suite = ET.fromstring(data)
        except ET.ParseError:
            results[relative] = {**summary, "status": "malformed"}
            continue
        cases = suite.findall("testcase")
        if len(cases) > MAX_CASES:
            results[relative] = {**summary, "status": "too-many-cases"}
            continue
        results[relative] = {**summary, "status": "observed", "suite": safe_identity(suite.get("name")),
                             "counts": {key: int(suite.get(key)) if re.fullmatch(r"[0-9]{1,6}", suite.get(key) or "") else None
                                        for key in ("tests", "skipped", "errors", "failures")},
                             "cases": [{"name": safe_identity(case.get("name")), "class": safe_identity(case.get("classname")),
                                        "outcomes": [tag for tag in ("failure", "error", "skipped") if case.find(tag) is not None]}
                                       for case in cases]}
    return {"scope": "junit-diagnostic-only", "qualification": False, "results": results}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if re.fullmatch(r"[a-f0-9]{40}", args.source) is None:
        raise ValueError("Invalid source identity.")
    with args.output.open("x", encoding="utf-8", newline="\n") as file:
        json.dump({"source": args.source, **inspect(ROOT)}, file, indent=2, sort_keys=True)
        file.write("\n")


if __name__ == "__main__":
    main()
