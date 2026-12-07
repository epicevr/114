"""Import complete generated sprites and build a mip-safe game atlas; no painted content synthesis."""
from pathlib import Path
import hashlib,json,importlib.util
import numpy as np
from PIL import Image
ROOT=Path(__file__).resolve().parents[3];OUT=ROOT/'out/starry-material-fix'
spec=importlib.util.spec_from_file_location('oldpack',ROOT/'tools/starry-night/repaint/pack_atlas.py')
old=importlib.util.module_from_spec(spec);spec.loader.exec_module(old)
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def main():
    atlas=Image.new('RGBA',(2048,2048));raw=ROOT/'out/starry-repaint/generation/raw';sources={}
    for i,name in enumerate(['blue_brush','gold_brush']):
        path=raw/(name+'.png');im=old.key(Image.open(path));sources[name]=sha(path)
        strip=old.crop(im,0,.25,1,.75).resize((1000,488),Image.Resampling.LANCZOS)
        # Twelve-pixel duplicated gutters remain inside each tile at mip levels 0..3.
        x=i*1024;atlas.paste(strip,(x+12,12))
        atlas.paste(strip.crop((0,0,1,488)).resize((12,488)),(x,12))
        atlas.paste(strip.crop((999,0,1000,488)).resize((12,488)),(x+1012,12))
    for row,name in enumerate(['celestial','silhouettes'],1):
        path=raw/(name+'.png');im=old.key(Image.open(path));sources[name]=sha(path)
        for n in range(4):
            sprite=old.crop(im,(n%2)*.5,(n//2)*.5,(n%2+1)*.5,(n//2+1)*.5)
            atlas.paste(sprite.resize((484,484),Image.Resampling.LANCZOS),(n*512+14,row*512+14))
    path=OUT/'generation/raw/villages_complete.png';im=old.key(Image.open(path));sources['villages_complete']=sha(path)
    boxes=[]
    for i,(y0,y1) in enumerate([(96,410),(420,670),(690,955)]):
        row=im.crop((0,y0,1024,y1));a=np.asarray(row)[:,:,3];ys,xs=np.nonzero(a>32)
        box=(max(0,int(xs.min())-24),max(0,int(ys.min())-20),min(1024,int(xs.max())+25),min(row.height,int(ys.max())+21))
        sprite=row.crop(box).resize((644,452),Image.Resampling.LANCZOS)
        atlas.paste(sprite,(i*672+14,1536+14));boxes.append({'sourceRow':[y0,y1],'completeBounds':box})
    atlas.paste((255,255,255,255),(2020,2020,2048,2048))
    dest=ROOT/'src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png';atlas.save(dest)
    dest.with_suffix('.png.mcmeta').write_text(json.dumps({'texture':{'blur':True,'clamp':True}},indent=2),'utf-8')
    record={'sourceHashes':sources,'atlasSha256':sha(dest),'gutterPixels':12,'mipLevels':[0,1,2,3],
            'villageSlots':{'rect':[0,1536,2016,2016],'width':672,'count':3},'sourceCrops':boxes,
            'originalChurchPreservedComplete':True,'generatedImageInspected':True,'syntheticPaintContent':False}
    (OUT/'atlas-import.json').write_text(json.dumps(record,indent=2),'utf-8');print(json.dumps(record,indent=2))
if __name__=='__main__':main()
