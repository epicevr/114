"""Generated oil repaint QA and continuous previews; no post bloom, relighting or game launch."""
from pathlib import Path
import argparse, gzip, hashlib, importlib.util, json, math, shutil, struct, subprocess, sys, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[3]
TOOLS=Path(__file__).resolve().parent
OUT=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-enclosure-fix')))
VIS=OUT/'visual'
SHADER=ROOT/'src/main/resources/assets/vangogh/shaders/core'
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
spec=importlib.util.spec_from_file_location('old_preview',ROOT/'tools/starry-night/preview_gpu.py')
old=importlib.util.module_from_spec(spec);spec.loader.exec_module(old)

def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def inputs():
    files=[*sorted((ROOT/'src/main/java/com/immortaladdon/vangogh/vfx').glob('*.java')),
           *sorted(SHADER.glob('starry_pigment.*')),SHADER/'starry_canvas.fsh',
           ROOT/'src/main/java/com/immortaladdon/vangogh/client/vfx/StarryRenderer.java',
           ROOT/'src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png']
    return {str(p.relative_to(ROOT)).replace('\\','/'):sha(p) for p in files}

def compile_and_check(export=False):
    OUT.mkdir(parents=True,exist_ok=True);VIS.mkdir(parents=True,exist_ok=True)
    classes=OUT/'classes';classes.mkdir(exist_ok=True)
    before=inputs()
    files=[*sorted((ROOT/'src/main/java/com/immortaladdon/vangogh/vfx').glob('*.java')),TOOLS/'RepaintChecks.java',TOOLS/'RepaintExport.java',TOOLS/'RepaintCombatChecks.java',TOOLS/'TerrainChecks.java',TOOLS/'MaterialChecks.java',ROOT/'src/main/java/com/immortaladdon/vangogh/client/vfx/StarryAlphaOrder.java']
    process=subprocess.run(['D:/java17/bin/javac.exe','-J-Dfile.encoding=UTF-8','-encoding','UTF-8','-d',str(classes),*[str(p) for p in files]],capture_output=True)
    (OUT/'javac.log').write_bytes(process.stdout+process.stderr)
    if process.returncode:raise RuntimeError((process.stdout+process.stderr).decode('utf-8','replace'))
    process=subprocess.run(['D:/java17/bin/java.exe','-Dfile.encoding=UTF-8','-cp',str(classes),'com.immortaladdon.vangogh.vfx.RepaintChecks'],capture_output=True)
    (OUT/'geometry-check.log').write_bytes(process.stdout+process.stderr)
    print(process.stdout.decode('utf-8','replace'),flush=True)
    if process.returncode:raise RuntimeError(process.stderr.decode('utf-8','replace'))
    process=subprocess.run(['D:/java17/bin/java.exe','-cp',str(classes),'com.immortaladdon.vangogh.vfx.RepaintCombatChecks'],capture_output=True)
    (OUT/'refinement-check.log').write_bytes(process.stdout+process.stderr)
    print(process.stdout.decode('utf-8','replace'),flush=True)
    if process.returncode:raise RuntimeError(process.stderr.decode('utf-8','replace'))
    process=subprocess.run(['D:/java17/bin/java.exe','-cp',str(classes),'com.immortaladdon.vangogh.vfx.TerrainChecks'],capture_output=True)
    (OUT/'terrain-check.log').write_bytes(process.stdout+process.stderr)
    print(process.stdout.decode('utf-8','replace'),flush=True)
    if process.returncode:raise RuntimeError(process.stderr.decode('utf-8','replace'))
    process=subprocess.run(['D:/java17/bin/java.exe','-cp',str(classes),'com.immortaladdon.vangogh.vfx.MaterialChecks'],capture_output=True)
    (OUT/'material-check.log').write_bytes(process.stdout+process.stderr)
    print(process.stdout.decode('utf-8','replace'),flush=True)
    if process.returncode:raise RuntimeError(process.stderr.decode('utf-8','replace'))
    if export:
        subprocess.run(['D:/java17/bin/java.exe','-cp',str(classes),'com.immortaladdon.vangogh.vfx.RepaintExport',str(VIS)],check=True)
        shutil.copy2(ROOT/'src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png',VIS/'brush_atlas.png')
    if before!=inputs():raise RuntimeError('Production inputs changed while checking/exporting; retain logs but do not claim fixed export.')
    manifest={'sourceHashes':before,'toolHashes':{p.name:sha(p) for p in TOOLS.glob('*') if p.is_file()},'seed':20261207,'radius':12,
              'casterYaw':0,'frames':341,'fps':20,'states':['blue','yellow','river'],'qualities':['standard','low'],
              'camera':{'eye':[0,1.62,0],'pitch':0,'fovs':[70,80,90]},'postBloom':False,'sceneRelighting':False,
              'gameLaunched':False,'directImageInspection':False,'artApproved':False}
    (OUT/'qa-inputs.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')

