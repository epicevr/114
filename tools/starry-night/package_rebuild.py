"""Freeze the scene/pigment rebuild and its actual evidence, without deployment."""
from pathlib import Path
import hashlib
import json
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'out/starry-rebuild'
DELIVERY = ROOT.parents[1] / '交付/星夜画师-场景与油彩重建-20261207'

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def put(path, relative):
    target = DELIVERY / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(path, target)

def main():
    DELIVERY.mkdir(parents=True, exist_ok=True)
    builds = {}
    for mode, name in [('full', 'vangogh-0.1.0.jar'), ('lab', 'vangogh-starry-vfx-lab-0.1.0.jar')]:
        artifact = ROOT / 'dist' / name
        digest = sha(artifact)
        metadata_path = next(p for p in sorted((ROOT / 'out/local-builds').glob('*-' + mode + '/metadata.json'), reverse=True)
                             if json.loads(p.read_text('utf-8')).get('artifact', {}).get('sha256') == digest)
        metadata = json.loads(metadata_path.read_text('utf-8'))
        assert metadata['status'] == 'success'
        assert all(sha(Path(s['path'])) == s['sha256'] for s in metadata['sources'])
        with zipfile.ZipFile(artifact) as archive:
            for path in (ROOT / 'src/main/resources').rglob('*'):
                if not path.is_file():
                    continue
                key = path.relative_to(ROOT / 'src/main/resources').as_posix()
                if mode == 'lab' and not (key.startswith('assets/vangogh/') or key == 'pack.mcmeta'):
                    continue
                assert archive.read(key) == path.read_bytes(), key
        put(artifact, '候选包/' + name)
        put(artifact.with_suffix('.jar.sha256'), '候选包/' + name + '.sha256')
        put(metadata_path, '验证/' + mode + '-build-metadata.json')
        builds[mode] = {'file': '候选包/' + name, 'bytes': artifact.stat().st_size, 'sha256': digest}
    result = json.loads((OUT / 'native/run-result.json').read_text('utf-8'))
    assert result['passed'] and result['restored'] and result['exitCode'] == 0
    assert result['probe']['pigmentShaderRegistered'] and result['probe']['pigmentDrawPassObserved']
    plan = json.loads((OUT / 'native/prepare-plan.json').read_text('utf-8'))
    assert plan['fullJar']['sha256'] == builds['full']['sha256']
    contract = json.loads((OUT / 'render-contract.json').read_text('utf-8'))
    assert all(sha(ROOT / name) == digest for name, digest in contract['geometryAndMaterialSources'].items())
    put(ROOT / 'docs/starry-night-vfx/rebuild-delivery.md', 'README.md')
    for path in (OUT / 'visual').glob('*.mp4'):
        put(path, '预览/' + path.name)
    for name in ['preview-evidence.json', 'audio-mix-evidence.json', 'gpu-coverage.json', 'workbench-check.json', 'native-capture-video.json']:
        put(OUT / 'visual' / name, '验证/' + name)
    for name in ['native-statistics.json', 'artifact-diff.json', 'render-contract.json']:
        put(OUT / name, '验证/' + name)
    for path in (OUT / 'qa').iterdir():
        if path.is_file() and path.suffix in ['.json', '.log']:
            put(path, '验证/QA/' + path.name)
    for name in ['gpu-numeric.json', 'alpha-order.json', 'AlphaOrderChecks.java']:
        put(ROOT / 'out/pigment-shader-verification' / name, '验证/材质排序/' + name)
    for name in ['prepare-plan.json', 'run-result.json', 'probe-result.json', 'probe-events.log', 'frames.csv', 'runtime-before.json', 'runtime-after.json', 'minecraft-latest.log']:
        put(OUT / 'native' / name, '验证/Forge/' + name)
    for path in (OUT / 'visual/workbench').iterdir():
        if path.is_file() and path.suffix in ['.html', '.js', '.gz', '.png', '.bin', '.md', '.vsh', '.fsh']:
            put(path, '工作台/' + path.name)
    for path in (ROOT / 'docs/starry-night-vfx').glob('*.md'):
        put(path, '说明/' + path.name)
    with zipfile.ZipFile(DELIVERY / '源码与工具.zip', 'w', zipfile.ZIP_DEFLATED) as archive:
        paths = [p for folder in ['src', 'tools', 'docs'] for p in (ROOT / folder).rglob('*')
                 if p.is_file() and '__pycache__' not in p.parts]
        paths += [ROOT / 'README.md', ROOT / '.gitignore']
        for path in sorted(paths):
            archive.write(path, path.relative_to(ROOT).as_posix())
    (DELIVERY / '候选信息.json').write_text(json.dumps({
        'builds': builds, 'newSnapshots': 0, 'deployed': False, 'pushed': False,
        'directImageInspection': False, 'subagents': {'model': 'gpt/gpt-6.1-sol', 'count': 5},
        'installedObservedSha256': json.loads((OUT / 'artifact-diff.json').read_text('utf-8'))['comparisons']['installed']['sha256']
    }, ensure_ascii=False, indent=2), 'utf-8')
    files = [{'path': p.relative_to(DELIVERY).as_posix(), 'bytes': p.stat().st_size, 'sha256': sha(p)}
             for p in sorted(DELIVERY.rglob('*')) if p.is_file() and p.name != 'manifest.json']
    (DELIVERY / 'manifest.json').write_text(json.dumps({'files': files}, ensure_ascii=False, indent=2), 'utf-8')
    print(json.dumps({'files': len(files), 'bytes': sum(f['bytes'] for f in files), 'builds': builds}, ensure_ascii=False, indent=2))

if __name__ == '__main__':
    main()
