"""Measure texture-aware ray coverage and separated paint depths; save real-mesh orbit videos."""
from pathlib import Path
import importlib.util,json,math,sys,subprocess,hashlib
import numpy as np
from PIL import Image
ROOT=Path(__file__).resolve().parents[3];OUT=ROOT/'out/starry-depth';VIS=OUT/'visual'
spec=importlib.util.spec_from_file_location('depth_preview',Path(__file__).with_name('preview.py'));preview=importlib.util.module_from_spec(spec);spec.loader.exec_module(preview)
def load(path,tick=240):
 import struct,gzip
 with (gzip.open(path,'rb') if path.suffix=='.gz' else path.open('rb')) as f:
  f.read(12)
  for n in range(tick+1):
   age,ex,enc,vig,particles,a,b,c=struct.unpack('<ffffIIII',f.read(32));counts=(a,b,c)
   if n<tick:f.seek(sum(counts)*36,1)
   else:return [np.frombuffer(f.read(size*36),dtype='<f4').reshape((-1,9)).copy() for size in counts]
def rays(meshes,atlas,eye):
 v=np.concatenate(meshes).reshape((-1,3,9));a=v[:,0,:3];e1=v[:,1,:3]-a;e2=v[:,2,:3]-a;tv=np.asarray(eye)-a
 qv=np.cross(tv,e1);records=[];H,W=atlas.shape[:2]
 for elevation in (0,12,32,58,82,90):
  for yaw in range(0,360,10):
   ya,el=np.radians([yaw,elevation]);direction=np.array([-math.sin(ya)*math.cos(el),math.sin(el),math.cos(ya)*math.cos(el)])
   pv=np.cross(direction,e2);det=np.einsum('ij,ij->i',e1,pv);safe=np.abs(det)>1e-8;inv=np.divide(1,det,out=np.zeros_like(det),where=safe)
   u=np.einsum('ij,ij->i',tv,pv)*inv;w=(qv@direction)*inv;t=np.einsum('ij,ij->i',e2,qv)*inv
   hit=safe&(u>=-1e-6)&(w>=-1e-6)&(u+w<=1.000001)&(t>.08)
   ids=np.flatnonzero(hit);opacity=0.;bins=set();visible=[]
   if len(ids):
    attrs=v[ids,0,3:]*(1-u[ids,None]-w[ids,None])+v[ids,1,3:]*u[ids,None]+v[ids,2,3:]*w[ids,None]
    uv=np.clip(attrs[:,:2],0,1);xx=np.minimum(W-1,(uv[:,0]*W).astype(int));yy=np.minimum(H-1,(uv[:,1]*H).astype(int))
    al=atlas[yy,xx,3]/255*attrs[:,-1];order=np.argsort(t[ids]);trans=1.
    # Collapse coincident triangle-edge hits, so a shared seam cannot inflate opacity.
    previous=-1.;previousAlpha=-1.
    for at in order:
     distance=float(t[ids[at]]);alpha=float(np.clip(al[at],0,1))
     if abs(distance-previous)<.00005 and abs(alpha-previousAlpha)<.00005:continue
     previous=distance;previousAlpha=alpha;contribution=trans*alpha
     if contribution>.025:
      bins.add(int(distance/(12*.24)));visible.append(distance)
     trans*=1-alpha
    opacity=1-trans
   records.append({'yaw':yaw,'elevation':elevation,'opacity':opacity,'visibleDepthBins':len(bins),'depthSpan':max(visible)-min(visible) if visible else 0})
 return records

def main():
 atlas=np.asarray(Image.open(ROOT/'src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png').convert('RGBA'));report={};all_states={}
 for mode in ('blue','yellow'):
  for quality in ('standard','low'):
   key=mode+'-'+quality;new=load(VIS/(key+'.bin.gz'));old=load(ROOT/'out/starry-repaint/visual'/(key+'.bin'));all_states[key]=new
   report[key]={}
   for offset in (0,.65):
    eye=[offset*12,1.62,offset*12*.21];before=rays(old,atlas,eye);after=rays(new,atlas,eye)
    for sample in after:
     assert sample['opacity']>.52,('uncovered surrounding sky',key,offset,sample)
    mid=[x for x in after if x['elevation'] in (0,12,32,58)];oldmid=[x for x in before if x['elevation'] in (0,12,32,58)]
    result={'beforeMinimumOpacity':min(x['opacity'] for x in before),'afterMinimumOpacity':min(x['opacity'] for x in after),
     'beforeMeanDepthBins':float(np.mean([x['visibleDepthBins'] for x in oldmid])),
     'afterMeanDepthBins':float(np.mean([x['visibleDepthBins'] for x in mid])),
     'beforeMeanDepthSpan':float(np.mean([x['depthSpan'] for x in oldmid])),
     'afterMeanDepthSpan':float(np.mean([x['depthSpan'] for x in mid])),
     'before':before,'after':after}
    assert result['afterMeanDepthBins']>result['beforeMeanDepthBins']+.4,('depth gain absent',key,offset,result['afterMeanDepthBins'],result['beforeMeanDepthBins'])
    report[key][str(offset)]=result
    print(key,'offset',offset,'minimum alpha',round(result['afterMinimumOpacity'],3),'depth bins',round(result['beforeMeanDepthBins'],2),'->',round(result['afterMeanDepthBins'],2),flush=True)
 (OUT/'coverage-check.json').write_text(json.dumps({'passed':True,'method':'actual triangle-ray intersections + texture alpha + front-to-back visibility; 10 degree azimuth, six elevations, two eye offsets','states':report,'imageInspection':False,'artApproval':False},indent=2),'utf-8')
 # Orbit through actual time frames; look up for the second half so the top closure is reviewable.
 import imageio_ffmpeg
 renderer=preview.Renderer();gpu=[]
 for mode in ('blue','yellow'):
  frames=list(preview.frames(mode));target=VIS/(mode+'-360-depth-orbit.mp4')
  with (VIS/(mode+'-orbit-ffmpeg.log')).open('wb') as log:
   proc=subprocess.Popen([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','20','-i','-','-an','-c:v','libx264','-crf','18','-preset','fast','-pix_fmt','yuv420p','-movflags','+faststart',str(target)],stdin=subprocess.PIPE,stderr=log)
   for k in range(320):
    fr=frames[160+k//2];yaw=k*360/160;pitch=0 if k<160 else 75*math.sin((k-160)/159*math.pi/2);eye=(0,1.62,0) if k<160 else (4.2,1.62,.882)
    image=renderer.render(fr,yaw=yaw,pitch=pitch,eye=eye);assert renderer.ctx.error=='GL_NO_ERROR';proc.stdin.write(image.tobytes())
   proc.stdin.close();proc.wait();assert proc.returncode==0
  gpu.append({'mode':mode,'file':target.name,'frames':320,'seconds':16,'sha256':hashlib.sha256(target.read_bytes()).hexdigest()});print('Rendered full orbit',mode,flush=True)
 (OUT/'orbit-check.json').write_text(json.dumps({'passed':True,'videos':gpu,'directImageInspection':False,'description':'moving real time 8..15.95s; first full turn at eye1.62 pitch0, second full turn offset0.35R and pitch0..75'},indent=2),'utf-8')
if __name__=='__main__':main()
