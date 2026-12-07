"""Authorized local CCS Images API: four production oil-paint assets, one request each, no retries."""
from pathlib import Path
import base64,hashlib,json,re,sqlite3,time,urllib.request
from PIL import Image
ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-restart/generation'
ASSETS=ROOT/'src/main/resources/assets/vangogh/textures/vfx/oils'
COMMON='''Production game VFX texture, flat orthographic 2D painting, 1024x1024. Exquisite Vincent van Gogh post-impressionist oil painting. Real tactile palette-knife pigment impasto, visible coarse hog-bristle tracks, broken unblended pigment, hand-painted ragged edges, dry frayed ends. Absolutely pure solid BLACK background RGB 0,0,0, no canvas rectangle, no frame, text, watermark, 3D lighting, neon, glow, blur, lens flares, vector art or smooth digital gradients. Black is empty background only. Painted dark colors must retain rich visible ultramarine, dark emerald or umber pigment, never disappear into black. '''
PROMPTS={
 'night_brush':COMMON+'''Four separate wide HORIZONTAL paint swaths stacked in four equal rows, each row exactly 256 pixels tall. Each swath occupies x=32..992 and the central 180 pixels of its row, with pure black gutters. Long painterly strokes go left to right and carry visible longitudinal bristle ridges, not repeated patches. Row 1: thick flowing cobalt blue and ultramarine with teal adjacent bristle loads and occasional ochre sparks, dominant blue. Row 2: Prussian blue and turquoise broad cloudy paint, darker quiet medium-blue edges. Row 3: ochre and chrome yellow broken water reflection marks with cobalt interruptions, moderate yellow highlights. Row 4: a soft-edged broad muted blue-purple hillside underpainting with rich chunky brushwork, no recognizable objects. Each swath starts blunt and loaded at the left, varies organically along its length, finishes with a dry tapered brush tip at the right. Keep 15-20 percent black exposed longitudinal bristle channels in each brush. NOT a complete landscape, no stars or buildings.''',
 'day_brush':COMMON+'''Four separate wide HORIZONTAL paint swaths stacked in four equal rows, each row exactly 256 pixels tall. Each swath occupies x=32..992 and central 180 pixels of its row with pure black gutters. Row 1: richly textured long sunflower petal paint, chrome yellow and lemon yellow with burnt sienna and cadmium orange adjacent streaks, a sharp frayed tip at the right. Row 2: broad wind-blown golden wheat paint streaks, yellow ochre, amber and cadmium orange, turbulent but longitudinal. Row 3: a long turquoise and peacock-blue sky stroke with deep cobalt accents. Row 4: broad dark umber, sienna and warm brown palette-knife paint with sparse golden seed flecks, dark brown but visibly colored against black. Each row is a SINGLE richly detailed uneven elongated paint gesture, blunt loaded left and tapered dry right. Expose 15-20 percent black between parallel pigment ridges. No sun icon, no complete flower, no cartoon symbols.''',
 'celestial_marks':COMMON+'''Exact 2x2 atlas grid of four independent motifs, each entirely inside central 84 percent of its 512x512 cell, leaving generous PURE BLACK gutters. Top LEFT: one golden crescent moon, a clearly EMPTY BLACK inner cutout, surrounded by three discontinuous rings of short thick yellow, ochre and cobalt oil dabs with black gaps, warm golden paint not emitted light. Top RIGHT: one Van Gogh star, tiny lemon-yellow central paint chip, three rough broken concentric rings of yellow, ochre and cobalt short paint dabs, deep black gaps, no rays. Bottom LEFT: four irregular expressive cobalt-blue palette-knife thick paint marks with teal edge paint, spaced apart but forming one diagonal cluster. Bottom RIGHT: four irregular chrome-yellow and cadmium-orange palette-knife paint marks with ochre edges, same diagonal arrangement. Motifs should have authentic luscious painted relief, strongly legible at small size, energetic hand-painted imperfections. No grid lines.''',
 'landscape_motifs':COMMON+'''Exact 2x2 atlas grid, four isolated artistic motifs, generous pure black margins and gutters, everything contained in its own 512x512 cell. Top LEFT: one tall dramatic FLAME-LIKE CYPRESS tree silhouette in twisting thick strokes of dark emerald, cobalt, olive and dark umber, irregular taper, wide heavy roots, no regular cone tiers. Top RIGHT: one single flying crow in three-quarter view, wide spread wings with frayed dry brush feather tips, indigo and dark violet visibly separated from black, clear bird body, no flock. Bottom LEFT: an asymmetric cluster of three large sunflowers with lively jagged chrome-yellow petals, brown seed disks and olive stems/leaves, differing head heights. Bottom RIGHT: an expressive Auvers church with crooked steep roof and a prominent tall leaning spire accompanied by three small uneven cottages, rich blue-purple night silhouettes, only two tiny amber painted windows. The buildings are hand-painted organic architecture, no cubes, no fence. All four motifs are painted silhouettes, no ground rectangles, no atmosphere or sky, no grid lines.'''
}
def main():
 OUT.mkdir(parents=True,exist_ok=True);ASSETS.mkdir(parents=True,exist_ok=True)
 (OUT/'prompts.json').write_text(json.dumps(PROMPTS,ensure_ascii=False,indent=2),'utf-8')
 conn=sqlite3.connect(Path('C:/Users/星恒/.cc-switch/cc-switch.db').as_uri()+'?mode=ro',uri=True)
 row=conn.execute("select settings_config from providers where app_type='codex' and name='生图'").fetchone();conn.close()
 if row is None:raise RuntimeError('Configured image provider absent')
 config=json.loads(row[0]);base=re.findall(r'base_url\s*=\s*"([^"]+)"',config['config'])[0].rstrip('/')
 headers={'Authorization':'Bearer '+config['auth']['OPENAI_API_KEY'],'User-Agent':'Codex-Image-Reference/1.0','Content-Type':'application/json'}
 for name,prompt in PROMPTS.items():
  dest=ASSETS/(name+'.png');status=OUT/(name+'.json')
  if dest.exists():print(name,'already saved; skipped',flush=True);continue
  if status.exists():raise RuntimeError('Prior submission record exists; review before resubmission: '+name)
  record={'asset':name,'model':'gpt-image-2.6','endpoint':base+'/images/generations','state':'submitted','submitted':time.time()}
  status.write_text(json.dumps(record,indent=2),'utf-8')
  request=urllib.request.Request(record['endpoint'],data=json.dumps({'model':'gpt-image-2.6','prompt':prompt,'size':'1024x1024','output_format':'png','n':1}).encode(),headers=headers,method='POST')
  print('Submitting',name,flush=True)
  try:
   with urllib.request.urlopen(request,timeout=600) as response:result=json.load(response)
   item=result['data'][0]
   if item.get('b64_json'):content=base64.b64decode(item['b64_json'])
   elif item.get('url'):
    with urllib.request.urlopen(urllib.request.Request(item['url'],headers={'User-Agent':headers['User-Agent']}),timeout=120) as response:content=response.read()
   else:raise ValueError('No image payload')
   dest.write_bytes(content)
   with Image.open(dest) as image:image.load();record.update(size=image.size,mode=image.mode)
   record.update(state='saved',bytes=len(content),sha256=hashlib.sha256(content).hexdigest(),completed=time.time())
   status.write_text(json.dumps(record,indent=2),'utf-8');print(name,'saved',record['size'],record['bytes'],flush=True)
  except Exception as error:
   record.update(state='failed_or_unknown',error_type=type(error).__name__);status.write_text(json.dumps(record,indent=2),'utf-8')
   raise RuntimeError('Image request failed/uncertain; no automatic retry: '+type(error).__name__) from None
if __name__=='__main__':main()
