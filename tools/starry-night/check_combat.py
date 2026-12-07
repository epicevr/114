#!/usr/bin/env python3
"""Compile and run combat geometry/real-codec checks using a fixed real full-build classpath."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--build', type=Path, required=True)
    parser.add_argument('--old-jar', type=Path, default=ROOT.parents[2] / 'mods/vangogh-0.1.0.jar')
    options = parser.parse_args()
    build = options.build.resolve()
    metadata = json.loads((build / 'metadata.json').read_text(encoding='utf-8'))
    if metadata['status'] != 'success' or metadata['mode'] != 'full':
        raise RuntimeError('A successful real full build is required')
    out = Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT / 'out/starry-vangogh'))) / 'combat-checks'
    out.mkdir(parents=True, exist_ok=True)
    cp = ';'.join([str(build / 'classes')] + [p['path'] for p in metadata['classpath']])
    quote = lambda value: '"' + str(value).replace('\\', '/') + '"'
    args = ['--release', '17', '-encoding', 'UTF-8', '-proc:none', '-cp', quote(cp), '-d', quote(out / 'test-classes')]
    args += [quote(ROOT / 'tools/starry-night' / (name + '.java')) for name in ('PaintCombatChecks', 'PaintNetworkChecks')]
    with tempfile.TemporaryDirectory(prefix='paint-check-', dir='D:/tmp') as temp:
        argfile = Path(temp) / 'compile.args'
        argfile.write_text('\n'.join(args), encoding='utf-8')
        compiled = subprocess.run(['D:/java17/bin/javac.exe', '-J-Dfile.encoding=UTF-8', '@' + str(argfile)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        (out / 'javac.log').write_bytes(compiled.stdout)
        if compiled.returncode:
            raise RuntimeError(compiled.stdout.decode('utf-8', 'replace'))
    report = {'build': str(build), 'gameLaunched': False, 'deployed': False, 'tests': {}, 'oldProtocols': {}}
    for name in ('PaintCombatChecks', 'PaintNetworkChecks'):
        command = ['D:/java17/bin/java.exe', '-cp', str(out / 'test-classes') + ';' + cp, name]
        if name == 'PaintNetworkChecks': command.append(str(build / 'classes'))
        result = subprocess.run(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        (out / (name + '.log')).write_bytes(result.stdout)
        text = result.stdout.decode('utf-8', 'replace')
        print(text, flush=True)
        report['tests'][name] = {'exit': result.returncode, 'output': text}
        if result.returncode:
            (out / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
            raise RuntimeError(name + ' failed')
    with zipfile.ZipFile(options.old_jar) as archive:
        for name in archive.namelist():
            if name.startswith(('com/immortaladdon/vangogh/VgNetwork', 'com/immortaladdon/vangogh/StarryVfxNetwork')) and name.endswith('.class'):
                old = archive.read(name); new = (build / 'classes' / name).read_bytes()
                report['oldProtocols'][name] = {'identicalBytes': old == new, 'oldSha256': hashlib.sha256(old).hexdigest(), 'newSha256': hashlib.sha256(new).hexdigest()}
                if old != new: raise RuntimeError('Legacy protocol class changed: ' + name)
    report['oldJar'] = {'path': str(options.old_jar.resolve()), 'sha256': hashlib.sha256(options.old_jar.read_bytes()).hexdigest()}
    report['status'] = 'pass'
    (out / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    print('PASS combat checks; legacy protocol family byte identity count=' + str(len(report['oldProtocols'])))


if __name__ == '__main__': main()
