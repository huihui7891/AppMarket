"""python3 update-stores.py [xiaomi ...]；无参数更新所有商店，GitHub 由 update-charts.py 更新。

今日与榜单使用客户端数据层。准备 JDK 21 和 :data 的 desktopRuntimeClasspath（含 desktopJar）后：
  kotlinc -jvm-target 21 -cp "$DATA_CP" MarketSnapshot.kt -d /tmp/market-snapshot.jar
  CLASSPATH="/tmp/market-snapshot.jar:$DATA_CP" python3 update-stores.py xiaomi vivo
仅更新 F-Droid、IzzyOnDroid 时不需要 JVM。
"""
import io
import json
import re
import sys
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from subprocess import check_call, check_output

directory = Path(__file__).parent / 'app' / 'stores'


def fetch(url):
    return check_output(['curl', '-fsSL', '--max-time', '60', '--retry', '1', url])


def fdroid(base):
    archive = fetch(base + '/repo/index-v1.jar')
    with zipfile.ZipFile(io.BytesIO(archive)) as jar:
        index = json.loads(jar.read('index-v1.json'))
    for app in sorted(index['apps'], key=lambda x: x['lastUpdated'], reverse=True):
        pkg = app['packageName']
        files = index['packages'].get(pkg, [])
        if not files:
            continue
        suggested = str(app.get('suggestedVersionCode'))
        apk = next((f for f in files if str(f['versionCode']) == suggested), files[0])
        if not re.fullmatch(r'[\w.+-]+\.apk', apk['apkName']):
            continue
        locales = app.get('localized', {})
        langs = ['zh-CN', 'zh-Hans', 'zh', 'en-US', *locales]
        def field(key):
            return next((locales[l][key] for l in langs if locales.get(l, {}).get(key)), app.get(key, ''))
        icon = next((f"{pkg}/{l}/{locales[l]['icon']}" for l in langs if locales.get(l, {}).get('icon')), '')
        if not icon and app.get('icon'):
            icon = 'icons/' + app['icon']
        def package(file):
            return dict(version=file.get('versionName') or str(file['versionCode']), apk=file['apkName'],
                        arch=', '.join(file.get('nativecode', [])), size=file.get('size'),
                        date=datetime.fromtimestamp(file['added'] / 1000, timezone.utc).date().isoformat())
        others = [package(f) for f in files if f is not apk and f['versionCode'] <= apk['versionCode']
                  and re.fullmatch(r'[\w.+-]+\.apk', f['apkName'])]
        yield dict(repo=pkg, name=field('name') or pkg, summary=field('summary')[:96],
                   icon=icon, license=app.get('license'), others=others, **package(apk))


sources = {'fdroid': 'https://f-droid.org', 'izzyondroid': 'https://apt.izzysoft.de/fdroid'}


def update(source):
    apps = {}
    for app in fdroid(sources[source]):
        row = apps.setdefault(app['repo'], {})
        for field, value in app.items():
            if value:
                row.setdefault(field, value)
    if not apps:
        raise ValueError('商店目录不完整：' + source)
    catalog = {'date': datetime.now(timezone.utc).date().isoformat(), 'groups': {}}
    header = json.dumps(catalog, ensure_ascii=False, separators=(',', ':'))
    rows = ',\n'.join(json.dumps(row, ensure_ascii=False, separators=(',', ':')) for row in apps.values())
    target = directory / (source + '.json')
    target.write_text(header[:-1] + ',"apps":[\n' + rows + '\n]}\n', encoding='utf-8')
    print(source, len(apps))


if __name__ == '__main__':
    directory.mkdir(exist_ok=True)
    requested = sys.argv[1:]
    client = [key for key in requested if key not in sources]
    if not requested or client:
        check_call(['java', 'MarketSnapshotKt', directory, *client])
    for source in requested or sources:
        if source in sources:
            update(source)
