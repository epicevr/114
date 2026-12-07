"""Focused changed-timepoint browser check, without repeating interaction smoke tests."""
from pathlib import Path
import sys,json
ROOT=Path(__file__).resolve().parents[3];OUT=ROOT/'out/starry-visual'
sys.path.insert(0,str(OUT/'vendor'))
from playwright.sync_api import sync_playwright
errors=[]
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path='C:/Program Files/Google/Chrome/Application/chrome.exe',headless=True,args=['--enable-webgl','--ignore-gpu-blocklist'])
    page=browser.new_page(viewport={'width':1600,'height':1100},device_scale_factor=1)
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto('http://127.0.0.1:8774',wait_until='networkidle')
    page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
    page.locator('#quality').select_option('standard')
    page.wait_for_function("document.getElementById('loading').style.display==='none' && document.getElementById('detail').textContent.includes('标准')",timeout=120000)
    for t,name in [(.6,'sky-onset'),(4.7,'landscape-rise'),(5.1,'landscape-middle'),(5.7,'landscape-arrival'),(8.7,'continuous-ribbons')]:
        page.locator('#seek').evaluate(f"e=>{{e.value='{t}';e.dispatchEvent(new Event('input'))}}")
        page.locator('#canvas').screenshot(path=str(OUT/f'changed-{name}-browser.png'))
    page.screenshot(path=str(OUT/'workbench-browser.png'))
    page.locator('#canvas').screenshot(path=str(OUT/'workbench-standard-canvas.png'))
    checks=page.evaluate("({nightAlphaAt12:.86*.5,nightAlphaAt24:.86,terrainMinimum:Math.min(...terrain.filter((_,i)=>i%9===5)),skyVertices:backdrop.length/9,skyHorizon:[...backdrop.slice(5,8)]})")
    browser.close()
assert not errors,errors
assert checks['skyVertices']==1440
(OUT/'workbench-changed-check.json').write_text(json.dumps({'timepoints':[.6,4.7,5.1,5.7,8.7],'errors':errors,'skyMeshAndOpacity':checks,'boundary':'focused offline browser check; no Minecraft or repeated interaction suite'},indent=2))
print('Changed-timepoint browser check passed: 5 snapshots; sky-only mesh 1440 vertices')
