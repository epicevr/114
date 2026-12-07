"""Smoke-check the new full-duration workbench through the existing local service."""
from pathlib import Path
import json,sys,os
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'out/starry-visual/vendor'))
from playwright.sync_api import sync_playwright
errors=[];checks=[]
url=os.environ.get('STARRY_WORKBENCH_URL','http://127.0.0.1:8774/overhaul/')
out=Path(os.environ.get('STARRY_ART_OUTPUT',str(ROOT/'out/starry-overhaul')))
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path='C:/Program Files/Google/Chrome/Application/chrome.exe',headless=True,args=['--enable-webgl'])
    page=browser.new_page()
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto(url,wait_until='networkidle')
    page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
    if page.locator('#material').count():
        assert page.locator('#quality').input_value()=='standard'
        assert page.locator('#material').is_checked()
        checks.append('production standard quality and material enabled by default')
    for quality in ('low','standard'):
        if page.locator('#quality').input_value()!=quality:
            page.locator('#quality').select_option(quality)
            page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
        for time,phase in ((8,'静谧星夜'),(15.5,'静谧星夜'),(16.5,'退场余辉'),(17,'退场余辉')):
            page.locator('#seek').evaluate('(e,t)=>{e.value=t;e.dispatchEvent(new Event("input"))}',str(time))
            assert page.locator('#phase').inner_text()==phase
            for yaw in (-180,-90,0,90,180):
                page.locator('#yaw').evaluate('(e,y)=>{e.value=y;e.dispatchEvent(new Event("input"))}',str(yaw))
                assert page.evaluate('gl.getError()')==0
            checks.append(f'{quality} seek {time}s all cardinal views GL0')
    if page.locator('#pigment').count():
        for control in ('pigment','glow'):
            page.locator('#seek').evaluate('(e)=>{e.value=10;e.dispatchEvent(new Event("input"))}')
            before=page.locator('#canvas').evaluate('(e)=>e.toDataURL()')
            page.locator('#'+control).evaluate('(e)=>{e.value=0;e.dispatchEvent(new Event("input"))}')
            after=page.locator('#canvas').evaluate('(e)=>e.toDataURL()')
            assert before!=after,control+' must change drawn pixels'
            assert page.evaluate('gl.getError()')==0
            page.locator('#reset').click()
            assert page.locator('#'+control).input_value()=='1'
            checks.append(control+' toggles actual framebuffer and resets')
    if page.locator('#material').count():
        page.locator('#seek').evaluate('(e)=>{e.value=10;e.dispatchEvent(new Event("input"))}')
        before=page.locator('#canvas').evaluate('(e)=>e.toDataURL()')
        page.locator('#material').uncheck()
        after=page.locator('#canvas').evaluate('(e)=>e.toDataURL()')
        assert before!=after,'Material shader must actually change framebuffer'
        assert page.evaluate('gl.getError()')==0
        page.locator('#reset').click()
        assert page.locator('#material').is_checked() and page.locator('#quality').input_value()=='standard'
        checks.append('same production pigment shader changes framebuffer; reset restores standard/material')
    page.locator('#reset').click();assert page.locator('#seek').input_value()=='0'
    page.locator('#play').click();page.wait_for_function("Number(document.getElementById('seek').value)>.5")
    page.locator('#play').click();checks+=['reset','play/pause']
    browser.close()
assert not errors,errors
(out/'visual/workbench-check.json').write_text(json.dumps({'passed':True,'checks':checks,'errors':errors,'url':url,'directImageInspection':False},indent=2))
print('PASS workbench',len(checks),'checks, no JS or GL errors')
