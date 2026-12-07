"""Encode the current verified native run only; preserve actual sample timings."""
from pathlib import Path
import hashlib,json,subprocess,sys,os
ROOT=Path(__file__).resolve().parents[3]
OUT=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-enclosure-fix')))
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
import imageio_ffmpeg
def main():
    run=OUT/'native/run-result.json';result=json.loads(run.read_text('utf-8'))
    assert result['passed'] and result['restored']
    record={'source':'current Minecraft framebuffer captures','silent':True,'interpolated':False,
            'runResultSha256':hashlib.sha256(run.read_bytes()).hexdigest(),'videos':[]}
    for stage,label in [(1,'blue-standard'),(2,'blue-low'),(3,'yellow-standard'),(4,'yellow-low'),(5,'paint-combat')]:
        prefix=f'stage{stage}-t' if stage<5 else 'combat-t'
        paths=sorted((OUT/'native/captures').glob(prefix+'*.png'))
        samples=[(int(p.stem.split('-t')[-1]),p) for p in paths]
        if len(samples)<20:raise RuntimeError('Too few native samples: '+label)
        lines=['ffconcat version 1.0']
        for n,(tick,p) in enumerate(samples):
            if "'" in str(p):raise ValueError('Unsupported quote in capture path')
            delta=(samples[n+1][0]-tick)/20 if n+1<len(samples) else (.2 if stage<5 else .1)
            lines += ["file '"+p.as_posix()+"'",'duration '+str(delta)]
        concat=OUT/'visual'/('native-'+label+'.ffconcat');concat.write_text('\n'.join(lines)+'\n','utf-8')
        video=OUT/'visual'/('minecraft-'+label+'-sampled.mp4')
        with (OUT/'visual'/('native-'+label+'.log')).open('wb') as log:
            subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-f','concat','-safe','0','-i',str(concat),
                '-r','5' if stage<5 else '10','-an','-c:v','libx264','-crf','18','-pix_fmt','yuv420p','-movflags','+faststart',str(video)],
                check=True,stdout=subprocess.DEVNULL,stderr=log)
        frames,seconds=imageio_ffmpeg.count_frames_and_secs(str(video))
        record['videos'].append({'file':video.name,'captures':len(samples),'startTick':samples[0][0],
             'endTick':samples[-1][0],'frames':frames,'seconds':seconds,'sha256':hashlib.sha256(video.read_bytes()).hexdigest()})
    (OUT/'native-videos.json').write_text(json.dumps(record,indent=2),'utf-8')
    print(json.dumps(record,indent=2))
if __name__=='__main__':main()