def frames(mode='blue',quality='standard'):
    with gzip.open(VIS/f'{mode}-{quality}.bin.gz','rb') as stream:
        magic,count,fps=struct.unpack('<4sII',stream.read(12));assert magic==b'VGV3' and fps==20
        for n in range(count):
            age,exit,enc,vig,particles,a,b,c,skyEnd,groundEnd=struct.unpack('<ffffIIIIII',stream.read(40))
            meshes=[np.frombuffer(stream.read(size*36),dtype='<f4').reshape((-1,9)) for size in (a,b,c)]
            yield {'age':age,'exit':exit,'enclosure':enc,'vignette':vig,'particles':particles,'meshes':meshes,'mode':mode,'skyEnd':skyEnd,'groundEnd':groundEnd}

def camera(w,h,yaw=0,pitch=0,eye=(0,1.62,0),fov=80):
    ya,pi=np.radians([yaw,pitch]);forward=np.array([-math.sin(ya)*math.cos(pi),math.sin(pi),math.cos(ya)*math.cos(pi)])
    right=np.cross(forward,[0,1,0]);right/=np.linalg.norm(right);up=np.cross(right,forward)
    view=np.eye(4);view[0,:3]=right;view[1,:3]=up;view[2,:3]=-forward;view[:3,3]=-view[:3,:3]@np.array(eye)
    t=1/math.tan(math.radians(fov)/2);near=.08;far=160
    proj=np.zeros((4,4));proj[0,0]=t/(w/h);proj[1,1]=t;proj[2,2]=(far+near)/(near-far);proj[2,3]=2*far*near/(near-far);proj[3,2]=-1
    return proj@view

def backdrop(yellow=False,exit=0):
    """Same camera-centred angular gradient as StarryRenderer, before terrain is drawn."""
    mesh=old.sky_backdrop();high=np.maximum(0,mesh[:,1]/32)
    blue=np.stack([.043+(.055-.043)*high,.106+(.090-.106)*high,.227+(.205-.227)*high],axis=1)
    warm=np.stack([.157+(.105-.157)*high,.545+(.420-.545)*high,.659+(.610-.659)*high],axis=1)
    cooling=exit*exit*(3-2*exit);mesh[:,5:8]=blue+(warm-blue)*((1-cooling) if yellow else 0)
    return mesh

