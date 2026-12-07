"""Exercise production GLSL at the angular branch and against depth-writing fixtures."""
from pathlib import Path
import importlib.util, json, hashlib
import numpy as np

ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-enclosure-fix'
spec=importlib.util.spec_from_file_location('preview',Path(__file__).with_name('preview.py'))
p=importlib.util.module_from_spec(spec);spec.loader.exec_module(p)

def main():
    r=p.Renderer(512,288);c,g=r.ctx,r.gl
    source=(p.SHADER/'starry_canvas.fsh').read_text('utf-8')
    vertex=(p.SHADER/'starry_post_fullscreen.vsh').read_text('utf-8')
    prefix=source.split('void main(){')[0]
    regressions=[]
    for gold in (False,True):
        for row in (.1,.5,.9):
            pair=[]
            for wrap in (False,True):
                expr='fract(u+.5)-.5' if wrap else 'u'
                pr=c.program(vertex_shader=vertex,fragment_shader=prefix+'void main(){float u=.5+(texCoord.x-.5-1./512.)*.1;fragColor=periodicPaint('+expr+','+str(row)+','+str(gold).lower()+');}')
                r.fbo.use();c.viewport=(0,0,r.w,r.h);c.disable(g.DEPTH_TEST|g.BLEND);r.atlas.use(0);pr['PigmentAtlas']=0
                va=c.vertex_array(pr,[]);va.render(vertices=3)
                pair.append(np.frombuffer(r.fbo.read(components=3),dtype=np.uint8).astype(int))
                va.release();pr.release()
            error=int(np.max(np.abs(pair[0]-pair[1])))
            assert error<=1,('angular branch produced a mip stripe',gold,row,error)
            regressions.append({'gold':gold,'row':row,'maxChannelDifference8bit':error})

    def quad(points,color):
        return np.array([[*points[i],.992,.992,*color,1] for i in (0,1,2,0,2,3)],dtype='f4')
    floor=quad([(-50,0,-50),(-50,0,50),(50,0,50),(50,0,-50)],(.45,.45,.45))
    wall=quad([(-10,0,10),(0,0,10),(0,16,10),(-10,16,10)],(1,0,1))
    outside=quad([(1,0,19),(10,0,19),(10,10,19),(1,10,19)],(1,0,1))
    actor=quad([(-.5,0,4),(.5,0,4),(.5,1.6,4),(-.5,1.6,4)],(.1,.9,.1))
    terrain=np.concatenate([floor,wall,outside])
    program=c.program(vertex_shader=vertex,fragment_shader=source);vao=c.vertex_array(program,[])
    capture=c.framebuffer(c.texture((r.w,r.h),4),c.depth_texture((r.w,r.h)))
    capture.depth_attachment.compare_func=''
    clip=p.camera(r.w,r.h,eye=(0,1.62,0));mvp=clip.T.astype('f4').tobytes()
    states=[]
    for warm in (0,1):
        r.fbo.use();c.viewport=(0,0,r.w,r.h);r.fbo.depth_mask=True;r.fbo.clear(.3,.5,.7,1,depth=1)
        c.enable(g.DEPTH_TEST);c.disable(g.BLEND|g.CULL_FACE);r.atlas.use(0);r.draw_flat(terrain,mvp)
        before=np.frombuffer(r.fbo.read(components=3),dtype=np.uint8).reshape(r.h,r.w,3).copy()
        depthBefore=r.depth.read();c.copy_framebuffer(capture,r.fbo);r.fbo.use()
        c.disable(g.DEPTH_TEST);r.fbo.depth_mask=False;c.enable(g.BLEND);c.blend_func=(g.SRC_ALPHA,g.ONE_MINUS_SRC_ALPHA)
        r.atlas.use(0);capture.depth_attachment.use(1)
        program['PigmentAtlas']=0;program['TerrainDepth']=1;program['InverseClip'].write(np.linalg.inv(clip).T.astype('f4').tobytes())
        program['CameraPosition']=(0,1.62,0);program['DomainOriginRadius']=(0,0,0,12);program['CanvasState']=(1,warm,0,0)
        vao.render(vertices=3)
        after=np.frombuffer(r.fbo.read(components=3),dtype=np.uint8).reshape(r.h,r.w,3).copy()
        assert depthBefore==r.depth.read(),'canvas altered game depth'
        marker=(before[:,:,0]>180)&(before[:,:,2]>180)&(before[:,:,1]<40)
        remaining=(after[:,:,0]>180)&(after[:,:,2]>180)&(after[:,:,1]<40)
        assert marker.sum()>1000 and not np.any(remaining&marker)
        unchanged=np.max(np.abs(after.astype(int)-before.astype(int)),axis=2)<=1
        assert int(unchanged[:r.h//4].sum())>r.w*r.h//10,'near walking surface was covered'
        r.atlas.use(0);c.enable(g.DEPTH_TEST);r.fbo.depth_mask=True;c.disable(g.BLEND);r.draw_flat(actor,mvp)
        actors=np.frombuffer(r.fbo.read(components=3),dtype=np.uint8).reshape(r.h,r.w,3)
        actorPixels=int(np.sum((actors[:,:,1]>150)&(actors[:,:,0]<80)&(actors[:,:,2]<80)))
        assert actorPixels>1000 and c.error=='GL_NO_ERROR'
        states.append({'warm':warm,'markerPixelsBefore':int(marker.sum()),'markerPixelsRemaining':int(np.sum(remaining&marker)),
                       'preservedFloorPixels':int(unchanged[:r.h//4].sum()),'actorPixelsAfterCanvas':actorPixels,'depthByteIdentical':True})
    result={'passed':True,'productionShaderSha256':hashlib.sha256(source.encode('utf-8')).hexdigest(),
            'angularBranchTests':regressions,'terrainAndActorProxy':states,
            'boundary':'Actual production GLSL, synthetic depth-writing fixtures; native entities separately verified.'}
    (OUT/'canvas-check.json').write_text(json.dumps(result,indent=2),'utf-8')
    print(json.dumps(result,indent=2))

if __name__=='__main__':main()
