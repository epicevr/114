"""Explicit local CCS Images API workflow. No retries; never persist credentials."""
from pathlib import Path
import base64, hashlib, json, re, sqlite3, time, urllib.request
from PIL import Image

PROJECT = Path(__file__).resolve().parents[3]
OUT = PROJECT / 'out/starry-repaint/generation'
ASSETS = OUT / 'raw'
PROMPTS = {'blue_brush': 'Use case: stylized-concept. Production game oil painting texture. Flat orthographic 2D art on completely pure solid black #000000. Authentic Vincent van Gogh expressive impasto, heavy loaded hog-bristle paint, thick ridges, jagged dry brush ends, unmixed neighbouring pigments, visible dark breathing gaps. No words, signature, watermark, border, diagram, vector art, cartoon, photorealism, lighting bloom or digital glow. One wide continuous horizontal band of broad forceful brush strokes across the centre of the canvas from left to right, occupying y=25% to 75%, black outside. Mostly cobalt, Prussian blue, ultramarine and verdigris, with a few bold chrome-yellow and ochre streaks pressed closely beside them. All bristle grooves must flow lengthwise horizontally with subtle S meanders; no circular swirls or stars. Rich organic thickness variations, coarse separated bristle strands, 15 percent exposed black dry channels. The band spans the full width with matching left and right continuation, seamless in X. The canvas is 1024x1024; this will be cropped to its central 512 pixel tall strip.', 'gold_brush': 'Use case: stylized-concept. Production game oil painting texture. Flat orthographic 2D art on completely pure solid black #000000. Authentic Vincent van Gogh expressive impasto, heavy loaded hog-bristle paint, thick ridges, jagged dry brush ends, unmixed neighbouring pigments, visible dark breathing gaps. No words, signature, watermark, border, diagram, vector art, cartoon, photorealism, lighting bloom or digital glow. One wide continuous horizontal brush band across the centre y=25% to 75%, black outside. Inspired by Sunflowers and Wheatfield with Crows. Broad chrome yellow, cadmium orange, raw ochre and burnt sienna pigment, a few turquoise and deep indigo scrapes. Aggressive windblown lengthwise bristle flow, dry ragged edges, uneven width and 15 percent exposed black gaps. No complete flowers or suns. The band spans the entire width with matching left/right seamless continuation. 1024x1024 canvas, for cropping to the central 512 pixel tall strip.', 'celestial': 'Use case: stylized-concept. Production game oil painting texture. Flat orthographic 2D art on completely pure solid black #000000. Authentic Vincent van Gogh expressive impasto, heavy loaded hog-bristle paint, thick ridges, jagged dry brush ends, unmixed neighbouring pigments, visible dark breathing gaps. No words, signature, watermark, border, diagram, vector art, cartoon, photorealism, lighting bloom or digital glow. Exact 2x2 atlas of four fully separate elements centred in equal 512x512 cells. Keep 12 percent pure black padding inside every cell, no element crosses a cell border. Top left: a large gold crescent with a clearly empty black cutout and three loose broken concentric rings of separate thick chrome-yellow, ochre and cobalt dabs. Top right: one star made of three concentric broken impasto dab rings, tiny cream centre, coarse irregular visible strokes. Bottom left: four short thick crooked cobalt-blue and cyan palette-knife chips, each filled with heavy raised paint striations, very little yellow. Bottom right: a single warm ochre gold loaded palette-knife swipe from left to right with ragged frayed bristle tips. No grid lines. Real oil painting tactile texture, not a smooth icon.', 'silhouettes': 'Use case: stylized-concept. Production game oil painting texture. Flat orthographic 2D art on completely pure solid black #000000. Authentic Vincent van Gogh expressive impasto, heavy loaded hog-bristle paint, thick ridges, jagged dry brush ends, unmixed neighbouring pigments, visible dark breathing gaps. No words, signature, watermark, border, diagram, vector art, cartoon, photorealism, lighting bloom or digital glow. Exact 2x2 atlas, generous 12 percent black margins inside each cell, no grid lines. Top left: one tall flame-shaped twisting cypress, dark emerald and umber with strong cobalt ridges, its silhouette narrower toward tip. Top right: ONE dark indigo crow flying with both broad ragged feathered wings extended, seen from below slightly in front, readable silhouette. Bottom left: a loose asymmetrical group of three expressive golden sunflowers with pointed yellow orange petals and large burnt-brown seed centres, dark twisting stems and leaves, different heights. Bottom right: a crooked Auvers church with one unmistakable pointed spire and two small low cottages, three quarters view, blue violet walls, tiny ochre windows, a thin painted blue hill base. All four independent objects. Dark silhouettes must retain coloured paint strokes, not dissolve into black.', 'villages': 'Use case: stylized-concept. Production game oil painting texture. Flat orthographic 2D art on completely pure solid black #000000. Authentic Vincent van Gogh expressive impasto, heavy loaded hog-bristle paint, thick ridges, jagged dry brush ends, unmixed neighbouring pigments, visible dark breathing gaps. No words, signature, watermark, border, diagram, vector art, cartoon, photorealism, lighting bloom or digital glow. A wide panoramic painted village frieze in the central horizontal half of the canvas y=25% to 75%, entire upper and lower quarters pure black. Three DISTINCT unequal clusters of crooked blue-violet cottages sit on low undulating ultramarine hills, irregular oblique rooflines, sparse ochre windows on only one third of homes. The biggest cluster occupies the left third, two much smaller clusters in the centre and right, separated by broad dark empty hills. No church, trees or sky. Roof silhouettes rough and painterly, walls made of distinct thick strokes, no rectangular repeating fence, no evenly spaced houses. Black breathing space around upper roof contours. Will be displayed as a wide panoramic strip. 1024x1024.'}

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    (OUT/'generation-prompts.json').write_text(json.dumps(PROMPTS,ensure_ascii=False,indent=2),'utf-8')
    conn=sqlite3.connect(Path('C:/Users/星恒/.cc-switch/cc-switch.db').as_uri()+'?mode=ro',uri=True)
    config=json.loads(conn.execute("select settings_config from providers where app_type='codex' and name='生图'").fetchone()[0])
    conn.close()
    base=re.findall(r'base_url\s*=\s*"([^"]+)"',config['config'])[0].rstrip('/')
    headers={'Authorization':'Bearer '+config['auth']['OPENAI_API_KEY'],
             'User-Agent':'Codex-Image-Reference/1.0','Content-Type':'application/json'}
    for name,prompt in PROMPTS.items():
        path=ASSETS/f'{name}.png'; status=OUT/f'generation-{name}.json'
        if path.exists():
            print(name,'already saved; skipped',flush=True);continue
        if status.exists():
            raise RuntimeError(name+' has an existing submission record; inspect before any resubmission')
        record=dict(asset=name,model='gpt-image-2.6',endpoint=base+'/images/generations',state='submitted',submitted=time.time())
        status.write_text(json.dumps(record,indent=2),'utf-8')
        request=urllib.request.Request(record['endpoint'],data=json.dumps(dict(model='gpt-image-2.6',prompt=prompt,
                         size='1024x1024',output_format='png',n=1)).encode(),headers=headers,method='POST')
        print('Submitting',name,flush=True)
        try:
            with urllib.request.urlopen(request,timeout=600) as response: result=json.load(response)
            item=result['data'][0]
            if item.get('b64_json'): content=base64.b64decode(item['b64_json'])
            elif item.get('url'):
                with urllib.request.urlopen(urllib.request.Request(item['url'],headers={'User-Agent':headers['User-Agent']}),timeout=120) as response:content=response.read()
            else: raise ValueError('No image payload returned')
            path.write_bytes(content)
            with Image.open(path) as im:
                im.load();record.update(size=im.size,mode=im.mode)
            record.update(state='saved',bytes=len(content),sha256=hashlib.sha256(content).hexdigest(),path=str(path),completed=time.time())
            status.write_text(json.dumps(record,ensure_ascii=False,indent=2),'utf-8')
            print(name,record['state'],record['size'],record['bytes'],flush=True)
        except Exception as error:
            record.update(state='failed_or_unknown',error_type=type(error).__name__)
            status.write_text(json.dumps(record,indent=2),'utf-8')
            raise RuntimeError('Generation failed or is uncertain; no automatic retry: '+type(error).__name__) from None

if __name__=='__main__':main()