class Renderer:
    def __init__(self,w=1280,h=720):
        import moderngl
        self.gl=moderngl;self.w=w;self.h=h
        try:self.ctx=moderngl.create_standalone_context(require=330)
        except Exception:
            import glfw
            glfw.init();glfw.window_hint(glfw.VISIBLE,glfw.FALSE);self.window=glfw.create_window(1,1,'Van Gogh offline',None,None)
            glfw.make_context_current(self.window);self.ctx=moderngl.create_context(require=330)
        c=self.ctx;self.color=c.texture((w,h),4);self.depth=c.depth_texture((w,h));self.fbo=c.framebuffer(self.color,self.depth)
        self.flat=c.program(vertex_shader=old.VS,fragment_shader=old.FS)
        self.pigment=c.program(vertex_shader=(SHADER/'starry_pigment.vsh').read_text('utf-8'),fragment_shader=(SHADER/'starry_pigment.fsh').read_text('utf-8'))
        self.vbo=c.buffer(reserve=12000000,dynamic=True)
        self.flat_vao=c.vertex_array(self.flat,[(self.vbo,'3f 2f 4f','pos','uv','color')])
        self.pigment_vao=c.vertex_array(self.pigment,[(self.vbo,'3f 2f 4f','Position','UV0','Color')])
        ident=np.eye(4,dtype='f4').tobytes();self.pigment['ModelViewMat'].write(ident);self.pigment['SceneInverseView'].write(ident)
        self.pigment['SceneOrigin']=(0,0,0);self.pigment['Sampler0']=0;self.flat['atlas']=0
        image=Image.open(VIS/'brush_atlas.png').convert('RGBA');self.atlas=c.texture(image.size,4,image.tobytes())
        self.atlas.build_mipmaps(0,3);self.atlas.filter=(moderngl.LINEAR_MIPMAP_LINEAR,moderngl.LINEAR);self.atlas.anisotropy=8;self.atlas.repeat_x=False;self.atlas.repeat_y=False
        self.terrain=old.terrain()
        self.sky=c.program(vertex_shader='''#version 330
        in vec2 pos;out vec2 uv;void main(){uv=pos*.5+.5;gl_Position=vec4(pos,0,1);}''',fragment_shader='''#version 330
        in vec2 uv;out vec4 frag;void main(){frag=vec4(mix(vec3(.48,.61,.67),vec3(.20,.37,.50),uv.y),1);}''')
        skyv=c.buffer(np.array([-1,-1,1,-1,-1,1,1,1],dtype='f4').tobytes());self.skyvao=c.vertex_array(self.sky,[(skyv,'2f','pos')])
        self.hashes={p.name:sha(p) for p in SHADER.glob('starry_pigment.*')}
        print('GPU:',c.info['GL_RENDERER'],flush=True)
    def draw_flat(self,mesh,mvp,opacity=1):
        self.flat['mvp'].write(mvp);self.flat['brightness']=1;self.flat['opacity']=opacity
        self.vbo.write(mesh.tobytes());self.flat_vao.render(vertices=len(mesh))
    def render(self,fr,yaw=0,pitch=0,eye=(0,1.62,0),fov=80,material=True):
        c,g=self.ctx,self.gl;clip=camera(self.w,self.h,yaw,pitch,eye,fov);mvp=clip.T.astype('f4').tobytes()
        self.fbo.use();c.viewport=(0,0,self.w,self.h);self.fbo.depth_mask=True;self.fbo.clear(0,0,0,1,depth=1)
        c.disable(g.DEPTH_TEST|g.BLEND|g.CULL_FACE);self.skyvao.render(g.TRIANGLE_STRIP)
        self.atlas.use(0);self.fbo.depth_mask=True;c.disable(g.BLEND);c.enable(g.DEPTH_TEST);self.draw_flat(self.terrain,mvp)
        if not hasattr(self,'canvas'):
            self.canvas=c.program(vertex_shader=(SHADER/'starry_post_fullscreen.vsh').read_text('utf-8'),fragment_shader=(SHADER/'starry_canvas.fsh').read_text('utf-8'))
            self.canvasvao=c.vertex_array(self.canvas,[])
            self.capture=c.framebuffer(c.texture((self.w,self.h),4),c.depth_texture((self.w,self.h)))
            self.capture.depth_attachment.compare_func=''
        c.copy_framebuffer(self.capture,self.fbo);self.fbo.use()
        c.disable(g.DEPTH_TEST);self.fbo.depth_mask=False;c.enable(g.BLEND);c.blend_func=(g.SRC_ALPHA,g.ONE_MINUS_SRC_ALPHA)
        self.atlas.use(0);self.capture.depth_attachment.use(1)
        self.canvas['PigmentAtlas']=0;self.canvas['TerrainDepth']=1
        self.canvas['InverseClip'].write(np.linalg.inv(clip).T.astype('f4').tobytes())
        self.canvas['CameraPosition']=eye;self.canvas['DomainOriginRadius']=(0,0,0,12)
        ex=fr['exit'];cool=ex*ex*(3-2*ex);en=max(0,min(1,(fr['age']-20)/54));en=en*en*(3-2*en)
        self.canvas['CanvasState']=(en*(1-cool),(1-cool) if fr['mode']=='yellow' else 0,0,0)
        self.canvasvao.render(vertices=3)
        def pigment(mesh,pass_):
            if not len(mesh):return
            if material:
                self.pigment['ProjMat'].write(mvp);self.pigment['MaterialPass']=float(pass_);self.pigment['ColorModulator']=(1,1,1,1)
                self.vbo.write(mesh.tobytes());self.pigment_vao.render(vertices=len(mesh))
            else:self.draw_flat(mesh,mvp)
        a,b=fr['skyEnd'],fr['groundEnd'];mesh=fr['meshes'][1]
        pigment(layered_order(mesh,fr,yaw,pitch)[b:],1)
        c.enable(g.DEPTH_TEST);pigment(mesh[a:b],1)
        self.fbo.depth_mask=True;c.disable(g.BLEND)
        return Image.frombytes('RGB',(self.w,self.h),self.fbo.read(components=3)).transpose(Image.Transpose.FLIP_TOP_BOTTOM)

