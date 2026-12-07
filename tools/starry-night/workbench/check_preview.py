"""Browser smoke check for the offline workbench, not Minecraft acceptance."""
from pathlib import Path
import sys,json
ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'out/starry-visual'
sys.path.insert(0,str(OUT/'vendor'))
from playwright.sync_api import sync_playwright
errors=[]
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path='C:/Program Files/Google/Chrome/Application/chrome.exe',headless=True,args=['--enable-webgl','--ignore-gpu-blocklist'])
    page=browser.new_page(viewport={'width':1600,'height':1100},device_scale_factor=1)
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto('http://127.0.0.1:8774',wait_until='networkidle')
    page.wait_for_function("document.getElementById('loading').style.display==='none'",timeout=120000)
    assert page.locator('#phase').inner_text()=='地表扩散'
    page.locator('#play').click();page.wait_for_function("Number(document.getElementById('seek').value)>.7")
    page.locator('#play').click()
    page.locator('#seek').evaluate("e=>{e.value='7.5';e.dispatchEvent(new Event('input'))}")
    assert page.locator('#phase').inner_text()=='收束成画'
    page.screenshot(path=str(OUT/'workbench-browser.png'))
    page.locator('#camera').select_option('east');assert page.locator('#yaw').input_value()=='-75'
    page.locator('#brightness').evaluate("e=>{e.value='1.5';e.dispatchEvent(new Event('input'))}")
    page.locator('#reset').click();assert page.locator('#brightness').input_value()=='1';assert page.locator('#pitch').input_value()=='15'
    page.locator('#quality').select_option('standard')
    page.wait_for_function("document.getElementById('loading').style.display==='none' && document.getElementById('detail').textContent.includes('标准')",timeout=120000)
    page.locator('#seek').evaluate("e=>{e.value='8.7';e.dispatchEvent(new Event('input'))}")
    page.locator('#canvas').screenshot(path=str(OUT/'workbench-standard-canvas.png'))
    page.locator('#stop').click();assert page.locator('#seek').input_value()=='0'
    gpu=page.evaluate("(()=>{const g=document.getElementById('canvas').getContext('webgl2');return {version:g.getParameter(g.VERSION),vendor:g.getParameter(g.VENDOR)}})()")
    browser.close()
assert not errors,errors
(OUT/'workbench-check.json').write_text(json.dumps({'checks':['load low actual binary','play advances','pause','seek 7.5s','camera east','brightness','restore defaults','load full standard binary','seek idle 8.7s','stop/reset','no javascript errors'],'errors':errors,'webgl':gpu,'boundary':'headless Chrome offline workbench; no Minecraft'},indent=2))
print('Workbench browser checks passed:',len(json.loads((OUT/'workbench-check.json').read_text())['checks']))
