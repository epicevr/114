"""Render actual StarryScene float9 meshes. Preview terrain is explicitly a proxy."""
from pathlib import Path
import sys, subprocess, json, struct, gzip, shutil, argparse, math, hashlib, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[2]
OUT=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-cinematic')))/'visual'
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))

JAVA=r'''
import com.immortaladdon.vangogh.vfx.StarryScene;
import com.immortaladdon.vangogh.vfx.StarryLightRig;
import java.io.*;import java.nio.*;import java.nio.file.*;
public class VisualBinaryExport {
 static final byte[] scratch=new byte[4];
 static void i(OutputStream o,int v)throws Exception{scratch[0]=(byte)v;scratch[1]=(byte)(v>>8);scratch[2]=(byte)(v>>16);scratch[3]=(byte)(v>>24);o.write(scratch);}
 static void f(OutputStream o,float v)throws Exception{i(o,Float.floatToIntBits(v));}
 public static void main(String[] args)throws Exception {
  StringBuilder lights=new StringBuilder("[");float[] lightData=new float[32];
  StarryScene focusScene=new StarryScene(20261207,12,0,false);
  java.lang.reflect.Method focus=Class.forName("com.immortaladdon.vangogh.vfx.StarrySky").getDeclaredMethod("focusPoint",StarryScene.class,int.class,double[].class);focus.setAccessible(true);
  for(int n=0;n<=340;n++) {
   double exit=n>320?(n-320)/20.0:0;
   StarryLightRig.sample(n,exit,12,0,lightData);
   if(n>0)lights.append(',');lights.append("{\"count\":4,\"data\":[");
   for(int k=0;k<32;k++){if(k>0)lights.append(',');lights.append(lightData[k]);}
   lights.append("],\"bloomEnvelope\":").append(StarryLightRig.bloomEnvelope(n,exit)).append(",\"focus\":[");
   focusScene.update(n,exit,(x,z)->0);double[] point=new double[3];
   for(int k=0;k<3;k++){if(k>0)lights.append(',');focus.invoke(null,focusScene,k,point);lights.append('[').append(point[0]).append(',').append(point[1]).append(',').append(point[2]).append(']');}
   lights.append("]}");
  }
  Files.writeString(Paths.get(args[0],"lights.json"),lights.append(']').toString());
  for(int quality=0;quality<2;quality++) {
   StarryScene scene=new StarryScene(20261207,12,0,quality==1);
   try(OutputStream o=new BufferedOutputStream(Files.newOutputStream(Paths.get(args[0],quality==0?"standard.bin":"low.bin")),1024*1024)) {
    o.write(new byte[]{83,78,86,49});i(o,341);i(o,20);
    for(int n=0;n<=340;n++) {
     double age=n,exit=n>320?(n-320)/20.0:0;
     StarryScene.Frame fr=scene.update(age,exit,(x,z)->0);
     f(o,(float)age);f(o,(float)exit);f(o,fr.enclosure);f(o,fr.vignette);
     i(o,fr.particleCount);i(o,fr.solid.vertexCount);i(o,fr.alpha.vertexCount);i(o,fr.additive.vertexCount);
     for(StarryScene.Mesh m:new StarryScene.Mesh[]{fr.solid,fr.alpha,fr.additive}) {
      ByteBuffer b=ByteBuffer.allocate(m.vertexCount*36).order(ByteOrder.LITTLE_ENDIAN);
      b.asFloatBuffer().put(m.vertices,0,m.vertexCount*9);o.write(b.array());
     }
    }
   }
  }
 }
}'''

