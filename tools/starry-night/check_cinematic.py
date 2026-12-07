"""Changed-feature GPU QA. Numerical framebuffer reads only; never opens an image."""
from pathlib import Path
import json
import numpy as np
import preview_gpu as preview

OUT=preview.OUT


def material_probe(renderer, start, end, segments=1, carrier=False):
    c,g=renderer.ctx,renderer.gl
    texture=c.texture((512,96),4,dtype='f4');fbo=c.framebuffer(texture)
    fbo.use();c.viewport=(0,0,512,96);fbo.clear(0,0,0,0);c.disable(g.BLEND|g.DEPTH_TEST|g.CULL_FACE)
    vertices=[]
    for i in range(segments):
        x0=-1+2*i/segments;x1=-1+2*(i+1)/segments
        u0=start+(end-start)*i/segments;u1=start+(end-start)*(i+1)/segments
        quad=[(x0,-1,u0,0),(x1,-1,u1,0),(x1,1,u1,1),(x0,1,u0,1)]
        for k in (0,1,2,0,2,3):
            x,y,u,v=quad[k]
            vertices.append([x,y,0,.992 if carrier else u,.992 if carrier else v,.25,.45,.65,1])
    mesh=np.asarray(vertices,dtype='f4');renderer.vbo.write(mesh.tobytes());renderer.atlas.use(0)
    renderer.pigment['ProjMat'].write(np.eye(4,dtype='f4').tobytes());renderer.pigment['MaterialPass']=1
    renderer.pigment['ColorModulator']=(1,1,1,1);renderer.pigment_vao.render(vertices=len(mesh))
    pixels=np.frombuffer(texture.read(),dtype='f4').reshape((96,512,4)).copy()
    fbo.release();texture.release()
    return pixels


