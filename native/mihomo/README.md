# Optional mihomo JNI core

The APK contains no mihomo binary. The proxy page reads the public GitLab
`mihomo-core` branch and downloads the Android arm64 JNI shared library stored
there. The former standalone executable renamed to `libmihomo.so` cannot be
loaded with `System.load`.

This build pins upstream mihomo `v1.19.17` and adds JNI API 1. It omits the upstream
CLI and the `with_gvisor` build tag, strips debug symbols, and includes no dashboard
or geodata assets. It retains mihomo's proxy protocols; it does not provide a VPN
or TUN service. Android arm64 is the application's currently packaged ABI.

Build only the shared library with Go 1.22+ and an installed Android NDK:

```sh
export ANDROID_NDK_HOME=/path/to/android-ndk
python3 native/mihomo/build.py --output _build/mihomo-core
```

The output contains `libmihomo-<version>-arm64-v8a.so`, local build metadata in
`manifest.json`, `LICENSE`, `go.sum`, and `mihomo-source.tar.gz`. `VERSION` in
`build.py` follows the upstream version without an application-specific suffix.
A manually started GitLab pipeline with
`BUILD_MIHOMO_CORE=1` builds these artifacts without building an APK.

Publish the versioned `.so` at the root of the `mihomo-core` branch in
`FengGuan/AppMarket`, alongside its license and corresponding source archive.
Keep exactly one current `libmihomo-<version>-arm64-v8a.so` at the branch root:
replace the previous filename and commit the change together. Git history retains
older versions. This branch contains only the distributed core and its source
information; application source remains on the normal development branch.

The app lists filenames through the repository tree API, extracts the version
from the `.so` filename, and reads size and SHA-256 from the GitLab file API's HEAD
headers. It downloads the raw file at the returned commit, so the metadata and
binary refer to the same revision. No Package Registry, release, remote manifest
or app-embedded token is involved.

```text
https://gitlab.com/FengGuan/AppMarket/-/tree/mihomo-core
https://gitlab.com/FengGuan/AppMarket/-/raw/mihomo-core/libmihomo-1.19.17-arm64-v8a.so
```

Downloads stream into app-private storage. Size, SHA-256, ABI, ELF shared-library
format and JNI API must match before use. The local active manifest is replaced
only after the download is complete. Failed downloads leave the installed core
intact. The shared library is marked read-only and loaded with `System.load`;
no root, Shizuku or shared-storage executable is used by the app.

A loaded Go runtime stays in the app process. An updated core takes effect after
restarting the app; stopping and starting the proxy continues using the loaded
version until then.