def export():
    OUT.mkdir(parents=True,exist_ok=True)
    inputs=[*sorted((ROOT/'src/main/java/com/immortaladdon/vangogh/vfx').glob('*.java')),
            *sorted((ROOT/'src/main/resources/assets/vangogh/shaders/core').glob('starry_*.?sh'))]
    hashes={str(p.relative_to(ROOT)):hashlib.sha256(p.read_bytes()).hexdigest() for p in inputs}
    (OUT/'VisualBinaryExport.java').write_text(JAVA)
    scene=ROOT/'src/main/java/com/immortaladdon/vangogh/vfx/StarryScene.java'
    subprocess.run(['D:/java17/bin/javac.exe','-encoding','UTF-8','-d',str(OUT),*[str(p) for p in sorted(scene.parent.glob('*.java'))],str(OUT/'VisualBinaryExport.java')],check=True)
    subprocess.run(['D:/java17/bin/java.exe','-cp',str(OUT),'VisualBinaryExport',str(OUT)],check=True)
    for name in ['standard','low']:
        with (OUT/(name+'.bin')).open('rb') as s,gzip.open(OUT/(name+'.bin.gz'),'wb',compresslevel=4) as d: shutil.copyfileobj(s,d)
    shutil.copy2(ROOT/'src/main/resources/assets/vangogh/textures/vfx/brush_atlas.png',OUT/'brush_atlas.png')
    if hashes!={str(p.relative_to(ROOT)):hashlib.sha256(p.read_bytes()).hexdigest() for p in inputs}:
        raise RuntimeError('Production inputs changed during export; do not use this export as a fixed snapshot')
    (OUT/'export-inputs.json').write_text(json.dumps({'sourceHashes':hashes,'scriptSha256':hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        'seed':20261207,'radius':12,'casterYaw':0,'frames':341,'fps':20,'gameLaunched':False},indent=2))

def frames(name='standard'):
    data=(OUT/(name+'.bin')).read_bytes()
    assert data[:4]==b'SNV1'
    count,fps=struct.unpack_from('<II',data,4); off=12
    lights=json.loads((OUT/'lights.json').read_text('utf-8'))
    for n in range(count):
        age,exit,enc,vig,particles,a,b,c=struct.unpack_from('<ffffIIII',data,off);off+=32
        meshes=[]
        for size in [a,b,c]:
            meshes.append(np.frombuffer(data,dtype='<f4',count=size*9,offset=off).reshape((-1,9)));off+=size*36
        yield {'age':age,'exit':exit,'enclosure':enc,'vignette':vig,'particles':particles,'meshes':meshes,'lights':lights[n]}

VS='''#version 330
uniform mat4 mvp;in vec3 pos;in vec2 uv;in vec4 color;out vec2 vuv;out vec4 tint;
void main(){gl_Position=mvp*vec4(pos,1);vuv=uv;tint=color;}'''
FS='''#version 330
uniform sampler2D atlas;uniform float brightness;uniform float opacity;in vec2 vuv;in vec4 tint;out vec4 frag;
void main(){vec4 t=vuv.x>1.5?vec4(1):texture(atlas,vuv);frag=t*tint;frag.rgb*=brightness;frag.a*=opacity;if(frag.a<0.003)discard;}'''

def camera_matrices(width,height,yaw=0,pitch=0,eye=(0,1.62,0)):
    ya,pi=np.radians([yaw,pitch]);f=np.array([-np.sin(ya)*np.cos(pi),np.sin(pi),np.cos(ya)*np.cos(pi)])
    r=np.cross(f,[0,1,0]);r/=np.linalg.norm(r);u=np.cross(r,f)
    view=np.eye(4);view[0,:3]=r;view[1,:3]=u;view[2,:3]=-f;view[:3,3]=-view[:3,:3]@np.array(eye)
    t=1/np.tan(np.radians(90)/2);near=.08;far=130
    proj=np.zeros((4,4));proj[0,0]=t/(width/height);proj[1,1]=t;proj[2,2]=(far+near)/(near-far);proj[2,3]=2*far*near/(near-far);proj[3,2]=-1
    rotation=view.copy();rotation[:3,3]=0
    return proj@view, np.linalg.inv(proj@rotation)

def matrix(width,height,yaw=0,pitch=0,eye=(0,1.62,0)):
    return camera_matrices(width,height,yaw,pitch,eye)[0].T.astype('f4').tobytes()

def terrain():
    verts=[]
    def quad(p,col):
        for i in [0,1,2,0,2,3]:verts.append([*p[i],.992,.992,*col,1])
    rng=np.random.default_rng(114)
    for x in range(-26,26):
        for z in range(-26,40):
            v=rng.uniform(.85,1.12);c=(.18*v,.25*v,.14*v)
            quad([(x,0,z),(x+1,0,z),(x+1,0,z+1),(x,0,z+1)],c)
    for x,z,h in [(-8,7,2),(7,12,3),(-5,18,1),(9,4,1),(-13,12,4),(3,22,2)]:
        c=(.28,.28,.26)
        quad([(x,h,z),(x+1,h,z),(x+1,h,z+1),(x,h,z+1)],c)
        quad([(x,0,z),(x,h,z),(x+1,h,z),(x+1,0,z)],(.21,.22,.20))
        quad([(x,0,z+1),(x,h,z+1),(x,h,z),(x,0,z)],(.16,.17,.15))
        quad([(x+1,0,z),(x+1,h,z),(x+1,h,z+1),(x+1,0,z+1)],(.18,.19,.17))
    return np.array(verts,dtype='f4')

