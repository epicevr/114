"""New production-post workbench checks. Reads numeric pixels, never screenshots."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
import hashlib,json,os,sys,threading

ROOT=Path(__file__).resolve().parents[3]
OUT=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-cinematic')))/'visual'
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
from playwright.sync_api import sync_playwright


class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass


def main():
    dest=OUT/'workbench';errors=[];checks=[]
    manifest=json.loads((dest/'shader-manifest.json').read_text('utf-8'))
    for name,digest in manifest.items():
        assert hashlib.sha256((dest/name).read_bytes()).hexdigest()==digest
        assert hashlib.sha256((ROOT/'src/main/resources/assets/vangogh/shaders/core'/name).read_bytes()).hexdigest()==digest
    checks.append('copied WebGL2 GLSL is byte-identical to current production files before version adaptation')
    server=ThreadingHTTPServer(('127.0.0.1',0),partial(QuietHandler,directory=str(dest)))
    thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
    url=f'http://127.0.0.1:{server.server_port}/'
    try:
        with sync_playwright() as p:
            browser=p.chromium.launch(executable_path='C:/Program Files/Google/Chrome/Application/chrome.exe',headless=True,
                args=['--enable-webgl','--ignore-gpu-blocklist'])
            page=browser.new_page(viewport={'width':1600,'height':1100})
            page.on('pageerror',lambda e:errors.append(str(e)))
            page.on('console',lambda m:errors.append(m.text) if m.type=='error' else None)
            page.goto(url,wait_until='networkidle')
            page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
            state=page.evaluate('starryQA.state()')
            assert state['quality']=='standard' and state['pitch']==0 and state['fov']==90 and state['eye']==[0,1.62,0]
            assert state['glow'] and state['bloom'] and state['light'] and state['bloomStrength']==.65 and state['lightStrength']==.7
            assert page.locator('#material').is_checked()
            checks.append('default standard/material/flat FOV90 and independent glow/bloom/light match production .65/.7')
            for quality in ('standard','low'):
                if page.locator('#quality').input_value()!=quality:
                    page.locator('#quality').select_option(quality)
                    page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
                for tick in (40,86,116,155,333):
                    for camera in ('first','offset35','offset65'):
                        page.locator('#camera').select_option(camera)
                        value=page.evaluate('(t)=>{starryQA.seek(t/20);return starryQA.stats()}',tick)
                        assert value['glError']==0,(quality,tick,camera,value)
                    checks.append(f'{quality} stage tick{tick}: flat/offset .35R/.65R GL0')
            page.locator('#reset').click()
            page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
            for control in ('glowEnabled','bloomEnabled','lightEnabled','material'):
                page.evaluate('starryQA.seek(7.75)');before=page.evaluate('starryQA.stats()')
                page.locator('#'+control).uncheck();after=page.evaluate('starryQA.stats()')
                assert before['hash']!=after['hash'] and after['glError']==0,(control,before,after)
                page.locator('#'+control).check()
                checks.append(control+' independently changes actual final framebuffer; GL0')
            page.locator('#glowEnabled').uncheck()
            page.evaluate('starryQA.seek(7.75)');before=page.evaluate('starryQA.stats()')
            page.locator('#bloomEnabled').uncheck();after=page.evaluate('starryQA.stats()')
            assert before['hash']==after['hash'],'With VFX emission off, bloom must not brighten world colour'
            checks.append('emission-off makes bloom-off/on exactly identical; world is excluded from bloom input')
            page.locator('#reset').click();state=page.evaluate('starryQA.state()')
            assert state['time']==0 and state['pitch']==0 and state['yaw']==0 and state['quality']=='standard'
            assert state['glow'] and state['bloom'] and state['light'] and state['bloomStrength']==.65 and state['lightStrength']==.7
            checks.append('restore default resets complete camera, timeline, quality, three effects and strengths')
            page.locator('#play').click()
            page.wait_for_function('starryQA.state().time>=17 && !starryQA.state().playing',timeout=60000)
            assert page.evaluate('starryQA.stats().glError')==0
            checks.append('complete default 0..17s playback reaches automatic stop without JS/GL error')
            page.locator('#play').click();page.wait_for_function('starryQA.state().time>.25',timeout=10000)
            page.locator('#play').click()
            assert 0<page.evaluate('starryQA.state().time')<17
            checks.append('replay restarts and pauses')
            assert not errors,errors
            browser.close()
    finally:server.shutdown();server.server_close()
    result={'passed':True,'checks':checks,'errors':errors,'shaderHashes':manifest,'directImageInspection':False,'artApproved':False,
            'boundary':'Headless WebGL2 with proxy terrain; no screenshot review or Minecraft compatibility claim.'}
    (OUT/'workbench-cinematic-check.json').write_text(json.dumps(result,indent=2))
    print('PASS cinematic workbench',len(checks),'checks; no image inspection')


if __name__=='__main__':main()
