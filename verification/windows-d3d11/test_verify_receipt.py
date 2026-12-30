"""Synthetic negative controls only; no Gradle, native executable, or GPU is started."""
from pathlib import Path
import json
import struct
import tempfile
import unittest
import xml.etree.ElementTree as ET

import verify_receipt as gate
import inspect_results


def pe(dll):
    data = bytearray(512)
    data[:2] = b"MZ"
    offset = 128
    struct.pack_into("<I", data, 0x3C, offset)
    data[offset:offset + 4] = b"PE\0\0"
    struct.pack_into("<HH", data, offset + 4, 0x8664, 1)
    struct.pack_into("<HH", data, offset + 20, 240, 0x0002 | (0x2000 if dll else 0))
    struct.pack_into("<H", data, offset + 24, 0x20B)
    if dll:
        # Two synthetic sections. The table maps names to ordinals in reverse order.
        data.extend(bytes(2560))
        struct.pack_into("<H", data, offset + 6, 2)
        struct.pack_into("<III", data, offset + 24 + 108, 16, 0x2000, 2048)
        for index, (base, start, size, flags) in enumerate(((0x1000, 512, 512, 0x60000020), (0x2000, 1024, 2048, 0x40000040))):
            header = offset + 24 + 240 + 40 * index
            struct.pack_into("<IIII", data, header + 8, size, base, size, start)
            struct.pack_into("<I", data, header + 36, flags)
        count = len(gate.EXPORTS)
        struct.pack_into("<IIIII", data, 1024 + 20, count, count, 0x2040, 0x2100, 0x2200)
        cursor = 0x280
        for index, name in enumerate(sorted(gate.EXPORTS)):
            struct.pack_into("<I", data, 1024 + 0x40 + index * 4, 0x1000 + index)
            struct.pack_into("<I", data, 1024 + 0x100 + index * 4, 0x2000 + cursor)
            struct.pack_into("<H", data, 1024 + 0x200 + index * 2, count - index - 1)
            encoded = name.encode("ascii") + b"\0"
            data[1024 + cursor:1024 + cursor + len(encoded)] = encoded
            cursor += len(encoded)
    return bytes(data)


def suite(klass, names):
    root = ET.Element("testsuite", name=klass.rsplit(".", 1)[-1] + "[desktop]",
                      tests=str(len(names)), failures="0", errors="0", skipped="0")
    for name in names:
        ET.SubElement(root, "testcase", classname=klass, name=name + "()[desktop]")
    return root


