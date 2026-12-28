#!/usr/bin/env python3
"""Build and publish one verified Android APK from an isolated staged source tree."""
import argparse
from contextlib import contextmanager
import json
import os
from pathlib import Path
import re
import shutil
import signal
import stat
import subprocess
import sys
import tempfile
import time
import zipfile

ROOT = Path(__file__).resolve().parent
CONFIG = ROOT / 'buildSrc/src/main/kotlin/ProjectConfig.kt'
STATE_DIR = Path(os.environ['APPMARKET_ALPHA_STATE_DIR']).resolve()
OUTPUT_DIR = Path(os.environ['APPMARKET_ALPHA_OUTPUT_DIR']).resolve()
METADATA = ROOT / 'app/android/build/outputs/apk/release/output-metadata.json'
VERSION = re.compile(rb'(?m)^[ \t]*const val VERSION_NAME[ \t]*=[ \t]*"([^"]+)"')
COUNT = re.compile(rb'(?:Alpha|RC)[1-9][0-9]*$')
BASELINE = re.compile(rb'[0-9]+\.[0-9]+\.[0-9]+(?:[A-Za-z][A-Za-z0-9]*)?')
CODE = re.compile(rb'(?m)^[ \t]*const val VERSION_CODE[ \t]*=[ \t]*([0-9]+)')


def match_one(pattern: re.Pattern[bytes], data: bytes) -> re.Match[bytes]:
    matches = list(pattern.finditer(data))
    if len(matches) != 1:
        raise ValueError(f'Expected exactly one declaration matching {pattern.pattern!r}; found {len(matches)}')
    return matches[0]


