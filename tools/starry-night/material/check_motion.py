"""Isolate texture minification under movement, then render the actual saved baseline.

The temporal metric tracks fixed points on the ground of a frozen scene; it does
not treat deliberate paint animation or screen-space camera motion as flicker.
"""
from pathlib import Path
import gzip, hashlib, importlib.util, json, struct, subprocess
import numpy as np
from PIL import Image

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-material-fix'
spec=importlib.util.spec_from_file_location('material_preview',Path(__file__).with_name('preview.py'))
preview=importlib.util.module_from_spec(spec);spec.loader.exec_module(preview)

def load_baseline():
    source=ROOT/'out/starry-terrain-fix/visual/blue-standard.bin.gz'
    qa=json.loads((source.parent.parent/'qa-inputs.json').read_text('utf-8'))
    base=OUT/'baseline'
    for name,digest in qa['sourceHashes'].items():
        assert hashlib.sha256((base/name).read_bytes()).hexdigest()==digest, name
    with gzip.open(source,'rb') as stream:
        assert stream.read(4)==b'VGV2';count,fps=struct.unpack('<II',stream.read(8))
        for tick in range(241):
            age,exit,enc,vig,particles,a,b,c=struct.unpack('<ffffIIII',stream.read(32))
            meshes=[np.frombuffer(stream.read(size*36),dtype='<f4').reshape((-1,9)) for size in (a,b,c)]
    return {'age':age,'exit':exit,'enclosure':enc,'vignette':vig,'particles':particles,'meshes':meshes,'mode':'blue'},source

def at_ground(image,points,mvp):
    visible,ndc=preview.project(points,mvp)
    assert visible.all()
    a=np.asarray(image,dtype='f8')/255
    x=(ndc[:,0]+1)*image.width*.5-.5;y=(1-ndc[:,1])*image.height*.5-.5
    ix=np.floor(x).astype(int);iy=np.floor(y).astype(int)
    assert (ix>=0).all() and (iy>=0).all() and (ix+1<image.width).all() and (iy+1<image.height).all()
    dx=(x-ix)[:,None];dy=(y-iy)[:,None]
    return (a[iy,ix]*(1-dx)+a[iy,ix+1]*dx)*(1-dy)+(a[iy+1,ix]*(1-dx)+a[iy+1,ix+1]*dx)*dy

def main():
    import imageio_ffmpeg
    fr=next(f for n,f in enumerate(preview.frames()) if n==240)
    renderer=preview.Renderer(960,540);gl=renderer.gl
    points=np.array([(x,.025,z) for x in np.linspace(-1.3,1.3,60) for z in np.linspace(1.3,3.6,60)])
    metrics={}
    for filtered,label in [(False,'nearest-reference'),(True,'filtered-candidate')]:
        renderer.atlas.filter=(gl.LINEAR_MIPMAP_LINEAR,gl.LINEAR) if filtered else (gl.NEAREST,gl.NEAREST)
        renderer.atlas.anisotropy=8 if filtered else 1
        samples=[];video=OUT/'visual'/('motion-'+label+'-20fps.mp4')
        with (OUT/'visual'/('motion-'+label+'-ffmpeg.log')).open('wb') as log:
            process=subprocess.Popen([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-f','rawvideo','-pix_fmt','rgb24',
                '-s','960x540','-r','20','-i','-','-an','-c:v','libx264','-crf','17','-pix_fmt','yuv420p',
                '-movflags','+faststart',str(video)],stdin=subprocess.PIPE,stderr=log)
            for n in range(80):
                phase=n/79;eye=(-.18+.36*phase,1.62,0);yaw=-2+4*phase;pitch=-42
                image=renderer.render(fr,eye=eye,yaw=yaw,pitch=pitch)
                assert renderer.ctx.error=='GL_NO_ERROR'
                samples.append(at_ground(image,points,preview.camera(960,540,yaw,pitch,eye)))
                process.stdin.write(image.tobytes())
                if n==40:image.save(OUT/'visual'/('ground-'+label+'.png'))
            process.stdin.close();process.wait();assert process.returncode==0
        values=np.array(samples)
        metrics[label]={'frames':len(values),'trackedGroundPoints':len(points),
            'meanTemporalStdRGB':float(values.std(axis=0).mean()),
            'meanTrackedFrameDeltaRGB':float(np.abs(np.diff(values,axis=0)).mean())}
    ratio=metrics['filtered-candidate']['meanTemporalStdRGB']/metrics['nearest-reference']['meanTemporalStdRGB']
    assert ratio<.8, ('Filtering did not materially reduce fixed-point variation',ratio)
    # Baseline comparison includes the original geometry, original atlas, nearest
    # filtering, and original 128-depth-bucket ordering, all at the same view.
    baseline,source=load_baseline()
    layered=preview.layered_order
    preview.layered_order=lambda mesh,fr,yaw,pitch: preview.old.alpha_order(mesh,yaw,pitch)
    renderer.atlas.write(Image.open(OUT/'baseline/src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png').convert('RGBA').tobytes())
    renderer.atlas.filter=(gl.NEAREST,gl.NEAREST);renderer.atlas.anisotropy=1
    renderer.render(baseline,pitch=-42).save(OUT/'visual/before-ground.png')
    renderer.render(baseline).save(OUT/'visual/before-buildings.png')
    preview.layered_order=layered
    renderer.atlas.write(Image.open(OUT/'visual/brush_atlas.png').convert('RGBA').tobytes())
    renderer.atlas.build_mipmaps(0,3);renderer.atlas.filter=(gl.LINEAR_MIPMAP_LINEAR,gl.LINEAR);renderer.atlas.anisotropy=8
    renderer.render(fr,pitch=-42).save(OUT/'visual/after-ground.png')
    renderer.render(fr).save(OUT/'visual/after-buildings.png')
    result={'passed':True,'gpu':renderer.ctx.info['GL_RENDERER'],'metrics':metrics,'temporalStdRatio':ratio,
        'filterIsolation':'Same frozen candidate geometry/atlas/shader/layer order; only sampler filtering differs.',
        'baselineSource':str(source),'baselineSourceHashesMatchPreservedSource':True,
        'scope':'Fixed ground points in an offline flat-terrain proxy; no proof for all native surfaces or shader packs.',
        'directImageInspection':False}
    (OUT/'motion-check.json').write_text(json.dumps(result,indent=2),'utf-8')
    print(json.dumps(result,indent=2))

if __name__=='__main__':main()
