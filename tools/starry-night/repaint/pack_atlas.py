"""Import generated bitmap assets: black-key alpha and deterministic atlas packing only."""
from pathlib import Path
import hashlib,json
import numpy as np
from PIL import Image
ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-repaint'
RAW=OUT/'generation/raw'
DEST=ROOT/'src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def key(image):
    a=np.array(image.convert('RGB'),dtype=np.uint8)
    strength=np.max(a,axis=2).astype(float)
    alpha=np.clip((strength-3)/18,0,1);alpha=alpha*alpha*(3-2*alpha)
    return Image.fromarray(np.dstack([a,(alpha*255).astype('uint8')]),'RGBA')
def crop(image,x0,y0,x1,y1):
    w,h=image.size;return image.crop(tuple(round(v) for v in (w*x0,h*y0,w*x1,h*y1)))
def main():
    names=['blue_brush','gold_brush','celestial','silhouettes'];images={};stats={}
    for name in names:
        p=RAW/(name+'.png');im=Image.open(p);im.load();images[name]=key(im)
        a=np.asarray(images[name]);stats[name]={'sha256':sha(p),'sourceSize':im.size,'coverage':float(np.mean(a[:,:,3]>.1*255)),
            'borderCoverage':float(np.mean(np.concatenate([a[:8,:,3].flatten(),a[-8:,:,3].flatten(),a[:,:8,3].flatten(),a[:,-8:,3].flatten()])>25))}
    atlas=Image.new('RGBA',(2048,2048),(0,0,0,0))
    for i,name in enumerate(names[:2]):atlas.paste(crop(images[name],0,.25,1,.75).resize((1024,512),Image.Resampling.LANCZOS),(i*1024,0))
    for row,name in enumerate(names[2:],1):
        for tile in range(4):
            x=tile%2;y=tile//2
            im=crop(images[name],x*.5,y*.5,(x+1)*.5,(y+1)*.5)
            atlas.paste(im.resize((512,512),Image.Resampling.LANCZOS),(tile*512,row*512))
    # The extra village-only request failed. The building fragment comes from the successful
    # church/cottages painting, below the spire, with three different crop windows. No new art is fabricated.
    church=crop(images['silhouettes'],.5,.5,1,1)
    for i,box in enumerate([(0,.42,1,1),(0,.49,.62,1),(.37,.46,1,1)]):
        fragment=crop(church,*box).resize((680,470),Image.Resampling.LANCZOS)
        atlas.paste(fragment,(i*680,1536))
    atlas.paste((255,255,255,255),(2020,2020,2048,2048))
    DEST.parent.mkdir(parents=True,exist_ok=True);atlas.save(DEST)
    # A neutral material mask retains the generated knife's bristles for the portrait flash.
    knife=crop(images['celestial'],.5,.5,1,1).resize((512,512),Image.Resampling.LANCZOS)
    data=np.asarray(knife).copy();lum=np.max(data[:,:,:3],axis=2)
    neutral=(255*np.power(lum/255.0,.40)).astype('uint8')
    data[:,:,:3]=neutral[:,:,None]
    mask=DEST.with_name('knife_mask.png');Image.fromarray(data).save(mask)
    record={'sources':stats,'atlas':{'path':str(DEST),'size':atlas.size,'sha256':sha(DEST)},'transforms':['black key alpha','crop','resample','pack'],
            'villageSource':'lower church-and-cottages region of silhouettes; three unequal crop windows','directImageInspection':False,
            'neutralKnifeMask':{'sha256':sha(mask),'source':'celestial lower-right knife, luminance mask'},'generatedImages':4,'additionalVillageRequest':'failed_or_unknown, not retried'}
    (OUT/'atlas-import.json').write_text(json.dumps(record,ensure_ascii=False,indent=2),'utf-8')
    print(json.dumps(record,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
