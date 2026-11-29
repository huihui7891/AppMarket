#!/usr/bin/env python3
"""Stage a clean source copy inside the Linux rootfs and invoke build-channel.py."""
from __future__ import annotations
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

TOOLS = Path(__file__).resolve().parent
REPO = TOOLS.parent
OUTER = REPO.parent
STORE = OUTER / '_build'

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('channel', choices=('alpha', 'rc', 'release'))
parser.add_argument('--show-next', action='store_true')
args = parser.parse_args()

workspace = Path(os.environ.get('APPMARKET_WORKSPACE', '/var/tmp/appmarket-build'))
gradle_home = Path(os.environ.get('APPMARKET_GRADLE_USER_HOME', str(workspace / 'gradle-home')))
if not workspace.is_absolute() or not gradle_home.is_absolute():
    raise SystemExit('APPMARKET_WORKSPACE and APPMARKET_GRADLE_USER_HOME must be absolute Linux paths.')

workspace.mkdir(parents=True, exist_ok=True, mode=0o700)
gradle_home.mkdir(parents=True, exist_ok=True, mode=0o700)
STORE.mkdir(parents=True, exist_ok=True)

ignored_names = {
    '.git', '.gradle', '.kotlin', '.idea', '.alpha-build',
    'local.properties', '__pycache__', 'build', '_build',
}
ignored_suffixes = ('.jks', '.keystore', '.p12', '.pfx', '.apk', '.tmp')


def exclude(_directory: str, names: list[str]) -> list[str]:
    return [name for name in names if name in ignored_names or name.lower().endswith(ignored_suffixes)]


# Signer data is passed as environment variables and must point to the bind-mounted
# outer project, not to the temporary staged copy.
if not args.show_next:
    required = ('KEYSTORE_PATH', 'KEYSTORE_PASS', 'KEY_ALIAS', 'KEY_PASSWORD')
    missing = [key for key in required if not os.environ.get(key)]
    if missing:
        raise SystemExit('Missing signing configuration: ' + ', '.join(missing))
    keystore = Path(os.environ['KEYSTORE_PATH'])
    if not keystore.is_absolute() or not keystore.is_file():
        raise SystemExit('KEYSTORE_PATH must reference an existing file inside the mounted outer project.')

with tempfile.TemporaryDirectory(prefix='source-', dir=workspace) as tmp:
    stage = Path(tmp) / REPO.name
    print(f'Staging source for {args.channel} in Linux filesystem...', flush=True)
    shutil.copytree(REPO, stage, ignore=exclude, symlinks=True)
    shutil.copyfile(TOOLS / 'build-channel.py', stage / 'build-channel.py')

    env = os.environ.copy()
    env.update({
        'APPMARKET_ALPHA_STATE_DIR': str(STORE / 'alpha-state'),
        'APPMARKET_ALPHA_OUTPUT_DIR': str(OUTER / 'outputs'),
        'GRADLE_USER_HOME': str(gradle_home),
    })

    aapt2 = os.environ.get('APPMARKET_AAPT2_PATH', '').strip()
    if aapt2:
        if not Path(aapt2).is_file():
            raise SystemExit(f'Configured aapt2 does not exist: {aapt2}')
        env['ORG_GRADLE_PROJECT_android_aapt2FromMavenOverride'] = aapt2
    else:
        env.pop('ORG_GRADLE_PROJECT_android_aapt2FromMavenOverride', None)

    python_bin = os.environ.get('APPMARKET_PYTHON_BIN', 'python3')
    command = [python_bin, 'build-channel.py', args.channel]
    if args.show_next:
        command.append('--show-next')

    completed = subprocess.run(command, cwd=stage, env=env, check=False)
    raise SystemExit(completed.returncode)
