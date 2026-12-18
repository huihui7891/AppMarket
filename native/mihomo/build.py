#!/usr/bin/env python3
"""Build the optional Android arm64 JNI core outside the Android/APK build."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import shutil
import subprocess
import tarfile
import tempfile

VERSION = "1.19.17"
UPSTREAM = "v1.19.17"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    source = Path(__file__).resolve().parent
    output = args.output.resolve()
    ndk_path = os.environ.get("ANDROID_NDK_HOME") or os.environ.get("ANDROID_NDK_ROOT")
    if not ndk_path:
        parser.error("Set ANDROID_NDK_HOME to an installed Android NDK")
    host = "darwin-x86_64" if platform.system() == "Darwin" else "linux-x86_64"
    toolchain = Path(ndk_path) / "toolchains/llvm/prebuilt" / host
    compiler = Path(os.environ.get("CC", str(toolchain / "bin/aarch64-linux-android26-clang")))
    if not compiler.is_file():
        parser.error(f"Android arm64 C compiler not found: {compiler}")
    go = shutil.which("go")
    if not go:
        parser.error("Go 1.22 or newer is required")
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="appmarket-mihomo-build-") as temporary:
        work = Path(temporary)
        for name in ["go.mod", "go.sum", "main.go", "bridge.c"]:
            if (source / name).exists():
                shutil.copy2(source / name, work / name)
        env = os.environ.copy()
        env.update(GOOS="android", GOARCH="arm64", CGO_ENABLED="1", CC=str(compiler))
        subprocess.run([
            go, "build", "-mod=mod", "-trimpath", "-buildmode=c-shared",
            "-ldflags", f"-s -w -buildid= -X main.version={VERSION} "
            f"-X github.com/metacubex/mihomo/constant.Version={VERSION} "
            "-extldflags=-Wl,-z,max-page-size=16384",
            "-o", str(work / "libmihomo.so"), ".",
        ], cwd=work, env=env, check=True, timeout=1800)
        binary = work / "libmihomo.so"
        data = binary.read_bytes()
        if data[:6] != b"\x7fELF\x02\x01" or int.from_bytes(data[16:18], "little") != 3 or int.from_bytes(data[18:20], "little") != 183:
            raise RuntimeError("Expected an Android arm64 ELF shared library")
        file_name = f"libmihomo-{VERSION}-arm64-v8a.so"
        manifest = {
            "version": VERSION, "upstream": UPSTREAM, "abi": "arm64-v8a", "api": 1,
            "file": file_name, "size": len(data), "sha256": hashlib.sha256(data).hexdigest(),
        }
        shutil.copy2(binary, output / file_name)
        (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
        # Retain the exact module checksums and source for an independently distributed GPL core.
        if (work / "go.sum").exists():
            shutil.copy2(work / "go.sum", output / "go.sum")
        module = subprocess.run([go, "mod", "download", "-json", f"github.com/metacubex/mihomo@{UPSTREAM}"],
                                cwd=work, env=env, capture_output=True, text=True, check=True, timeout=120)
        upstream_dir = Path(json.loads(module.stdout)["Dir"])
        shutil.copy2(upstream_dir / "LICENSE", output / "LICENSE")
        with tarfile.open(output / "mihomo-source.tar.gz", "w:gz") as archive:
            archive.add(upstream_dir, arcname=f"mihomo-{UPSTREAM}")
            for name in ["go.mod", "go.sum", "main.go", "bridge.c"]:
                if (work / name).exists():
                    archive.add(work / name, arcname=f"appmarket-jni/{name}")
            archive.add(Path(__file__), arcname="appmarket-jni/build.py")
        print(json.dumps(manifest, indent=2))
        print(f"Core artifacts: {output}")


if __name__ == "__main__":
    main()
