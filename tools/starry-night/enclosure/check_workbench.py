"""New dual-state controls and actual WebGL framebuffer checks; never takes screenshots."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
import hashlib,json,sys,threading,os

ROOT=Path(__file__).resolve().parents[3]
OUT=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-enclosure-fix')))
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
from playwright.sync_api import sync_playwright

class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass

def main():
    dest=OUT/'visual/workbench';errors=[];checks=[];samples=[]
    manifest=json.loads((dest/'shader-manifest.json').read_text('utf-8'))
    for name,digest in manifest.items():
        assert hashlib.sha256((dest/name).read_bytes()).hexdigest()==digest
        assert hashlib.sha256((ROOT/'src/main/resources/assets/vangogh/shaders/core'/name).read_bytes()).hexdigest()==digest
    checks.append('copied oil-pigment GLSL byte-identical to current production before WebGL version adaptation')
    server=ThreadingHTTPServer(('127.0.0.1',0),partial(QuietHandler,directory=str(dest)))
    thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
    try:
        with sync_playwright() as p:
            browser=p.chromium.launch(executable_path='C:/Program Files/Google/Chrome/Application/chrome.exe',headless=True,
                                     args=['--enable-webgl','--ignore-gpu-blocklist'])
            page=browser.new_page(viewport={'width':1600,'height':1100})
            page.on('pageerror',lambda e:errors.append(str(e)))
            page.on('console',lambda m:errors.append(m.text) if m.type=='error' else None)
            page.goto(f'http://127.0.0.1:{server.server_port}/',wait_until='networkidle')
            page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
            state=page.evaluate('starryQA.state()')
            assert state['mode']=='blue' and state['quality']=='standard' and state['pitch']==0 and state['yaw']==0
            assert state['eye']==[0,1.62,0] and state['fov']==80 and not state['postBloom'] and not state['sceneRelighting']
            checks.append('default blue/standard/material/eye1.62/pitch0/FOV80 without bloom or scene relighting')
            for mode in ('blue','yellow','river'):
                for quality in ('standard','low'):
                    page.locator('#quality').select_option(quality);page.locator('#mode').select_option(mode)
                    page.wait_for_function('!starryQA.state().loading',timeout=120000)
                    for tick in (12,72,120,160,240,330,340):
                        page.evaluate('(tick)=>starryQA.seek(tick/20)',tick)
                        for fov in ('70','80','90'):
                            page.locator('#fov').select_option(fov)
                            for camera in ('first','offset35','offset65'):
                                page.locator('#camera').select_option(camera)
                                stats=page.evaluate('starryQA.stats()')
                                assert stats['glError']==0,(mode,quality,tick,fov,camera,stats)
                                samples.append({'mode':mode,'quality':quality,'tick':tick,'fov':int(fov),'camera':camera,**stats})
                    checks.append(f'{mode}/{quality}: 7 phases x 3 FOVs x 3 flat/offset cameras GL0')
            page.locator('#mode').select_option('blue');page.wait_for_function('!starryQA.state().loading',timeout=120000)
            page.locator('#camera').select_option('first');page.evaluate('starryQA.seek(12)')
            before=page.evaluate('starryQA.stats()');page.locator('#material').uncheck();after=page.evaluate('starryQA.stats()')
            assert before['hash']!=after['hash'] and after['glError']==0
            checks.append('oil-pigment switch changes actual final framebuffer independently')
            page.locator('#reset').click();page.wait_for_function('!starryQA.state().loading',timeout=120000)
            state=page.evaluate('starryQA.state()')
            assert state['time']==0 and state['mode']=='blue' and state['quality']=='standard' and state['pitch']==0 and state['yaw']==0 and state['fov']==80
            checks.append('restore resets complete camera, time, palette, quality and material defaults')
            page.locator('#stage').select_option('8');assert page.evaluate('starryQA.state().time')==8
            page.locator('#stage').select_option('16.5');assert page.evaluate('starryQA.state().time')==16.5
            checks.append('stage selector reaches hold and layered-exit times')
            page.locator('#stop').click();assert page.evaluate('starryQA.state().time')==0
            page.locator('#play').click();page.wait_for_function('starryQA.state().time>=17 && !starryQA.state().playing',timeout=60000)
            assert page.evaluate('starryQA.stats().glError')==0
            checks.append('continuous default 0..17 second playback reaches automatic stop with GL0')
            page.locator('#play').click();page.wait_for_function('starryQA.state().time>.25',timeout=10000);page.locator('#play').click()
            assert 0<page.evaluate('starryQA.state().time')<17
            checks.append('complete replay restarts then pauses')
            for camera in ('left','rear','right','up'):
                page.locator('#camera').select_option(camera)
                stats=page.evaluate('starryQA.stats()');assert stats['glError']==0
                samples.append({'mode':'blue','camera':camera,**stats})
            page.locator('#orbit').click();assert page.evaluate('starryQA.state().orbit')
            page.wait_for_function('starryQA.state().yaw>-150',timeout=10000)
            page.locator('#reset').click();assert not page.evaluate('starryQA.state().orbit')
            checks.append('four surrounding camera presets and automatic turn/restore work with GL0')
            assert not errors,errors
            browser.close()
    finally:server.shutdown();server.server_close()
    result={'passed':True,'checks':checks,'samples':samples,'errors':errors,'shaderHashes':manifest,'directImageInspection':False,
            'artApproved':False,'boundary':'Headless WebGL2 proxy terrain; no screenshot inspection, Minecraft compatibility or subjective art approval.'}
    (OUT/'workbench-check.json').write_text(json.dumps(result,indent=2),encoding='utf-8')
    print('PASS new Van Gogh workbench',len(checks),'checks;',len(samples),'numeric framebuffer samples; no image inspection')

if __name__=='__main__':main()
