"""Deterministic, original pigment/filament atlas. No external artwork or image API."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parents[2]

def paint(seed, elongated=False):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:128, 0:128].astype(float)
    xn = (x-63.5)/61
    yn = (y-63.5)/49
    bend = .07*np.sin(xn*3.6)+.035*np.sin(xn*9+1)
    radial = np.maximum(0, 1-abs(xn)**(3 if elongated else 2.6))
    edge = radial**.24
    shape = np.clip((edge-abs(yn-bend))/.10, 0, 1)
    shape *= np.clip((1-abs(xn))/.12, 0, 1)
    pigment = np.zeros((128,128), float)
    # Individual bristles vary in length, curvature, load and dry gaps.
    for k in range(100):
        center = rng.uniform(-.92,.92)
        line = center + bend + .015*np.sin(xn*rng.uniform(5,17)+rng.uniform(0,7))
        width = rng.uniform(.006,.026)
        filament = np.exp(-((yn-line)/width)**2)
        length = rng.uniform(.65,1.04)
        envelope = np.clip((length-abs(xn+rng.uniform(-.05,.05)))/.09,0,1)
        broken = .25+.75*np.clip(np.sin(xn*rng.uniform(8,28)+rng.uniform(0,7))+.7,0,1)
        pigment += filament*envelope*broken*rng.uniform(.12,.42)
    grain = rng.random((128,128))
    alpha = shape*np.clip(.44+pigment*1.55,0,1)*(.86+.14*grain)
    # Fine scraped paint channels run along the stroke instead of speckle dots.
    for k in range(12):
        c=rng.uniform(-.85,.85)
        channel=np.exp(-((yn-bend-c)/rng.uniform(.006,.014))**2)
        alpha*=1-channel*.63
    if elongated:
        # Continuous ribbon sampling repeats per segment. Keep its broad middle
        # loaded with paint; dry bristles live in RGB and only the rim has gaps.
        edge_x=np.clip((1.015-abs((x-63.5)/63.5))/.10,0,1)
        edge_y=np.clip((1.015-abs((y-63.5)/63.5))/.16,0,1)
        alpha=np.maximum(alpha,(.88+.10*np.clip(pigment,0,1))*edge_x*edge_y)
    gray=np.clip(219+28*pigment+8*grain,205,255)
    return gray, alpha

def main():
    atlas=np.zeros((256,256,4),dtype=np.uint8)
    atlas[:,:,:3]=255  # white RGB even in transparent texels prevents dark fringes
    for ox,seed,long in [(0,114,False),(128,918,True)]:
        gray,a=paint(seed,long)
        atlas[:128,ox:ox+128,:3]=gray[:,:,None].astype('uint8')
        atlas[:128,ox:ox+128,3]=(a*255).astype('uint8')
    y,x=np.mgrid[0:128,0:128].astype(float)
    xx=(x-63.5)/60; yy=(y-63.5)/60
    r=np.sqrt(xx*xx+yy*yy); theta=np.arctan2(yy,xx)
    irregular=1+.13*np.sin(theta*7+1)+.07*np.sin(theta*11+.4)
    star=np.exp(-(r/(.19*irregular))**2)*.82
    star+=.30*np.exp(-((yy+.045*np.sin(xx*14))/.035)**2)*np.exp(-(xx/.75)**2)
    star+=.29*np.exp(-((xx+.03*np.sin(yy*12))/.04)**2)*np.exp(-(yy/.62)**2)
    star+=.13*np.exp(-((yy-xx*.76)/.04)**2)*np.exp(-(r/.48)**2)
    atlas[128:,:128,3]=(np.clip(star,0,1)*255).astype('uint8')
    glow=np.exp(-r*r*5.2)*np.clip((1-r)/.20,0,1)
    atlas[128:,128:,3]=(glow*255).astype('uint8')
    atlas[-4:,-4:]=255
    path=ROOT/'src/main/resources/assets/vangogh/textures/vfx/brush_atlas.png'
    path.parent.mkdir(parents=True,exist_ok=True)
    Image.fromarray(atlas,'RGBA').save(path)
    visual=ROOT/'out/starry-visual'; visual.mkdir(parents=True,exist_ok=True)
    Image.fromarray(atlas,'RGBA').resize((768,768)).save(visual/'brush-atlas-detail.png')
    print(path, path.stat().st_size)

if __name__=='__main__': main()
