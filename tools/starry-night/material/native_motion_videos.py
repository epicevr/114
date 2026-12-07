"""Encode actual native movement captures, retaining tick gaps as held samples."""
from pathlib import Path
import hashlib,json,subprocess,sys
from PIL import Image

ROOT=Path(__file__).resolve().parents[3];OUT=ROOT/'out/starry-material-fix'
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
import imageio_ffmpeg

def main():
    result=json.loads((OUT/'native/run-result.json').read_text('utf-8'))
    assert result['passed'] and result['restored'] and result['probe']['materialMotionPassed']
    records=[]
    for stage,label in [(1,'blue-standard'),(4,'yellow-low')]:
        paths=sorted((OUT/'native/motion').glob(f'motion-stage{stage}-t*.png'))
        assert len(paths)>=10, (label,len(paths))
        ticks=[int(p.stem.split('-t')[-1]) for p in paths]
        gaps=[b-a for a,b in zip(ticks,ticks[1:])]
        lines=['ffconcat version 1.0']
        for n,p in enumerate(paths):
            assert "'" not in str(p)
            lines += ["file '"+p.as_posix()+"'",'duration '+str((gaps[n] if n<len(gaps) else 1)/20)]
        lines.append("file '"+paths[-1].as_posix()+"'")
        concat=OUT/'visual'/('native-motion-'+label+'.ffconcat');concat.write_text('\n'.join(lines)+'\n','utf-8')
        video=OUT/'visual'/('minecraft-motion-'+label+'.mp4')
        with (OUT/'visual'/('native-motion-'+label+'.log')).open('wb') as log:
            subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-f','concat','-safe','0','-i',str(concat),
                '-r','20','-an','-c:v','libx264','-crf','17','-pix_fmt','yuv420p','-movflags','+faststart',str(video)],
                check=True,stdout=subprocess.DEVNULL,stderr=log)
        records.append({'file':video.name,'captures':len(paths),'startTick':ticks[0],'endTick':ticks[-1],
            'maxGapTicks':max(gaps),'meanGapTicks':sum(gaps)/len(gaps),
            'capturedTicks':ticks,'encodedFps':20,'syntheticIntermediateMotion':False,
            'missingSamplesHeld':True,'sha256':hashlib.sha256(video.read_bytes()).hexdigest()})
    record={'source':'Minecraft framebuffer; async PNG writing; no interpolation',
        'runResultSha256':hashlib.sha256((OUT/'native/run-result.json').read_bytes()).hexdigest(),'videos':records}
    (OUT/'native-motion-videos.json').write_text(json.dumps(record,indent=2),'utf-8')
    print(json.dumps(record,indent=2))

if __name__=='__main__':main()