def layered_order(mesh,fr,yaw,pitch):
    ya,pi=np.radians([yaw,pitch]);f=np.array([-math.sin(ya)*math.cos(pi),math.sin(pi),math.cos(ya)*math.cos(pi)])
    def exact(m):
        if not len(m):return m
        tri=m.reshape((-1,3,9));d=tri[:,:,:3].mean(axis=1)@f
        return tri[np.argsort(-d,kind='stable')].reshape((-1,9))
    a,b=fr['skyEnd'],fr['groundEnd']
    return np.concatenate([exact(mesh[:a]),mesh[a:b],exact(mesh[b:])])

def project(points,mvp):
    xyz=np.c_[points,np.ones(len(points))]@mvp.T;valid=xyz[:,3]>.08;ndc=xyz[:,:3]/np.maximum(xyz[:,3,None],1e-9)
    return valid&(np.max(np.abs(ndc[:,:2]),axis=1)<=1),ndc

def gpu(render=False,stills=False):
    import imageio_ffmpeg
    renderer=Renderer();results={};focus=json.loads((VIS/'focus.json').read_text('utf-8'))
    keyticks={12:'ground',72:'underpaint',120:'unfolded',160:'formed',240:'hold',330:'cooling',339:'last-stroke',340:'gone'}
    for mode in ('blue','yellow'):
        previous=None;metrics=[];proc=None;projection=[]
        if render:
            command=[imageio_ffmpeg.get_ffmpeg_exe(),'-y','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','20','-i','-','-an','-c:v','libx264','-preset','fast','-crf','18','-pix_fmt','yuv420p','-movflags','+faststart',str(VIS/f'{mode}-720p20-offline.mp4')]
            proc=subprocess.Popen(command,stdin=subprocess.PIPE,stderr=(VIS/f'{mode}-ffmpeg.log').open('wb'))
        for n,fr in enumerate(frames(mode)):
            if not render and n not in keyticks:continue
            image=renderer.render(fr);pixels=np.asarray(image,dtype='f4')/255
            metrics.append({'tick':n,'mean':float(pixels.mean()),'nearWhiteFraction':float(np.mean(np.min(pixels,axis=2)>.95)),
                            'meanFrameDelta':None if previous is None else float(np.mean(np.abs(pixels-previous))),
                            'vertices':sum(len(m) for m in fr['meshes']),'additiveVertices':len(fr['meshes'][2]),'glError':renderer.ctx.error})
            previous=pixels
            if n in keyticks:
                if stills:image.save(VIS/f'{mode}-{n:03}-{keyticks[n]}.png')
                actual=np.concatenate([m[:,:3] for m in fr['meshes'] if len(m)],axis=0) if any(len(m) for m in fr['meshes']) else np.zeros((0,3))
                focus_points=np.asarray(focus[mode][n]);nearest=[];distances=[]
                for point in focus_points:
                    if len(actual):
                        distance=np.sum((actual-point)**2,axis=1);k=int(np.argmin(distance));nearest.append(actual[k]);distances.append(float(np.sqrt(distance[k])))
                    else:nearest.append(point);distances.append(None)
                for fov in (70,80,90):
                    for offset in (0,.35,.65):
                        eye=(offset*12,1.62,offset*12*.21);mvp=camera(1280,720,0,0,eye,fov)
                        visible,ndc=project(focus_points,mvp);actual_visible,actual_ndc=project(np.asarray(nearest),mvp)
                        names=['mainCurl','moon','riverCrest','star0','star1','star2'] if mode=='blue' else ['seedDisk','crownTop','crowCenter']
                        projection.append({'tick':n,'fov':fov,'offsetR':offset,'focusNames':names,
                                           'visible':visible.tolist(),'ndc':ndc[:,:2].tolist(),'nearestEmittedVertexDistance':distances,
                                           'nearestVertexVisible':actual_visible.tolist(),'nearestVertexNdc':actual_ndc[:,:2].tolist()})
                        if n==240 and offset==0:
                            assert all(visible) and all(actual_visible),(mode,fov,'principal focus outside flat FOV')
                            if mode=='blue':assert ndc[0,0]<0 and ndc[1,0]>0,'Authored main curl must read screen-left and moon screen-right'
                        alternate=renderer.render(fr,eye=eye,fov=fov)
                        assert renderer.ctx.error=='GL_NO_ERROR'
            if proc:proc.stdin.write(image.tobytes())
            if n%80==0:print(mode,'rendered',n,'/340',flush=True)
        if proc:proc.stdin.close();proc.wait();assert proc.returncode==0
        results[mode]={'frames':len(metrics),'metrics':metrics,'focusProjection':projection}
    assert inputs()==json.loads((OUT/'qa-inputs.json').read_text('utf-8'))['sourceHashes'],'Production changed since export'
    evidence={'source':'actual Java float9 geometry + unmodified production starry_pigment shader','gpu':renderer.ctx.info['GL_RENDERER'],
              'shaderHashes':renderer.hashes,'camera':{'eye':[0,1.62,0],'pitch':0,'fovs':[70,80,90],'defaultFov':80},
              'resolution':[1280,720],'fps':20,'postBloom':False,'sceneRelighting':False,'terrain':'depth-writing flat world proxy with sample blocks',
              'directImageInspection':False,'artApproved':False,'nativeGameValidation':False,'states':results}
    (OUT/'gpu-check.json').write_text(json.dumps(evidence,indent=2),encoding='utf-8')
    print('PASS dual GPU, shader compile, FOV/pitch/offset and continuous framebuffer checks; no image inspection')

