"""Offline checks for accompanying notices; no build/device/network operations."""

import argparse
import hashlib
import json
import re
import struct
import zipfile
from pathlib import Path


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def regenerate_psl(psl_path: Path) -> bytes:
    rules, exceptions = set(), set()
    for line in psl_path.read_bytes().splitlines():
        if not line.strip() or line.startswith(b"//"):
            continue
        if line.startswith(b"!"):
            exceptions.add(line[1:])
        else:
            rules.add(line)
    rules_bytes = b"".join(line + b"\n" for line in sorted(rules))
    exceptions_bytes = b"".join(line + b"\n" for line in sorted(exceptions))
    return (
        struct.pack(">I", len(rules_bytes))
        + rules_bytes
        + struct.pack(">I", len(exceptions_bytes))
        + exceptions_bytes
    )


def verify_legal_assets(legal_dir: Path) -> list[str]:
    notices_path = legal_dir / "THIRD_PARTY_NOTICES.md"
    assert notices_path.is_file(), f"Missing {notices_path}"
    notices_text = notices_path.read_text(encoding="utf-8")
    linked = sorted(
        {
            target
            for target in re.findall(r"\[[^\]]+\]\(([^)]+)\)", notices_text)
            if not target.startswith(("http://", "https://", "#"))
        }
    )
    required = {
        "GPL-2.0.txt",
        "JLATEXMATH-GPL.txt",
        "JLATEXMATH-OFL.txt",
        "JLATEXMATH-KNUTH-LICENSE.txt",
        "JLATEXMATH-DSROM-LICENSE.txt",
        "MPL-2.0.txt",
        "PUBLIC_SUFFIX_LIST-NOTICE.txt",
        "PUBLIC_SUFFIX_LIST.dat",
        *linked,
    }
    for name in sorted(required):
        assert (legal_dir / name).is_file(), f"Missing legal notice file: {legal_dir / name}"
    return sorted(required)


def verify_current(root: Path, folder: Path, evidence: dict) -> None:
    for name, expected in evidence["material_hashes"].items():
        assert digest(folder / name) == expected, f"License material changed: {name}"
    assert "PUBLIC_SUFFIX_LIST.dat" in evidence["material_hashes"], "MPL source missing"
    legal_dir = root / "app/src/main/assets/legal"
    checked_notices = verify_legal_assets(legal_dir)
    assert digest(legal_dir / "PUBLIC_SUFFIX_LIST.dat") == digest(folder / "PUBLIC_SUFFIX_LIST.dat"), (
        "assets/legal/PUBLIC_SUFFIX_LIST.dat diverges from docs/licenses/PUBLIC_SUFFIX_LIST.dat"
    )
    regenerated = regenerate_psl(folder / "PUBLIC_SUFFIX_LIST.dat")
    apk_path = root / "app/build/outputs/apk/release/app-release-unsigned.apk"
    if apk_path.is_file():
        with zipfile.ZipFile(apk_path) as apk:
            assert regenerated == apk.read("assets/PublicSuffixDatabase.list"), (
                "MPL source does not regenerate packaged asset"
            )
            assert "assets/legal/THIRD_PARTY_NOTICES.md" in apk.namelist(), (
                "THIRD_PARTY_NOTICES.md missing from release APK"
            )
        print(
            f"PASS (current): {len(evidence['material_hashes'])} material hashes, "
            f"{len(checked_notices)} legal notice files, and {apk_path.relative_to(root)} PSL asset verified"
        )
    else:
        print(
            f"PASS (current, no APK built): {len(evidence['material_hashes'])} material hashes "
            f"and {len(checked_notices)} legal notice files verified"
        )


def verify_historical(root: Path, folder: Path, evidence: dict) -> None:
    assert digest(root / evidence["apk"]["path"]) == evidence["apk"]["sha256"], "APK changed"
    assert digest(root / evidence["dependency_report"]["path"]) == evidence["dependency_report"]["sha256"], (
        "Dependency report changed"
    )
    for name, expected in evidence["material_hashes"].items():
        assert digest(folder / name) == expected, f"License material changed: {name}"
    coords = {item["coordinate"] for item in evidence["coordinates"]}
    assert len(coords) == len(evidence["coordinates"]), "Duplicate coordinates"
    for name in ("commonmark", "commonmark-ext-autolink", "commonmark-ext-gfm-tables"):
        item = next(item for item in evidence["coordinates"] if item["coordinate"] == f"org.commonmark:{name}:0.24.0")
        assert any(entry["material"] == "COMMONMARK-BSD-2-Clause.txt" for entry in item["license_entries"]), (
            "CommonMark notice missing"
        )
    assert "AUTOLINK-MIT.txt" in evidence["material_hashes"], "Autolink notice missing"
    assert "PUBLIC_SUFFIX_LIST.dat" in evidence["material_hashes"], "MPL source missing"
    assert evidence["public_suffix_list"]["regenerated_apk_asset_match"], "MPL source mismatch"
    regenerated = regenerate_psl(folder / "PUBLIC_SUFFIX_LIST.dat")
    with zipfile.ZipFile(root / evidence["apk"]["path"]) as apk:
        assert regenerated == apk.read("assets/PublicSuffixDatabase.list"), (
            "MPL source does not regenerate packaged asset"
        )
    jlatex = next(item for item in evidence["coordinates"] if item["coordinate"] == "ru.noties:jlatexmath-android:0.2.0")
    assert any(entry["material"].startswith("JLATEXMATH-") for entry in jlatex["license_entries"]), (
        "JLaTeXMath font licence evidence missing"
    )
    assert {entry["material"] for entry in jlatex["license_entries"]} >= {
        "JLATEXMATH-OFL.txt", "JLATEXMATH-KNUTH-LICENSE.txt", "JLATEXMATH-DSROM-LICENSE.txt",
    }, "JLaTeXMath ships release+debug per THIRD_PARTY_NOTICES.md §boundaries and assets/legal/; font licences must be evidenced"
    print(f"PASS: {len(coords)} coordinates, {len(evidence['material_hashes'])} exact material hashes; APK unchanged")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--current",
        action="store_true",
        help="Verify current release APK PublicSuffixDatabase.list and app/src/main/assets/legal/ notices.",
    )
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[2]
    folder = root / "docs/licenses"
    evidence = json.loads((folder / "evidence.json").read_text(encoding="utf-8"))
    historical_apk = root / evidence["apk"]["path"]
    if args.current or not historical_apk.exists():
        verify_current(root, folder, evidence)
    else:
        verify_historical(root, folder, evidence)


if __name__ == "__main__":
    main()
