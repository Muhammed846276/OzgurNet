#!/usr/bin/env python3
"""Paketlenmiş Electron uygulamalarından indirilebilir sürümler üretir."""
import os
import shutil
import stat
import tarfile
import tempfile
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DIST = ROOT / "dist"
REL = DIST / "releases"
REL.mkdir(parents=True, exist_ok=True)
VERSION = "2.1.0"


def zip_dir(src: Path, out: Path):
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for p in src.rglob("*"):
            if p.is_symlink():
                continue
            z.write(p, p.relative_to(src.parent))


def tar_dir(src: Path, out: Path):
    with tarfile.open(out, "w:gz") as t:
        t.add(src, arcname=src.name)


def ar_member(name: str, data: bytes) -> bytes:
    header = (
        name.ljust(16)[:16]
        + str(int(time.time())).ljust(12)[:12]
        + "0".ljust(6)
        + "0".ljust(6)
        + "100644".ljust(8)[:8]
        + str(len(data)).ljust(10)[:10]
        + "`\n"
    ).encode("ascii")
    if len(data) % 2:
        data += b"\n"
    return header + data


def build_deb(linux_app: Path, out: Path):
    with tempfile.TemporaryDirectory(dir="/tmp/opencode") as td:
        base = Path(td)
        ctrl = base / "ctrl"
        data = base / "data"
        (ctrl / "DEBIAN").mkdir(parents=True)
        (data / "usr/share/ozgurnet").mkdir(parents=True)
        (data / "usr/bin").mkdir(parents=True)
        (data / "usr/share/applications").mkdir(parents=True)
        (data / "usr/share/icons/hicolor/512x512/apps").mkdir(parents=True)

        (ctrl / "DEBIAN/control").write_text(
            "Package: ozgurnet\n"
            f"Version: {VERSION}\n"
            "Section: net\n"
            "Priority: optional\n"
            "Architecture: amd64\n"
            "Maintainer: OzgurNet <ozgurnet@example.com>\n"
            "Depends: libc6 (>= 2.14), libgcc-s1, libgtk-3-0 | libgtk-3-0t64, libnss3, libasound2 | libasound2t64, libxss1, libxtst6, libdrm2, libgbm1, libxkbcommon0\n"
            "Description: One-tap local DPI bypass proxy\n"
            "  ÖzgürNet, sunucusuz yerel DPI-bypass proxy uygulamasıdır.\n",
            encoding="utf-8",
        )

        shutil.copytree(linux_app, data / "usr/share/ozgurnet", dirs_exist_ok=True)
        launcher = data / "usr/bin/ozgurnet"
        launcher.write_text('#!/bin/sh\nexec /usr/share/ozgurnet/OzgurNet "$@"\n', encoding="utf-8")
        launcher.chmod(0o755)
        (data / "usr/share/applications/ozgurnet.desktop").write_text(
            "[Desktop Entry]\n"
            "Type=Application\n"
            "Name=ÖzgürNet\n"
            "Comment=Açık internet, tek dokunuş\n"
            "Exec=/usr/bin/ozgurnet\n"
            "Icon=ozgurnet\n"
            "Categories=Network;\n"
            "Terminal=false\n",
            encoding="utf-8",
        )
        shutil.copy(ROOT / "build/icon.png", data / "usr/share/icons/hicolor/512x512/apps/ozgurnet.png")

        for p in (data / "usr/share/ozgurnet").rglob("*"):
            if p.is_file() and (p.suffix in (".so", ".pak", ".bin") or not p.suffix):
                p.chmod(p.stat().st_mode | stat.S_IXUSR)

        control_tar = base / "control.tar.gz"
        data_tar = base / "data.tar.gz"
        with tarfile.open(control_tar, "w:gz") as t:
            t.add(ctrl / "DEBIAN/control", arcname="DEBIAN/control")
        with tarfile.open(data_tar, "w:gz") as t:
            for child in sorted(data.iterdir()):
                t.add(child, arcname=str(child.relative_to(data)))
        deb = b"!<arch>\n"
        deb += ar_member("debian-binary", b"2.0\n")
        deb += ar_member("control.tar.gz", control_tar.read_bytes())
        deb += ar_member("data.tar.gz", data_tar.read_bytes())
        out.write_bytes(deb)


def main():
    win = DIST / "OzgurNet-win32-x64"
    mac_x64 = DIST / "OzgurNet-darwin-x64"
    mac_arm = DIST / "OzgurNet-darwin-arm64"
    linux = DIST / "OzgurNet-linux-x64"

    zip_dir(win, REL / f"OzgurNet-{VERSION}-windows-x64.zip")
    tar_dir(mac_x64, REL / f"OzgurNet-{VERSION}-macos-x64.tar.gz")
    tar_dir(mac_arm, REL / f"OzgurNet-{VERSION}-macos-arm64.tar.gz")
    tar_dir(linux, REL / f"OzgurNet-{VERSION}-linux-x64.tar.gz")
    build_deb(linux, REL / f"OzgurNet_{VERSION}_amd64.deb")

    for p in sorted(REL.iterdir()):
        print(p.name, f"{p.stat().st_size / 1024 / 1024:.1f} MB")


if __name__ == "__main__":
    main()