def sky_backdrop():
    """The production renderer's exact angular sky-only mesh and colors."""
    verts=[]
    for row in range(10):
        for sector in range(24):
            for corner in [0,1,2,0,2,3]:
                up=1 if corner>=2 else 0;right=1 if corner in [1,2] else 0
                lat=-math.pi/2+math.pi*(row+up)/10;az=math.pi*2*(sector+right)/24
                h=math.sin(lat);r=math.cos(lat)*32;high=max(0,h)
                verts.append([r*math.cos(az),h*32,r*math.sin(az),.992,.992,.025+(.004-.025)*high,.075+(.009-.075)*high,.180+(.035-.180)*high,1])
    return np.array(verts,dtype='f4')

def sky_opacity(fr):
    entry=np.clip(fr['age']/24,0,1);ex=fr['exit'];fade=1-ex*ex*(3-2*ex)
    return .86*entry*entry*(3-2*entry)*fade

class Renderer:
    """Same production FS stages. World terrain is a stated, depth-writing preview proxy."""
    def __init__(self,w=1280,h=720):
        import moderngl
        self.gl=moderngl;self.w=w;self.h=h
        try:self.ctx=moderngl.create_standalone_context(require=330)
        except Exception:
            import glfw
            glfw.init();glfw.window_hint(glfw.VISIBLE,glfw.FALSE)
            self.window=glfw.create_window(1,1,'Starry offline',None,None);glfw.make_context_current(self.window)
            self.ctx=moderngl.create_context(require=330)
        c=self.ctx
        self.tex=c.texture((w,h),4);self.depth=c.depth_texture((w,h));self.depth.compare_func=''
        self.fbo=c.framebuffer(self.tex,self.depth)
        self.capture_color=c.texture((w,h),4);self.capture_depth=c.depth_texture((w,h));self.capture_depth.compare_func=''
        self.capture=c.framebuffer(self.capture_color,self.capture_depth)
        self.half=(max(1,w//2),max(1,h//2));self.quarter=(max(1,w//4),max(1,h//4))
        self.emission=c.texture(self.half,4,dtype='f2');self.emission_fbo=c.framebuffer(self.emission)
        self.blur_tex=[c.texture(self.quarter,4,dtype='f2') for _ in range(2)]
        self.blur_fbo=[c.framebuffer(t) for t in self.blur_tex]
        for t in [self.capture_color,self.emission,*self.blur_tex]:
            t.filter=(moderngl.LINEAR,moderngl.LINEAR);t.repeat_x=t.repeat_y=False
        self.prog=c.program(vertex_shader=VS,fragment_shader=FS)
        a=Image.open(OUT/'brush_atlas.png').convert('RGBA')
        self.atlas=c.texture(a.size,4,a.tobytes());self.atlas.filter=(moderngl.LINEAR,moderngl.LINEAR);self.atlas.repeat_x=False;self.atlas.repeat_y=False
        self.prog['atlas']=0
        self.vbo=c.buffer(reserve=8000000,dynamic=True)
        self.vao=c.vertex_array(self.prog,[(self.vbo,'3f 2f 4f','pos','uv','color')])
        self.shader_root=ROOT/'src/main/resources/assets/vangogh/shaders/core'
        read=lambda name:(self.shader_root/name).read_text('utf-8')
        self.pigment=c.program(vertex_shader=read('starry_pigment.vsh'),fragment_shader=read('starry_pigment.fsh'))
        self.pigment_vao=c.vertex_array(self.pigment,[(self.vbo,'3f 2f 4f','Position','UV0','Color')])
        identity=np.eye(4,dtype='f4').tobytes()
        self.pigment['ModelViewMat'].write(identity);self.pigment['SceneInverseView'].write(identity)
        self.pigment['SceneOrigin']=(0,0,0);self.pigment['Sampler0']=0
        self.pigment['ColorModulator']=(1,1,1,1)
        self.emit_prog=c.program(vertex_shader=read('starry_post_emission.vsh'),fragment_shader=read('starry_post_emission.fsh'))
        self.emit_vao=c.vertex_array(self.emit_prog,[(self.vbo,'3f 2f 4f','Position','UV0','Color')])
        self.emit_prog['ModelViewMat'].write(identity);self.emit_prog['Sampler0']=0;self.emit_prog['SceneDepth']=1
        fullscreen=read('starry_post_fullscreen.vsh')
        self.light_prog=c.program(vertex_shader=fullscreen,fragment_shader=read('starry_post_light.fsh'))
        self.light_vao=c.vertex_array(self.light_prog,[])
        self.light_prog['SceneColor']=0;self.light_prog['SceneDepth']=1
        self.blur_prog=c.program(vertex_shader=fullscreen,fragment_shader=read('starry_post_blur.fsh'))
        self.blur_vao=c.vertex_array(self.blur_prog,[]);self.blur_prog['Source']=0
        self.composite_prog=c.program(vertex_shader=fullscreen,fragment_shader=read('starry_post_composite.fsh'))
        self.composite_vao=c.vertex_array(self.composite_prog,[]);self.composite_prog['Bloom']=0
        self.terrain=terrain();self.backdrop=sky_backdrop()
        self.sky=c.program(vertex_shader='''#version 330
        in vec2 pos;out vec2 uv;void main(){uv=pos*.5+.5;gl_Position=vec4(pos,0,1);}''',fragment_shader='''#version 330
        uniform float DarkRoom;in vec2 uv;out vec4 frag;
        void main(){vec3 day=mix(vec3(.48,.61,.67),vec3(.20,.37,.50),uv.y);frag=vec4(mix(day,vec3(.004,.005,.009),DarkRoom),1);}''')
        b=c.buffer(np.array([-1,-1,1,-1,-1,1,1,1],dtype='f4').tobytes());self.skyvao=c.vertex_array(self.sky,[(b,'2f','pos')])
        self.shader_hashes={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in self.shader_root.glob('starry_*.?sh')}
        print('GPU:',c.info['GL_RENDERER'],flush=True)

    def _geometry(self,mesh,pass_number,mvp,pigment_enabled=True,brightness=1,opacity=1):
        if not len(mesh):return
        c,g=self.ctx,self.gl
        self.fbo.depth_mask=(pass_number==0)
        c.enable(g.DEPTH_TEST|g.BLEND);c.blend_func=(g.SRC_ALPHA,g.ONE if pass_number==2 else g.ONE_MINUS_SRC_ALPHA)
        self.vbo.write(mesh.tobytes())
        if pigment_enabled:
            self.pigment['ProjMat'].write(mvp);self.pigment['MaterialPass']=float(pass_number)
            self.pigment['ColorModulator']=(brightness,brightness,brightness,opacity)
            self.pigment_vao.render(vertices=len(mesh))
        else:
            self.prog['mvp'].write(mvp);self.prog['brightness']=brightness;self.prog['opacity']=opacity
            self.vao.render(vertices=len(mesh))

    def render(self,fr,yaw=0,pitch=0,eye=(0,1.62,0),pigment_enabled=True,
               glow=1,bloom=.65,light=.7,glow_enabled=True,bloom_enabled=True,light_enabled=True,
               brightness=1,pigment=1,night=1,dark=False):
        c,g=self.ctx,self.gl;mvp,inv=camera_matrices(self.w,self.h,yaw,pitch,eye);mvp=mvp.T.astype('f4').tobytes()
        self.fbo.use();c.viewport=(0,0,self.w,self.h);self.fbo.depth_mask=True;self.fbo.clear(0,0,0,1,depth=1)
        c.disable(g.DEPTH_TEST|g.BLEND|g.CULL_FACE);self.sky['DarkRoom']=float(dark);self.skyvao.render(g.TRIANGLE_STRIP)
        self.atlas.use(0);self.prog['mvp'].write(matrix(self.w,self.h,yaw,pitch,(0,0,0)))
        self.prog['brightness']=1;self.prog['opacity']=sky_opacity(fr)*night
        self.fbo.depth_mask=False;c.enable(g.BLEND);c.blend_func=(g.SRC_ALPHA,g.ONE_MINUS_SRC_ALPHA)
        self.vbo.write(self.backdrop.tobytes());self.vao.render(vertices=len(self.backdrop))
        c.disable(g.BLEND);c.enable(g.DEPTH_TEST);self.fbo.depth_mask=True
        self.prog['mvp'].write(mvp);self.prog['opacity']=1;self.prog['brightness']=.11 if dark else 1
        self.vbo.write(self.terrain.tobytes());self.vao.render(vertices=len(self.terrain))
        for j in [0,1]:
            mesh=fr['meshes'][j]
            if j==1 and len(mesh):mesh=alpha_order(mesh,yaw,pitch)
            self._geometry(mesh,j,mvp,pigment_enabled,brightness,pigment)
        # Exact production capture order: opaque + alpha, before any additive emission.
        c.copy_framebuffer(self.capture,self.fbo)
        self.fbo.use();self.fbo.depth_mask=False;c.disable(g.DEPTH_TEST|g.BLEND)
        if light_enabled and light>0:
            self.capture_color.use(0);self.capture_depth.use(1)
            data=np.asarray(fr['lights']['data'],dtype='f4').reshape((4,8))
            positions=np.zeros((16,4),dtype='f4');positions[:4,:3]=data[:,:3]-np.array(eye,dtype='f4');positions[:4,3]=data[:,3]
            energies=np.zeros((16,4),dtype='f4');energies[:4]=data[:,4:8]
            self.light_prog['InverseViewProjection'].write(inv.T.astype('f4').tobytes())
            self.light_prog['LightCount']=fr['lights']['count'];self.light_prog['LightPosRadius'].write(positions.tobytes())
            self.light_prog['LightColorEnergy'].write(energies.tobytes());self.light_prog['LightStrength']=light
            self.light_vao.render(vertices=3)
        self.atlas.use(0)
        if glow_enabled and glow>0:self._geometry(fr['meshes'][2],2,mvp,pigment_enabled,brightness,glow)
        # Bloom receives additive geometry only. Scene/world colour is never used as its source.
        self.emission_fbo.use();c.viewport=(0,0,*self.half);self.emission_fbo.clear(0,0,0,0)
        c.disable(g.DEPTH_TEST);c.enable(g.BLEND);c.blend_func=(g.SRC_ALPHA,g.ONE)
        if bloom_enabled and glow_enabled and bloom>0 and glow>0 and len(fr['meshes'][2]):
            self.atlas.use(0);self.capture_depth.use(1);self.emit_prog['ProjMat'].write(mvp)
            self.emit_prog['TargetSize']=self.half;self.emit_prog['ColorModulator']=(brightness,brightness,brightness,glow)
            self.vbo.write(fr['meshes'][2].tobytes());self.emit_vao.render(vertices=len(fr['meshes'][2]))
        c.disable(g.BLEND);c.viewport=(0,0,*self.quarter)
        for axis in [0,1]:
            self.blur_fbo[axis].use();self.blur_fbo[axis].clear(0,0,0,0)
            (self.emission if axis==0 else self.blur_tex[0]).use(0)
            self.blur_prog['TexelStep']=(1/self.quarter[0],0) if axis==0 else (0,1/self.quarter[1])
            self.blur_vao.render(vertices=3)
        self.fbo.use();c.viewport=(0,0,self.w,self.h);self.fbo.depth_mask=False
        if bloom_enabled and bloom>0:
            c.enable(g.BLEND);c.blend_func=(g.ONE,g.ONE);self.blur_tex[1].use(0)
            self.composite_prog['BloomStrength']=bloom*fr['lights']['bloomEnvelope'];self.composite_vao.render(vertices=3)
        self.fbo.depth_mask=True;c.disable(g.BLEND)
        return Image.frombytes('RGBA',(self.w,self.h),self.fbo.read(components=4)).transpose(Image.Transpose.FLIP_TOP_BOTTOM).convert('RGB')

    def pixels(self,attachment='final'):
        if attachment=='final':return np.asarray(Image.frombytes('RGB',(self.w,self.h),self.fbo.read(components=3)).transpose(Image.Transpose.FLIP_TOP_BOTTOM))
        if attachment=='captured':return np.frombuffer(self.capture_color.read(),dtype='u1').reshape((self.h,self.w,4))[::-1,:,:3]
        texture=self.emission if attachment=='emission' else self.blur_tex[1]
        return np.frombuffer(texture.read(),dtype='f2').astype('f4').reshape((texture.height,texture.width,4))[::-1,:,:3]

def alpha_order(mesh,yaw,pitch):
    """Same stable 128 centroid-depth buckets as production StarryAlphaOrder."""
    triangles=mesh.reshape((-1,3,9))
    ya,pi=np.radians([yaw,pitch])
    forward=np.array([-np.sin(ya)*np.cos(pi),np.sin(pi),np.cos(ya)*np.cos(pi)])
    depth=np.sum(triangles[:,:,:3].astype('f8'),axis=1)@forward/3.0
    extent=float(np.max(depth)-np.min(depth))
    if extent<=.000001:return mesh
    buckets=np.clip(((depth-np.min(depth))*(127.0/extent)).astype('i4'),0,127)
    return triangles[np.argsort(-buckets,kind='stable')].reshape((-1,9))

def label(image,seconds,phase):
    d=ImageDraw.Draw(image)
    try:font=ImageFont.truetype('C:/Windows/Fonts/consola.ttf',18)
    except OSError:font=ImageFont.load_default()
    d.rounded_rectangle((20,18,665,78),radius=6,fill=(7,12,25))
    d.text((32,25),'STARRY NIGHT | actual scene meshes | OFFLINE GPU PREVIEW',font=font,fill=(210,223,245))
    d.text((32,49),f'{seconds:04.2f}s  {phase} | proxy terrain / not Minecraft capture',font=font,fill=(163,186,220))
    return image

def render_all(stills=False):
    import imageio_ffmpeg
    renderer=Renderer();keytimes={40:'01-anticipation',86:'02-first-peak',116:'03-unfolded',155:'04-river-peak',333:'05-afterglow'}
    allframes=list(frames()); selected=[]
    ffmpeg=imageio_ffmpeg.get_ffmpeg_exe()
    video=OUT/'starry-night-720p20-offline.mp4'
    proc=None
    if not stills:
        proc=subprocess.Popen([ffmpeg,'-y','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','20','-i','-','-an','-c:v','libx264','-preset','fast','-crf','18','-pix_fmt','yuv420p','-movflags','+faststart',str(video)],stdin=subprocess.PIPE,stderr=(OUT/'ffmpeg.log').open('wb'))
    metrics=[];previous=None
    for n,fr in enumerate(allframes):
        if stills and n not in keytimes:continue
        phase='EXIT' if fr['exit'] else 'GROUND' if n<24 else 'RIFT' if n<56 else 'CANOPY' if n<90 else 'LANDSCAPE' if n<120 else 'STAR RIVER' if n<150 else 'SETTLE' if n<160 else 'IDLE'
        image=renderer.render(fr,yaw=0,pitch=0)
        pixels=np.asarray(image,dtype='f4')/255
        emission=renderer.pixels('emission');bloom=renderer.pixels('bloom')
        metrics.append({'tick':n,'mean':float(pixels.mean()),'p99':float(np.quantile(pixels,.99)),
                        'whiteFraction':float(np.mean(np.min(pixels,axis=2)>.95)),
                        'meanFrameDelta':None if previous is None else float(np.mean(np.abs(pixels-previous))),
                        'maxFrameDelta':None if previous is None else float(np.max(np.abs(pixels-previous))),
                        'emissionEnergy':float(emission.sum()),'blurEnergy':float(bloom.sum())})
        previous=pixels
        image=label(image,n/20,phase)
        if n in keytimes:
            image.save(OUT/(keytimes[n]+'.png'));selected.append(image)
            if n==40:label(renderer.render(fr,yaw=-75,pitch=28),n/20,'EAST RIFT - camera turned east').save(OUT/'02-east-rift-alternate.png')
        if proc:proc.stdin.write(image.tobytes())
        if n%40==0:print('Rendered',n,'/ 340',flush=True)
    if proc:proc.stdin.close();proc.wait();assert proc.returncode==0
    sheet=Image.new('RGB',(1280,1080),(5,9,20))
    for i,image in enumerate(selected):sheet.paste(image.resize((640,360)),((i%2)*640,(i//2)*360))
    sheet.save(OUT/'contact-sheet.png')
    (OUT/'preview-evidence.json').write_text(json.dumps({'source':'actual Java scene float9 and shared StarryLightRig; no substitute VFX geometry',
        'sourceHashes':{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in (ROOT/'src/main/java/com/immortaladdon/vangogh/vfx').glob('*.java')},
        'shaderHashes':renderer.shader_hashes,'atlasSha256':hashlib.sha256((OUT/'brush_atlas.png').read_bytes()).hexdigest(),
        'gpu':renderer.ctx.info['GL_RENDERER'],'resolution':[1280,720],'fps':20,'frames':len(metrics),'durationSeconds':len(metrics)/20,
        'camera':{'eye':[0,1.62,0],'yaw':0,'pitch':0,'fov':90},'terrain':'depth-writing Minecraft-like proxy; not real world geometry',
        'lighting':'production starry_post_light.fsh, captured scene depth reconstruction, shared Java lights; strength .7',
        'bloom':'additive VFX geometry only, half RGBA16F emission, quarter 9tap separable Gaussian blur, production composite strength .65 times shared envelope',
        'fiveKeyTicks':list(keytimes),'metrics':metrics,'directImageInspection':False,'artApproved':False,'transparentDepthWrite':False,'gameValidation':False},indent=2))

def prepare_workbench():
    dest=OUT/'workbench';dest.mkdir(exist_ok=True)
    for path in (ROOT/'tools/starry-night/workbench').glob('*'):
        if path.is_file():shutil.copy2(path,dest/path.name)
    for name in ['low.bin.gz','standard.bin.gz','brush_atlas.png','lights.json','export-inputs.json']:
        shutil.copy2(OUT/name,dest/name)
    shader=ROOT/'src/main/resources/assets/vangogh/shaders/core'
    for path in shader.glob('starry_*.?sh'):shutil.copy2(path,dest/path.name)
    (dest/'shader-manifest.json').write_text(json.dumps({p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in shader.glob('starry_*.?sh')},indent=2))
    (dest/'terrain.bin').write_bytes(terrain().tobytes())
    (dest/'sky-backdrop.bin').write_bytes(sky_backdrop().tobytes())

def mix_audio():
    import soundfile as sf
    import imageio_ffmpeg
    rate=48000;length=int(17.05*rate);mix=np.zeros((length,2),dtype=np.float64)
    cues=[('brush',0,.66),('inhale',1.2,.68),('crack',2.8,.75),('village',4.5,.48),('galaxy',6,.64),('settle',7.5,.50),('idle',8,.38),('exit',16.1,.42)]
    for name,start,gain in cues:
        data,sr=sf.read(ROOT/f'src/main/resources/assets/vangogh/sounds/starry/{name}.ogg',always_2d=True);assert sr==rate
        offset=round(start*rate);n=min(len(data),length-offset);mix[offset:offset+n]+=data[:n]*gain
    t=np.arange(length)/rate;ex=np.clip(t-16,0,1);fade=1-ex*ex*(3-2*ex);mix*=fade[:,None]
    peak=float(np.max(np.abs(mix)));scale=min(1,.97/max(peak,1e-9));mix*=scale
    sf.write(OUT/'production-cues-preview.wav',mix,rate,subtype='PCM_24')
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-i',str(OUT/'starry-night-720p20-offline.mp4'),'-i',str(OUT/'production-cues-preview.wav'),'-c:v','copy','-c:a','aac','-b:a','192k','-shortest','-movflags','+faststart',str(OUT/'starry-night-720p20-audio-offline.mp4')],check=True,stdout=subprocess.DEVNULL,stderr=(OUT/'ffmpeg-audio.log').open('wb'))
    (OUT/'audio-mix-evidence.json').write_text(json.dumps({'source':'actual eight production OGG assets','cues':[{'name':n,'startSeconds':t,'gain':g}for n,t,g in cues],'sampleRate':rate,'viewerStrength':'1, then smooth fade 16..17s','peakBeforeSafetyScale':peak,'safetyScale':scale,'boundary':'offline cue timing mix; no Minecraft sound engine, category volume or environmental audio ducking'},indent=2))

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--export',action='store_true');parser.add_argument('--stills',action='store_true');parser.add_argument('--render',action='store_true');parser.add_argument('--workbench',action='store_true');parser.add_argument('--audio',action='store_true');args=parser.parse_args()
    if args.export:export()
    if args.render or args.stills:render_all(args.stills)
    if args.workbench:prepare_workbench()
    if args.audio:mix_audio()