def atomic_write(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    mode = stat.S_IMODE(path.stat().st_mode) if path.exists() else 0o600
    fd, tmp_name = tempfile.mkstemp(prefix=f'.{path.name}.', suffix='.tmp', dir=path.parent)
    try:
        with os.fdopen(fd, 'wb') as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.chmod(tmp_name, mode)
        os.replace(tmp_name, path)
    finally:
        Path(tmp_name).unlink(missing_ok=True)


def process_is_build_owner(pid: int) -> bool:
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    except PermissionError:
        return True

    cmdline = Path(f'/proc/{pid}/cmdline')
    try:
        raw = cmdline.read_bytes().replace(b'\0', b' ')
    except OSError:
        # If procfs is restricted, prefer a safe false-positive lock over two concurrent builds.
        return True
    return b'build-channel.py' in raw


@contextmanager
def build_lock():
    """One Linux-side lock shared by Alpha, RC and Release builds."""
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    lock = STATE_DIR / 'active'
    try:
        lock.mkdir()
    except FileExistsError:
        pid_file = lock / 'pid'
        stale = False
        try:
            pid = int(pid_file.read_text(encoding='ascii').strip())
            stale = not process_is_build_owner(pid)
        except (OSError, ValueError):
            # Legacy locks and incomplete locks have no reliable owner metadata.
            # Fail closed rather than stealing a possibly active build.
            stale = False
        if not stale:
            raise ValueError(f'Another build is active: {lock}') from None
        shutil.rmtree(lock, ignore_errors=True)
        try:
            lock.mkdir()
        except FileExistsError:
            raise ValueError(f'Could not acquire build lock: {lock}') from None

    atomic_write(lock / 'pid', f'{os.getpid()}\n'.encode('ascii'))
    try:
        yield
    finally:
        try:
            (lock / 'pid').unlink(missing_ok=True)
            lock.rmdir()
        except OSError:
            pass


def counter_path(channel: str) -> Path:
    return STATE_DIR / ('state.json' if channel == 'alpha' else 'rc-state.json')


def next_number(channel: str, base: str) -> int:
    path = counter_path(channel)
    if not path.exists():
        return 1
    state = json.loads(path.read_text(encoding='utf-8'))
    if (not isinstance(state, dict) or not isinstance(state.get('base'), str)
            or not BASELINE.fullmatch(state['base'].encode('utf-8'))
            or type(state.get('last_success')) is not int or state['last_success'] < 1):
        raise ValueError(f'Invalid {channel} counter: {path}')
    return state['last_success'] + 1 if state['base'] == base else 1


def verify_output(name: str, code: int) -> Path:
    try:
        metadata = json.loads(METADATA.read_text(encoding='utf-8'))
        elements = metadata['elements']
        if not isinstance(elements, list) or len(elements) != 1:
            raise ValueError('Expected exactly one release APK in output-metadata.json')
        entry = elements[0]
        apk = (METADATA.parent / entry['outputFile']).resolve()
    except (OSError, KeyError, TypeError, json.JSONDecodeError) as error:
        raise ValueError(f'Unable to read Android APK output metadata: {error}') from error

    if (entry.get('versionName') != name or entry.get('versionCode') != code
            or apk.parent != METADATA.parent.resolve() or apk.suffix.lower() != '.apk'
            or not apk.is_file() or apk.stat().st_size <= 1024):
        raise ValueError(f'APK metadata or file does not match {name}, versionCode {code}')

    try:
        with zipfile.ZipFile(apk) as archive:
            bad_member = archive.testzip()
            if bad_member is not None:
                raise ValueError(f'APK ZIP integrity check failed at {bad_member}')
    except (OSError, zipfile.BadZipFile) as error:
        raise ValueError(f'APK is not a valid ZIP archive: {error}') from error

    apksigner = shutil.which('apksigner')
    if not apksigner:
        raise ValueError('apksigner is unavailable; check Android Build Tools and PATH')
    verified = subprocess.run([apksigner, 'verify', str(apk)],
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                              text=True, check=False)
    if verified.returncode:
        raise ValueError('APK signature verification failed: ' + verified.stdout.strip())
    return apk


def remove_path(path: Path) -> None:
    if path.is_dir() and not path.is_symlink():
        shutil.rmtree(path)
    elif path.exists() or path.is_symlink():
        path.unlink()


def publish(apk: Path, name: str) -> Path:
    """Copy to a same-filesystem staging dir, then replace the old archive with rollback."""
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    archive = OUTPUT_DIR / name
    backup = OUTPUT_DIR / f'.{name}.backup-{os.getpid()}'

    # Recover a previous interrupted replacement before starting another one.
    stale_backups = sorted(OUTPUT_DIR.glob(f'.{name}.backup-*'), key=lambda item: item.stat().st_mtime)
    if not archive.exists() and stale_backups:
        os.replace(stale_backups[-1], archive)
        stale_backups = stale_backups[:-1]
    for old_backup in stale_backups:
        remove_path(old_backup)

    with tempfile.TemporaryDirectory(prefix='.apk-', dir=OUTPUT_DIR) as tmp:
        pending = Path(tmp) / name
        pending.mkdir()
        shutil.copy2(apk, pending / apk.name)

        if backup.exists() or backup.is_symlink():
            remove_path(backup)
        moved_old = False
        if archive.exists() or archive.is_symlink():
            os.replace(archive, backup)
            moved_old = True
        try:
            os.replace(pending, archive)
        except BaseException:
            if moved_old and not archive.exists() and backup.exists():
                os.replace(backup, archive)
            raise

    if moved_old:
        remove_path(backup)
    return archive / apk.name


def run_gradle(channel: str, name: str) -> int:
    command = ['bash', str(ROOT / 'gradlew'), ':app:android:assembleRelease',
               '-PappMarketAlphaBuild=true', '--no-daemon', '--console=plain']
    profile_dir = os.environ.get('APPMARKET_PERF_DIR') if os.environ.get('APPMARKET_PERF_STATS') == '1' else None
    if profile_dir:
        command.append('--profile')
    process = subprocess.Popen(command, cwd=ROOT)
    try:
        return process.wait()
    except KeyboardInterrupt:
        # SIGTERM is converted to KeyboardInterrupt below; ensure Gradle is not orphaned.
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
        raise
    finally:
        if profile_dir:
            reports = sorted((ROOT / 'build/reports/profile').glob('profile-*.html'),
                             key=lambda path: path.stat().st_mtime, reverse=True)
            if reports:
                target = Path(profile_dir) / f'{channel}-{name}-{int(time.time())}.html'
                try:
                    target.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(reports[0], target)
                    print(f'Performance profile: _build/performance/{target.name}', flush=True)
                except OSError as error:
                    print(f'Could not save performance profile: {error}', file=sys.stderr, flush=True)
            else:
                print('Performance profile: Gradle did not produce a report.', flush=True)


def build(channel: str, show_next: bool) -> int:
    with build_lock():
        original = CONFIG.read_bytes()
        version = match_one(VERSION, original)
        base_bytes = COUNT.sub(b'', version.group(1))
        try:
            base = base_bytes.decode('ascii')
        except UnicodeDecodeError as error:
            raise ValueError('VERSION_NAME must use ASCII characters') from error
        code = int(match_one(CODE, original).group(1))
        number = None if channel == 'release' else next_number(channel, base)
        name = base if number is None else f'{base}{"Alpha" if channel == "alpha" else "RC"}{number}'
        print(f'AppMarket {name} (versionCode {code})', flush=True)
        if show_next:
            return 0

        java_home = os.environ.get('JAVA_HOME', '')
        java = Path(java_home) / 'bin/java'
        if not java.is_file() or not os.access(java, os.X_OK):
            raise ValueError('JDK 21 is unavailable: ' + str(java))

        rewritten = original[:version.start(1)] + name.encode('ascii') + original[version.end(1):]
        atomic_write(CONFIG, rewritten)
        try:
            result = run_gradle(channel, name)
            if result:
                return result if result > 0 else 128 - result
            apk = verify_output(name, code)
            archive = publish(apk, name)
            if number is not None:
                state = {'base': base, 'last_success': number}
                atomic_write(counter_path(channel), (json.dumps(state, separators=(',', ':')) + '\n').encode())
            print(f'APK: {archive}', flush=True)
        finally:
            # The source tree is a temporary stage, but still restore it before cleanup.
            if CONFIG.read_bytes() == rewritten:
                atomic_write(CONFIG, original)
            else:
                raise ValueError(f'{CONFIG} changed during build; refusing to overwrite it')
    return 0


def raise_keyboard_interrupt(_signum, _frame):
    raise KeyboardInterrupt


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('channel', choices=('alpha', 'rc', 'release'))
    parser.add_argument('--show-next', action='store_true')
    args = parser.parse_args()
    signal.signal(signal.SIGTERM, raise_keyboard_interrupt)
    try:
        return build(args.channel, args.show_next)
    except KeyboardInterrupt:
        print('Build interrupted; Gradle was asked to stop.', file=sys.stderr)
        return 130
    except (OSError, ValueError, KeyError, TypeError, json.JSONDecodeError) as error:
        print(f'Build failed: {error}', file=sys.stderr)
        return 1


if __name__ == '__main__':
    sys.exit(main())
