#!/usr/bin/env python3
"""Packages ADB Module plugin directories under plugins/modules/* into deterministic ZIPs."""

from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parent.parent
MODULES_DIR = ROOT / "plugins" / "modules"
ZIPS_DIR = ROOT / "plugins" / "zips"


def build_module_zip(module_dir: Path, out_zip: Path) -> None:
    prop_file = module_dir / "module.prop"
    if not prop_file.is_file():
        raise FileNotFoundError(f"Missing module.prop in {module_dir}")

    out_zip.parent.mkdir(parents=True, exist_ok=True)
    files = sorted(p for p in module_dir.rglob("*") if p.is_file())
    with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for file_path in files:
            arcname = file_path.relative_to(module_dir).as_posix()
            info = zipfile.ZipInfo(arcname, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(info, file_path.read_bytes())


def main() -> int:
    if not MODULES_DIR.is_dir():
        return 0
    for mod_dir in sorted(p for p in MODULES_DIR.iterdir() if p.is_dir()):
        out_zip = ZIPS_DIR / f"omnishizuku-{mod_dir.name}.zip"
        build_module_zip(mod_dir, out_zip)
        print(f"Built {out_zip.relative_to(ROOT)} ({out_zip.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
