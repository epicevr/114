"""Numeric framebuffer coverage only; never displays or opens a captured image."""
import json
import numpy as np
from preview_gpu import Renderer, frames, OUT

renderer=Renderer(640,360)
results=[]
for quality in ('standard','low'):
    # Only retain the requested frames, not duplicate the full animation in memory.
    for frame in frames(quality):
        if frame['age'] not in (160,240,300):
            continue
        blank=dict(frame,meshes=[np.empty((0,9),dtype='f4')]*3)
        values=[]
        for yaw in range(0,360,15):
            before=np.asarray(renderer.render(blank,yaw=yaw),dtype='f4')
            after=np.asarray(renderer.render(frame,yaw=yaw),dtype='f4')
            difference=np.max(np.abs(after-before),axis=2)
            # Same night sky and terrain; only actual production VFX meshes differ.
            covered=float(np.mean(difference>4))
            assert covered>.08,(quality,frame['age'],yaw,covered)
            assert renderer.ctx.error=='GL_NO_ERROR'
            values.append({'yaw':yaw,'fractionChangedOver4':covered})
        results.append({'quality':quality,'tick':frame['age'],'sectors':values,
                        'minimumFraction':min(x['fractionChangedOver4'] for x in values)})
        print(quality,frame['age'],'minimum framebuffer coverage',results[-1]['minimumFraction'],flush=True)
report={'passed':True,'gpu':renderer.ctx.info['GL_RENDERER'],'resolution':[640,360],
        'angularViews':144,'results':results,'directImageInspection':False,
        'boundary':'Numerical presence over unchanged proxy terrain/night background; does not judge aesthetics or native terrain.'}
(OUT/'gpu-coverage.json').write_text(json.dumps(report,indent=2))
