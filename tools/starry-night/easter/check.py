"""Fixed-artifact codec/lottery checks plus real production GLSL zenith renders."""
from pathlib import Path
import importlib.util,json,hashlib,subprocess,tempfile,os
import numpy as np
from PIL import Image

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/naiwa-easter'
ASSETS=ROOT/'src/main/resources/assets/vangogh/textures/vfx/easter'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def main():
    build=next(p.parent for p in sorted((ROOT/'out/local-builds').glob('*-full/metadata.json'),reverse=True)
               if json.loads(p.read_text('utf-8')).get('artifact',{}).get('sha256')==sha(ROOT/'dist/vangogh-0.1.0.jar'))
    meta=json.loads((build/'metadata.json').read_text('utf-8'))
    classes=OUT/'test-classes';classes.mkdir(exist_ok=True)
    cp=';'.join([str(build/'classes')]+[v['path'] for v in meta['classpath']])
    quote=lambda v:'"'+str(v).replace('\\','/')+'"'
    with tempfile.TemporaryDirectory(prefix='naiwa-check-',dir='D:/tmp') as temp:
        arg=Path(temp)/'args.txt'
        arg.write_text('\n'.join(['--release','17','-encoding','UTF-8','-proc:none','-cp',quote(cp),'-d',quote(classes),quote(Path(__file__).with_name('EasterChecks.java'))]),'utf-8')
        proc=subprocess.run(['D:/java17/bin/javac.exe','-J-Dfile.encoding=UTF-8','@'+str(arg)],capture_output=True)
        (OUT/'test-javac.log').write_bytes(proc.stdout+proc.stderr)
        assert proc.returncode==0,(proc.stdout+proc.stderr).decode('utf-8','replace')
    proc=subprocess.run(['D:/java17/bin/java.exe','-cp',str(classes)+';'+cp,'EasterChecks'],capture_output=True)
    (OUT/'easter-check.log').write_bytes(proc.stdout+proc.stderr)
    print((proc.stdout+proc.stderr).decode('utf-8','replace'),flush=True);assert proc.returncode==0
    # Reuse the existing exported geometric scene, whose production classes are unchanged.
    os.environ['STARRY_ART_OUTPUT']=str(ROOT/'out/starry-enclosure-fix')
    spec=importlib.util.spec_from_file_location('preview',ROOT/'tools/starry-night/enclosure/preview.py')
    p=importlib.util.module_from_spec(spec);spec.loader.exec_module(p)
    r=p.Renderer(960,720);c,g=r.ctx,r.gl
    source=(p.SHADER/'starry_canvas.fsh').read_text('utf-8')
    program=c.program(vertex_shader=(p.SHADER/'starry_post_fullscreen.vsh').read_text('utf-8'),fragment_shader=source)
    vao=c.vertex_array(program,[])
    capture=c.framebuffer(c.texture((r.w,r.h),4),c.depth_texture((r.w,r.h)));capture.depth_attachment.compare_func=''
    textures={}
    for variant,name in [(1,'naiwa_night'),(2,'naiwa_day')]:
        im=Image.open(ASSETS/(name+'.png')).convert('RGB');t=c.texture(im.size,3,im.tobytes())
        t.filter=(g.LINEAR,g.LINEAR);t.repeat_x=t.repeat_y=False;textures[variant]=t
    visual=OUT/'visual';visual.mkdir(exist_ok=True)
    cases=[]
    def draw(variant,warm,pitch,yaw=0,reveal=1):
        clip=p.camera(r.w,r.h,yaw=yaw,pitch=pitch)
        r.fbo.use();c.viewport=(0,0,r.w,r.h);r.fbo.depth_mask=True;r.fbo.clear(.2,.4,.6,1,depth=1)
        before=r.depth.read();c.copy_framebuffer(capture,r.fbo);r.fbo.use()
        r.fbo.depth_mask=False;c.disable(g.DEPTH_TEST|g.BLEND|g.CULL_FACE)
        r.atlas.use(0);capture.depth_attachment.use(1);textures[variant or 1].use(2)
        program['PigmentAtlas']=0;program['TerrainDepth']=1;program['EasterPortrait']=2
        program['PortraitReveal']=reveal
        program['InverseClip'].write(np.linalg.inv(clip).T.astype('f4').tobytes())
        program['CameraPosition']=(0,1.62,0);program['DomainOriginRadius']=(0,0,0,12)
        program['CanvasState']=(1,warm,0,variant);vao.render(vertices=3)
        assert before==r.depth.read(),'portrait changed terrain depth'
        assert c.error=='GL_NO_ERROR'
        return np.frombuffer(r.fbo.read(components=3),dtype=np.uint8).reshape(r.h,r.w,3).copy()
    for warm in (0,1):
        for variant in (1,2):
            off=draw(0,warm,85);on=draw(variant,warm,85)
            changed=np.max(np.abs(on.astype(int)-off.astype(int)),axis=2)>2
            count=int(changed.sum());assert 45000<count<250000,('unexpected portrait footprint',count)
            # No corners or whole-screen sheet, and no bleed at eye-level.
            assert not changed[:25].any() and not changed[-25:].any() and not changed[:,:25].any() and not changed[:,-25:].any()
            assert np.array_equal(draw(0,warm,0),draw(variant,warm,0)),'portrait leaked into horizontal view'
            assert np.array_equal(off,draw(variant,warm,85,reveal=0)),'hidden entrance differs from normal sky'
            name=f"{'blue' if not warm else 'yellow'}-{'night' if variant==1 else 'day'}"
            Image.fromarray(on).transpose(Image.Transpose.FLIP_TOP_BOTTOM).save(visual/(name+'.png'))
            cases.append({'name':name,'portraitPixels':count,'depthIdentical':True,'horizonIdentical':True,'entranceHiddenIdentical':True})
    # Inspect the continuous reveal using the same production shader, not a composited mockup.
    import imageio_ffmpeg
    for variant in (1,2):
        movie=visual/('night-reveal.mp4' if variant==1 else 'day-reveal.mp4')
        pipe=imageio_ffmpeg.write_frames(str(movie),(r.w,r.h),fps=20,codec='libx264',quality=8,macro_block_size=1);pipe.send(None)
        for frame in range(81):
            a=draw(variant,variant-1,85,reveal=min(1,frame/36))
            pipe.send(np.flipud(a).tobytes())
        pipe.close()
    result={'passed':True,'fullSha256':sha(ROOT/'dist/vangogh-0.1.0.jar'),'productionShaderSha256':sha(p.SHADER/'starry_canvas.fsh'),
            'cases':cases,'shaderFrames':162,'providerImages':{f.name:{'size':Image.open(f).size,'sha256':sha(f)} for f in ASSETS.glob('*.png')},
            'boundary':'Actual production GLSL on local OpenGL; controlled sky/depth fixture, native Minecraft checked separately.'}
    (OUT/'gpu-check.json').write_text(json.dumps(result,indent=2),'utf-8');print('PASS production portrait GLSL',len(cases),'cases / 162 reveal frames',flush=True)

if __name__=='__main__':main()
