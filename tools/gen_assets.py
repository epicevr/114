# -*- coding: utf-8 -*-
import json, os, ssl, sys, urllib.request
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PAINT = os.path.join(ROOT, "tools", "paintings")
RES = os.path.join(ROOT, "resources")
ctx = ssl.create_default_context(); ctx.check_hostname = False; ctx.verify_mode = ssl.CERT_NONE
UA = {"User-Agent": "VanGoghDLC/0.1 (asset pipeline)"}

WORKS = {
    436535: "wheatfield_cypresses",
    437980: "cypresses",
    436524: "sunflowers",
    436528: "irises",
    436530: "oleanders",
    436534: "roses",
    436533: "shoes",
    436532: "self_straw_hat",
    849056: "dr_gachet",
    437998: "olive_trees",
    336318: "street_saintes",
    436527: "flowering_orchard",
    437984: "la_berceuse",
    336327: "corridor_asylum",
    849055: "burning_weeds",
    436536: "women_olives",
    335536: "zouave",
    436526: "first_steps",
    436529: "arlesienne",
    335538: "nursery_schenkweg",
}

def http_json(url):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=60, context=ctx) as r:
        return json.load(r)

def download():
    os.makedirs(PAINT, exist_ok=True)
    for oid, name in WORKS.items():
        out = os.path.join(PAINT, name + ".jpg")
        if os.path.exists(out) and os.path.getsize(out) > 2000:
            print("skip", name); continue
        try:
            o = http_json(f"https://collectionapi.metmuseum.org/public/collection/v1/objects/{oid}")
            url = o.get("primaryImageSmall") or o.get("primaryImage")
            if not o.get("isPublicDomain") or not url:
                print("!! not usable", name, o.get("isPublicDomain"), url); continue
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=60, context=ctx) as r, open(out, "wb") as f:
                f.write(r.read())
            print("ok", name, os.path.getsize(out))
        except Exception as e:
            print("fail", name, e)

def crop_square(im, size, cx=0.5, cy=0.5, zoom=0.72):
    w, h = im.size
    side = int(min(w, h) * zoom)
    side = max(8, side)
    x = int(w * cx - side / 2); y = int(h * cy - side / 2)
    x = max(0, min(w - side, x)); y = max(0, min(h - side, y))
    box = (x, y, x + side, y + side)
    return im.crop(box).resize((size, size), Image.LANCZOS)

def edge_ink(im, color=(30, 24, 18), alpha=70):
    """给图标压一圈暗色内描边，贴近本体图标风格。"""
    from PIL import ImageDraw
    d = ImageDraw.Draw(im, "RGBA")
    w = im.size[0]
    for i in range(max(1, w // 32)):
        d.rectangle([i, i, w - 1 - i, w - 1 - i], outline=color + (alpha,))
    return im

ICONS = []  # (kind, out_path, work, cx, cy, zoom)
def icon(kind, sub, name, work, cx=0.5, cy=0.5, zoom=0.72):
    ICONS.append((kind, sub, name, work, cx, cy, zoom))

# 职业 / 技能
icon("prof", "", "vangogh_profession", "cypresses", 0.45, 0.35, 0.78)
icon("prof", "", "vangogh_skill", "wheatfield_cypresses", 0.5, 0.45, 0.7)
# 天赋
for name, work, cx, cy, z in [
    ("starry_river", "corridor_asylum", 0.5, 0.4, 0.75),
    ("sunflower", "sunflowers", 0.5, 0.5, 0.8),
    ("self_portrait", "self_straw_hat", 0.5, 0.35, 0.6),
    ("crows", "burning_weeds", 0.45, 0.55, 0.8),
    ("bedroom", "street_saintes", 0.5, 0.45, 0.75),
    ("absinthe", "oleanders", 0.5, 0.45, 0.75),
    ("irises", "irises", 0.5, 0.55, 0.8),
    ("cypress", "cypresses", 0.6, 0.4, 0.65),
    ("rhone", "olive_trees", 0.5, 0.4, 0.8),
    ("cafe", "la_berceuse", 0.45, 0.4, 0.7),
]:
    icon("talent", "", "vangogh_" + name, work, cx, cy, z)
# buff
for name, work, cx, cy in [
    ("paint_mark", "sunflowers", 0.55, 0.45),
    ("galaxy", "corridor_asylum", 0.5, 0.5),
    ("self_portrait_eff", "self_straw_hat", 0.45, 0.4),
    ("time_stall", "cypresses", 0.5, 0.5),
    ("warmth", "la_berceuse", 0.55, 0.45),
]:
    icon("buff", "", name, work, cx, cy, 0.55)
# items
for name, work, cx, cy in [
    ("pigment_tube", "sunflowers", 0.4, 0.6),
    ("spare_canvas", "roses", 0.5, 0.5),
    ("palette_knife", "shoes", 0.5, 0.5),
    ("absinthe_item", "oleanders", 0.6, 0.4),
    ("sketchbook", "nursery_schenkweg", 0.5, 0.5),
]:
    icon("item", "", name, work, cx, cy, 0.6)
# treasures
for name, work, cx, cy in [
    ("starry_night", "corridor_asylum", 0.45, 0.55),
    ("sunflowers", "sunflowers", 0.45, 0.55),
    ("starry_river", "olive_trees", 0.6, 0.5),
    ("wheatfield_crows", "burning_weeds", 0.55, 0.45),
    ("arles_bedroom", "la_berceuse", 0.4, 0.5),
    ("cafe_terrace", "women_olives", 0.5, 0.5),
    ("irises", "irises", 0.4, 0.45),
    ("dr_gachet", "dr_gachet", 0.5, 0.4),
    ("auvers_church", "first_steps", 0.5, 0.5),
    ("self_portrait", "self_straw_hat", 0.55, 0.45),
    ("wheatfield_cypress", "wheatfield_cypresses", 0.55, 0.5),
]:
    icon("treasure", "", name, work, cx, cy, 0.7)

def render():
    cache = {}
    for kind, sub, name, work, cx, cy, zoom in ICONS:
        path = os.path.join(PAINT, work + ".jpg")
        if not os.path.exists(path):
            print("missing painting", work); continue
        if work not in cache:
            cache[work] = Image.open(path).convert("RGB")
        size = 64 if kind in ("prof", "talent") else 32
        im = crop_square(cache[work], size, cx, cy, zoom)
        if kind in ("prof", "talent"):
            im = edge_ink(im)
        if kind == "prof":
            out = os.path.join(RES, "assets/immortal/textures/gui/profession/icons", name + ".png")
        elif kind == "talent":
            out = os.path.join(RES, "assets/immortal/textures/gui/profession/icons", name + ".png")
        elif kind == "buff":
            out = os.path.join(RES, "assets/vangogh/textures/mob_effect", (name.replace("_eff", "") if name.endswith("_eff") else name) + ".png")
        elif kind == "item":
            out = os.path.join(RES, "assets/vangogh/textures/item", name + ".png")
        else:
            out = os.path.join(RES, "assets/vangogh/textures/item", "treasure_" + name + ".png")
        os.makedirs(os.path.dirname(out), exist_ok=True)
        im.save(out)
    print("icons:", len(ICONS))

if __name__ == "__main__":
    if "render" in sys.argv:
        render()
    else:
        download()
        render()
