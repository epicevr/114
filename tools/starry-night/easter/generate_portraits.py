"""User-authorized CCS Images API edits. One request per reference; never retry."""
from pathlib import Path
import base64
import hashlib
import json
import re
import sqlite3
import time
import urllib.request
import uuid
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / 'out/naiwa-easter/generation'
ASSETS = ROOT / 'src/main/resources/assets/vangogh/textures/vfx/easter'
COMMON = '''Use case: style-transfer. Asset: square oil-painted portrait for the circular overhead opening of a Minecraft Van Gogh sky domain. The uploaded image is the character and pose reference. Preserve the recognizable yellow plump creature, long rounded head, cream oval belly, brown hands and feet, and exact referenced expression/pose. Repaint the entire image as an authentic post-impressionist oil painting, rich visible palette-knife impasto, directional bristle marks, tactile unblended pigment and broken color. This must be a painting, not a 3D render with a paint filter. One character only, complete body and all feet clearly visible, occupying the central 70 percent of the square, generous painted margins around the whole figure; head near y=18 percent and feet near y=82 percent, entire silhouette inside a central circular region of radius 43 percent. No white backdrop, no frame, no text, no watermark, no panels, no additional characters. '''
JOBS = {
    'naiwa_night': ('C:/Windows/Temp/codex-clipboard-5172fcd6-aaac-49be-967b-b1fbd4027c99.png', COMMON + '''Keep the standing neutral wide-eyed pose, small straight closed mouth, green eyes looking to the left, both hands resting on the cream belly, as in the reference. The character remains bright golden yellow with cool cobalt reflected shadows. Surround it with a deep navy/cobalt Van Gogh starry oil-painted sky, flowing short curved blue strokes and a few subtle ochre flecks. Paint the corners deep navy; a dark quiet blue perimeter helps blend into the existing blue night sky. The character face must remain easy to read when looking up from below; no perspective foreshortening.'''),
    'naiwa_day': ('C:/Windows/Temp/codex-clipboard-405bec8a-6a0c-4ce9-9e64-c0b62f3259e2.png', COMMON + '''Keep the exact belly-laughing pose: head thrown back, eyes closed as two joyful curves, enormous open dark laughing mouth with visible white teeth, both brown hands touching the upper belly, body leaning back and feet apart, as in the reference. Golden lemon-yellow and warm ochre impasto on the body, creamy belly. Surround it with a turquoise/teal blue oil-painted daylight sky, swirling short brush strokes and restrained warm golden accents. Paint the corners quiet deep teal; the cool perimeter blends with the existing yellow domain's teal sky. Preserve the comical broad open-mouth silhouette; no perspective foreshortening.'''),
}

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    (OUT / 'prompts.json').write_text(json.dumps({k:v[1] for k,v in JOBS.items()}, ensure_ascii=False, indent=2), 'utf-8')
    with sqlite3.connect(Path('C:/Users/星恒/.cc-switch/cc-switch.db').as_uri() + '?mode=ro', uri=True) as conn:
        row = conn.execute("select settings_config from providers where app_type='codex' and name='生图'").fetchone()
    if row is None:
        raise RuntimeError('Image provider is not configured')
    config = json.loads(row[0])
    base = re.search(r'base_url\s*=\s*"([^"]+)"', config['config'])[1].rstrip('/')
    agent = 'Codex-Image-Reference/1.0'
    for name, (reference, prompt) in JOBS.items():
        dest = ASSETS / (name + '.png')
        status = OUT / (name + '.json')
        if dest.exists():
            print(name, 'already saved; skipped', flush=True)
            continue
        if status.exists():
            raise RuntimeError('Existing submission record: inspect before any resubmission: ' + name)
        boundary = 'CodexImage' + uuid.uuid4().hex
        body = bytearray()
        for field, value in {'model':'gpt-image-2.6', 'prompt':prompt, 'size':'1024x1024', 'output_format':'png', 'n':'1'}.items():
            body.extend(('--' + boundary + '\r\nContent-Disposition: form-data; name="' + field + '"\r\n\r\n' + value + '\r\n').encode('utf-8'))
        content = Path(reference).read_bytes()
        body.extend(('--' + boundary + '\r\nContent-Disposition: form-data; name="image"; filename="reference.png"\r\nContent-Type: image/png\r\n\r\n').encode())
        body.extend(content)
        body.extend(('\r\n--' + boundary + '--\r\n').encode())
        record = {'asset':name, 'model':'gpt-image-2.6', 'endpoint':base + '/images/edits', 'state':'submitted', 'submitted':time.time(), 'referenceSha256':hashlib.sha256(content).hexdigest(), 'automaticRetries':0}
        status.write_text(json.dumps(record, indent=2), 'utf-8')
        request = urllib.request.Request(record['endpoint'], data=bytes(body), headers={'Authorization':'Bearer ' + config['auth']['OPENAI_API_KEY'], 'User-Agent':agent, 'Content-Type':'multipart/form-data; boundary=' + boundary}, method='POST')
        print('Submitting one reference image edit:', name, flush=True)
        try:
            with urllib.request.urlopen(request, timeout=600) as response:
                result = json.load(response)
            item = result['data'][0]
            if item.get('b64_json'):
                output = base64.b64decode(item['b64_json'])
            elif item.get('url'):
                with urllib.request.urlopen(urllib.request.Request(item['url'], headers={'User-Agent':agent}), timeout=120) as response:
                    output = response.read()
            else:
                raise ValueError('No image payload')
            dest.write_bytes(output)
            with Image.open(dest) as image:
                image.load()
                record.update(size=image.size, mode=image.mode)
            record.update(state='saved', bytes=len(output), sha256=hashlib.sha256(output).hexdigest(), completed=time.time())
            status.write_text(json.dumps(record, indent=2), 'utf-8')
            print(name, 'saved', record['size'], record['bytes'], flush=True)
        except Exception as error:
            record.update(state='failed_or_unknown', errorType=type(error).__name__, httpStatus=getattr(error, 'code', None))
            status.write_text(json.dumps(record, indent=2), 'utf-8')
            raise RuntimeError('Image edit failed or uncertain; no retry: ' + type(error).__name__) from None

if __name__ == '__main__':
    main()