def run(skip_material=False):
    frames=list(preview.frames());renderer=preview.Renderer(640,360);observations=[]
    def check(condition,message,**metrics):
        entry={'check':message,'passed':bool(condition),**metrics};observations.append(entry)
        print(('PASS ' if condition else 'FAIL ')+message+' '+json.dumps(metrics),flush=True)
        if not condition:
            (OUT/'cinematic-gpu-checks.json').write_text(json.dumps({'passed':False,'checks':observations,'directImageInspection':False},indent=2))
            raise AssertionError(message)
    if not skip_material:
        # True production fragment shader, not a translated material formula.
        strip=material_probe(renderer,2,10)
        centre=float(strip[42:54,:,3].mean());edge=float(np.r_[strip[:4,:,3].ravel(),strip[-4:,:,3].ravel()].mean())
        colour_std=float(strip[15:81,:,0:3].std(axis=(0,1)).mean())
        check(centre>.95 and edge<.35 and colour_std>.015,'production brush creates a loaded centre, feathered alpha and material colour variation',centreAlpha=centre,edgeAlpha=edge,colourStd=colour_std)
        loop0=material_probe(renderer,2,2);loop1=material_probe(renderer,10,10)
        seam=float(np.max(np.abs(loop0-loop1)))
        check(seam<.001,'production brush closes material phase at u2/u10',maximumRgbaError=seam)
        split_a=material_probe(renderer,3.44,8.56,8);split_b=material_probe(renderer,3.44,8.56,32)
        split_error=float(np.max(np.abs(split_a-split_b)))
        check(split_error<.003,'continuous brush UV is independent of tessellation',segments=[8,32],maximumRgbaError=split_error)
        carrier=material_probe(renderer,0,0,carrier=True)
        check(float(carrier[:,:,3].min())>.999,'atlas5 architecture coverage remains intact',minimumAlpha=float(carrier[:,:,3].min()))
    # These frames contain the actual shared Java light samples and their exact temporal envelopes.
    for tick in (86,155):
        fr=dict(frames[tick]);fr['meshes']=[np.zeros((0,9),dtype='f4')]*3
        eye=(0,14,-15);pitch=-35
        renderer.render(fr,eye=eye,pitch=pitch,glow_enabled=False,bloom_enabled=False,light_enabled=False,dark=True,night=0)
        unlit=renderer.pixels().astype('f4')/255
        renderer.render(fr,eye=eye,pitch=pitch,glow_enabled=False,bloom_enabled=False,light_enabled=True,dark=True,night=0)
        lit=renderer.pixels().astype('f4')/255;delta=(lit-unlit).mean(axis=2)
        depth=np.frombuffer(renderer.capture_depth.read(),dtype='f4').reshape((renderer.h,renderer.w))[::-1]
        x,y=np.meshgrid((np.arange(renderer.w)+.5)/renderer.w*2-1,1-(np.arange(renderer.h)+.5)/renderer.h*2)
        clip=np.stack((x,y,depth*2-1,np.ones_like(x)),axis=-1)
        inv=preview.camera_matrices(renderer.w,renderer.h,0,pitch,eye)[1]
        position=clip@inv.T;position=position[:,:,:3]/position[:,:,3:4]
        lamps=np.asarray(fr['lights']['data'],dtype='f4').reshape((4,8));active=lamps[lamps[:,7]>.001]
        distance=np.stack([np.linalg.norm(position-(lamp[:3]-eye),axis=2)/lamp[3] for lamp in active])
        nearest=distance.min(axis=0);valid=depth<.99999;near=valid&(nearest<.82);far=valid&(nearest>1.05)
        near_mean=float(delta[near].mean()) if near.any() else 0
        far_max=float(np.abs(delta[far]).max()) if far.any() else 999
        check(near.sum()>100 and far.sum()>100 and near_mean>.002 and far_max<.004,
              'production depth reconstruction lights nearby dark surfaces and leaves distant surfaces unchanged',tick=tick,nearPixels=int(near.sum()),farPixels=int(far.sum()),nearMeanIncrease=near_mean,farMaximumChange=far_max)
    rig=[np.asarray(fr['lights']['data']).reshape((4,8)) for fr in frames]
    check(rig[86][1,7]>rig[240][1,7]*3 and rig[155][2,7]>rig[240][2,7]*3 and np.max(rig[340][:,7])==0,
          'shared Java lights have sky and river peaks, a lower sustain, and zero exit',skyPeak=float(rig[86][1,7]),skySustain=float(rig[240][1,7]),riverPeak=float(rig[155][2,7]),riverSustain=float(rig[240][2,7]))
    fr=frames[155]
    renderer.render(fr,bloom_enabled=False);core=renderer.pixels().astype('f4')/255
    renderer.render(fr);full=renderer.pixels().astype('f4')/255;emission=renderer.pixels('emission')
    emission_full=np.repeat(np.repeat(emission,2,axis=0),2,axis=1)[:renderer.h,:renderer.w]
    core_mask=np.max(emission_full,axis=2)>.10;outside=np.max(emission_full,axis=2)<.002
    change=full-core;halo=outside&(np.max(change,axis=2)>1/255)
    check(emission.sum()>1 and halo.sum()>10 and np.min(change)>-.004 and core_mask.sum()>0,
          'production bloom adds light beyond VFX emission while preserving the core',emissionEnergy=float(emission.sum()),corePixels=int(core_mask.sum()),haloPixels=int(halo.sum()),maximumBloomContribution=float(change.max()),minimumCoreChange=float(change[core_mask].min()))
    no_emission=dict(fr);no_emission['meshes']=[fr['meshes'][0],fr['meshes'][1],np.zeros((0,9),dtype='f4')]
    renderer.render(no_emission,bloom_enabled=False);world_no_bloom=renderer.pixels().copy()
    renderer.render(no_emission,bloom_enabled=True);world_bloom=renderer.pixels()
    check(np.array_equal(world_no_bloom,world_bloom) and np.max(renderer.pixels('emission'))==0,
          'world and pigment colour are excluded from the bloom input',maximumWorldPixelDifference=int(np.max(np.abs(world_bloom.astype('i2')-world_no_bloom.astype('i2')))))
    for tick in (116,155):
        fr=frames[tick]
        for offset in (0,.35,.65):
            eye=(12*offset,1.62,12*offset*.21)
            renderer.render(fr,eye=eye,light_enabled=False);actual=renderer.pixels().astype('f4')/255
            empty=dict(fr);empty['meshes']=[np.zeros((0,9),dtype='f4')]*3
            renderer.render(empty,eye=eye,light_enabled=False);base=renderer.pixels().astype('f4')/255
            mvp=preview.camera_matrices(renderer.w,renderer.h,0,0,eye)[0]
            for index,name in ((0,'primary-curl'),(1,'moon'),(2,'comet')):
                if index==2 and tick!=155:continue
                point=np.r_[fr['lights']['focus'][index],1];clip=mvp@point;ndc=clip[:3]/clip[3]
                visible=clip[3]>0 and abs(ndc[0])<.98 and abs(ndc[1])<.98
                px=int((ndc[0]*.5+.5)*renderer.w);py=int((.5-ndc[1]*.5)*renderer.h)
                x0,x1=max(0,px-10),min(renderer.w,px+11);y0,y1=max(0,py-10),min(renderer.h,py+11)
                local=float(np.max(np.abs(actual[y0:y1,x0:x1]-base[y0:y1,x0:x1]))) if x1>x0 and y1>y0 else 0
                check(visible and local>.02,'actual focal point lies in flat FOV90 and its local pixels contain VFX',tick=tick,focus=name,offsetRadius=offset,ndc=ndc.tolist(),localMaximumVfxDifference=local)
    check(renderer.ctx.error=='GL_NO_ERROR','new material and post passes leave no GL error')
    result={'passed':True,'checks':observations,'shaderHashes':renderer.shader_hashes,'directImageInspection':False,'artApproved':False,
            'boundary':'Numerical tests of production GLSL against proxy terrain. Not Minecraft/subjective art/third-party shader validation.'}
    (OUT/('cinematic-phase-post-checks.json' if skip_material else 'cinematic-gpu-checks.json')).write_text(json.dumps(result,indent=2))
    print('PASS cinematic GPU checks',len(observations),flush=True)


if __name__=='__main__':
    import argparse
    parser=argparse.ArgumentParser();parser.add_argument('--skip-material',action='store_true')
    args=parser.parse_args();run(args.skip_material)