class WindowsReceiptTest(unittest.TestCase):

    def test_exact_x64_dll_and_exe(self):
        for dll in (False, True):
            with self.subTest(dll=dll):
                data = pe(dll)
                expected = gate.digest(data)
                if dll:
                    expected["exports"] = sorted(gate.EXPORTS)
                self.assertEqual(gate.verify_pe(data, expect_dll=dll), expected)
                with self.assertRaisesRegex(ValueError, "image kind"):
                    gate.verify_pe(data, expect_dll=not dll)

    def test_both_dispatch_exports_required_in_actual_table(self):
        self.assertEqual((19, 15, 34), (len(gate.JNI_METHODS), len(gate.PANAMA_METHODS), len(gate.EXPORTS)))
        for symbol in (b"arc_d3d11_dispatch_v1", b"Java_arc_d3d11_Native_dispatch"):
            data = pe(True)
            self.assertIn(symbol.decode(), gate.EXPORTS)
            changed = data.replace(symbol, symbol[:-1] + b"X") + symbol + b"\0"
            with self.subTest(symbol=symbol), self.assertRaisesRegex(ValueError, "Wrong D3D11 export, expected"):
                gate.verify_pe(changed, expect_dll=True)

    def test_invalid_export_tables_rejected(self):
        for offset, fmt, value, reason in (
            (128 + 24 + 108, "I", 0, "Missing export directory"),
            (128 + 24 + 116, "I", 39, "Invalid export directory"),
            (1024 + 20, "I", 33, "count"),
            (1024 + 24, "I", 35, "count"),
            (1024 + 0x200, "H", 0, "ordinal"),
            (1024 + 0x40, "I", 0, "RVA"),
            (1024 + 0x40, "I", 0x2001, "Forwarded"),
            (1024 + 0x100, "I", 0xffffffff, "RVA"),
            (128 + 24 + 240 + 36, "I", 0x40000040, "Non-executable"),
        ):
            changed = bytearray(pe(True))
            struct.pack_into("<" + fmt, changed, offset, value)
            with self.subTest(offset=offset, value=value), self.assertRaisesRegex(ValueError, reason):
                gate.verify_pe(changed, expect_dll=True)

    def test_dispatch_cases_cannot_be_omitted_or_replaced(self):
        klass = "arc.d3d11.PanamaDispatchTest"
        expected = gate.REQUIRED_SUITES[(gate.D3D11, klass)]
        self.assertEqual(2, len(expected))
        bridge = "arc.d3d11.PanamaBridgeTest"
        self.assertEqual(7, len(gate.REQUIRED_SUITES[(gate.D3D11, bridge)]))
        with self.assertRaisesRegex(ValueError, "suite identity"):
            gate.verify_suite(ET.tostring(suite(bridge, sorted(expected))), klass, expected)
        self.assertEqual(18, sum(map(len, gate.REQUIRED_SUITES.values())))
        for name in ("validatesDispatchBeforeAccess", "actualDispatchNoGpu"):
            self.assertIn(name, expected)
            for replacement in (set(), {"unrelatedTest"}):
                document = suite(klass, sorted((expected - {name}) | replacement))
                with self.subTest(name=name, replacement=replacement), self.assertRaisesRegex(ValueError, name):
                    gate.verify_suite(ET.tostring(document), klass, expected)
        document = suite(klass, sorted(expected))
        document.set("tests", "1")
        with self.assertRaisesRegex(ValueError, "count differs"):
            gate.verify_suite(ET.tostring(document), klass, expected)

    def test_wrong_architecture_and_truncation_rejected(self):
        changed = bytearray(pe(True))
        struct.pack_into("<H", changed, 128 + 4, 0x14C)
        with self.assertRaisesRegex(ValueError, "x64"):
            gate.verify_pe(changed, expect_dll=True)
        for data in (b"not an executable", pe(True)[:128], pe(True)[:300]):
            with self.subTest(data=data[:16]), self.assertRaises(ValueError):
                gate.verify_pe(data, expect_dll=True)

    def test_required_actual_named_cases(self):
        class_name = "arc.d3d11.PanamaBridgeTest"
        expected = gate.REQUIRED_SUITES[(gate.D3D11, class_name)]
        raw = ET.tostring(suite(class_name, sorted(expected)))
        result = gate.verify_suite(raw, class_name, expected)
        self.assertEqual(sorted(expected), result["tests"])
        self.assertEqual("PanamaBridgeTest[desktop]", result["suite"])
        wrong = sorted(expected)
        wrong[0] = "unrelatedTest"
        with self.assertRaisesRegex(ValueError, "Missing exact"):
            gate.verify_suite(ET.tostring(suite(class_name, wrong)), class_name, expected)

    def test_wrong_target_plain_suite_or_foreign_case_cannot_pass(self):
        class_name = "arc.d3d11.PanamaBridgeTest"
        expected = gate.REQUIRED_SUITES[(gate.D3D11, class_name)]
        names = sorted(expected)
        for invalid in ("PanamaBridgeTest[jvm]", "PanamaBridgeTest", class_name + "[desktop]", class_name):
            document = suite(class_name, names)
            document.set("name", invalid)
            with self.subTest(suite=invalid), self.assertRaisesRegex(ValueError, "suite identity"):
                gate.verify_suite(ET.tostring(document), class_name, expected)
        for invalid in (names[0] + "()[wasmJs]", names[0] + "()", names[0] + "[desktop]"):
            document = suite(class_name, names)
            document.find("testcase").set("name", invalid)
            with self.subTest(case=invalid), self.assertRaisesRegex(ValueError, "testcase identity"):
                gate.verify_suite(ET.tostring(document), class_name, expected)
        document = suite(class_name, names)
        document.find("testcase").set("classname", "foreign.PanamaBridgeTest")
        with self.assertRaisesRegex(ValueError, "Foreign"):
            gate.verify_suite(ET.tostring(document), class_name, expected)

    def test_diagnostic_summary_only_includes_exact_named_results_without_logs(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            module, klass = next(iter(gate.REQUIRED_SUITES))
            relative = module + "/build/test-results/desktopTest/TEST-" + klass + ".xml"
            result = root / relative
            result.parent.mkdir(parents=True)
            document = suite(klass, ["oneCase"])
            ET.SubElement(document, "system-out").text = "private-log-sentinel"
            result.write_bytes(ET.tostring(document))
            report = inspect_results.inspect(root)
            self.assertEqual(report["scope"], "junit-diagnostic-only")
            self.assertFalse(report["qualification"])
            self.assertEqual(len(report["results"]), len(gate.REQUIRED_SUITES))
            self.assertEqual(report["results"][relative]["suite"], klass.rsplit(".", 1)[-1] + "[desktop]")
            self.assertTrue(any(value["status"] == "missing" for value in report["results"].values()))
            self.assertNotIn("private-log-sentinel", json.dumps(report))

    def test_skipped_duplicate_or_failed_cannot_pass(self):
        class_name = "arc.d3d11.PanamaBridgeTest"
        names = sorted(gate.REQUIRED_SUITES[(gate.D3D11, class_name)])
        expected = set(names)
        for status in ("skipped", "failure", "error"):
            document = suite(class_name, names)
            ET.SubElement(document.find("testcase"), status)
            with self.subTest(status=status), self.assertRaisesRegex(ValueError, "not executed"):
                gate.verify_suite(ET.tostring(document), class_name, expected)
        document = suite(class_name, names)
        document.set("skipped", "1")
        with self.assertRaisesRegex(ValueError, "skipped"):
            gate.verify_suite(ET.tostring(document), class_name, expected)
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            gate.verify_suite(ET.tostring(suite(class_name, names + [names[0]])), class_name, expected)

    def test_exercised_resource_must_match_compiled_dll(self):
        class_name = "arc.d3d11.PanamaBridgeTest"
        expected = gate.REQUIRED_SUITES[(gate.D3D11, class_name)]
        loaded_sha = gate.digest(pe(True))["sha256"]
        document = suite(class_name, sorted(expected))
        with self.assertRaisesRegex(ValueError, "classloader DLL resource"):
            gate.verify_suite(ET.tostring(document), class_name, expected, loaded_sha)
        output = ET.SubElement(document, "system-out")
        output.text = "D3D11_PANAMA_LOADED_RESOURCE_SHA256=" + "0" * 64
        with self.assertRaisesRegex(ValueError, "classloader DLL resource"):
            gate.verify_suite(ET.tostring(document), class_name, expected, loaded_sha)
        output.text = "D3D11_PANAMA_LOADED_RESOURCE_SHA256=" + loaded_sha
        self.assertEqual(loaded_sha, gate.verify_suite(ET.tostring(document), class_name, expected, loaded_sha)["loadedResourceSha256"])

    def test_powershell_dotted_gradle_properties_are_quoted_as_one_argument(self):
        workflow = (gate.ROOT / ".github/workflows/verify-windows-d3d.yml").read_text(encoding="utf-8")
        lines = [line.strip() for line in workflow.splitlines() if "-Parc.localDesktop=true" in line]
        self.assertEqual(lines, ['"-Parc.localDesktop=true" "-Parc.d3d.compiler=$compiler" "-Parc.nativeTests.compiler=$compiler"'])

    def test_platform_render_ownership_cases_are_mandatory(self):
        klass = "arc.d3d.D3dRenderOwnershipTest"
        expected = gate.REQUIRED_SUITES[(gate.COMMON, klass)]
        for name in sorted(expected):
            document = suite(klass, sorted(expected - {name}))
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, name):
                gate.verify_suite(ET.tostring(document), klass, expected)

    def test_close_ownership_cases_are_mandatory(self):
        klass = "arc.d3d.D3dCloseOwnershipTest"
        expected = gate.REQUIRED_SUITES[(gate.COMMON, klass)]
        for name in sorted(expected):
            document = suite(klass, sorted(expected - {name}))
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, name):
                gate.verify_suite(ET.tostring(document), klass, expected)

    def test_diagnostics_uploads_ownership_xml(self):
        workflow = (gate.ROOT / ".github/workflows/verify-windows-d3d.yml").read_text(encoding="utf-8")
        for (module, klass) in gate.REQUIRED_SUITES:
            path = module + "/build/test-results/desktopTest/TEST-" + klass + ".xml"
            with self.subTest(path=path):
                self.assertIn(path, workflow)

    def test_actual_inventory_requires_every_fixture(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            for name in gate.NATIVE_TESTS:
                source = root / gate.D3D11 / "src/test/cpp" / (name + ".cpp")
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text("// synthetic test source\n", encoding="utf-8")
                binary = root / gate.D3D11 / "build/native-tests" / (name + ".exe")
                binary.parent.mkdir(parents=True, exist_ok=True)
                binary.write_bytes(pe(False))
            library = root / gate.DLL
            library.parent.mkdir(parents=True, exist_ok=True)
            library.write_bytes(pe(True))
            for (module, klass), names in gate.REQUIRED_SUITES.items():
                result = root / module / "build/test-results/desktopTest" / ("TEST-" + klass + ".xml")
                result.parent.mkdir(parents=True, exist_ok=True)
                document = suite(klass, sorted(names))
                if klass == "arc.d3d11.PanamaBridgeTest":
                    ET.SubElement(document, "system-out").text = (
                        "D3D11_PANAMA_LOADED_RESOURCE_SHA256=" + gate.digest(pe(True))["sha256"]
                    )
                result.write_bytes(ET.tostring(document))
            artifacts = gate.verify_artifacts(root)
            self.assertEqual(sorted(gate.EXPORTS), artifacts["bridgeLibraries"][gate.DLL]["exports"])
            self.assertEqual(6, len(artifacts["nativeTests"]))
            self.assertIn(gate.D3D11 + "/build/native-tests/panamaCallTest.exe", artifacts["nativeTests"])
            self.assertEqual(len(gate.NATIVE_TESTS), len(artifacts["nativeTests"]))
            self.assertEqual(len(gate.REQUIRED_SUITES), len(artifacts["requiredSuites"]))
            added = root / gate.D3D11 / "src/test/cpp/nested/unknownTest.cpp"
            added.parent.mkdir()
            added.write_text("// unknown candidate\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "inventory differs"):
                gate.verify_artifacts(root)
            added.unlink()
            library.unlink()
            with self.assertRaises(FileNotFoundError):
                gate.verify_artifacts(root)


if __name__ == "__main__":
    unittest.main()