def workbench():
    dest=VIS/'workbench';dest.mkdir(exist_ok=True)
    for name in ('index.html','workbench.js'):shutil.copy2(TOOLS/name,dest/name)
    for mode in ('blue','yellow','river'):
        for quality in ('standard','low'):
            source=VIS/f'{mode}-{quality}.bin.gz';target=dest/source.name
            if not target.exists():os.link(source,target)
            elif not os.path.samefile(source,target):shutil.copy2(source,target)
    shutil.copy2(VIS/'brush_atlas.png',dest/'brush_atlas.png');shutil.copy2(OUT/'qa-inputs.json',dest/'qa-inputs.json')
    for p in [*SHADER.glob('starry_pigment.*'),SHADER/'starry_canvas.fsh',SHADER/'starry_post_fullscreen.vsh']:shutil.copy2(p,dest/p.name)
    (dest/'terrain.bin').write_bytes(old.terrain().tobytes())
    (dest/'blue-backdrop.bin').write_bytes(backdrop().tobytes());(dest/'yellow-backdrop.bin').write_bytes(backdrop(True).tobytes())
    (dest/'shader-manifest.json').write_text(json.dumps({p.name:sha(p) for p in [*SHADER.glob('starry_pigment.*'),SHADER/'starry_canvas.fsh',SHADER/'starry_post_fullscreen.vsh']},indent=2))
    print('Prepared dual-state workbench:',dest)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    for flag in ('check','export','render','stills','workbench'):parser.add_argument('--'+flag,action='store_true')
    args=parser.parse_args()
    if args.check or args.export:compile_and_check(args.export)
    if args.render or args.stills:gpu(args.render,args.stills)
    if args.workbench:workbench()
