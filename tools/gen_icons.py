# -*- coding: utf-8 -*-
"""
生成「与名字相符」的天赋图标（64×64）与 buff 图标（32×32）。

素材：
  - assets/vangogh/textures/vfx/oil_atlas.png —— 手绘梵高风母题（月亮/星/柏树/乌鸦/向日葵/教堂/村庄/笔触带），带 alpha
  - tools/paintings/*.jpg —— 大都会公有领域画作（自画像、室内等没有母题的场合）

运行： python tools/gen_icons.py
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ATLAS = os.path.join(ROOT, "src/main/resources/assets/vangogh/textures/vfx/oil_atlas.png")
PAINT = os.path.join(ROOT, "tools", "paintings")
RES_TALENT = os.path.join(ROOT, "src/main/resources/assets/immortal/textures/gui/profession/icons")
RES_BUFF = os.path.join(ROOT, "src/main/resources/assets/vangogh/textures/mob_effect")

_atlas = Image.open(ATLAS).convert("RGBA")


def cell(col, row):
    """取 4×4 网格里的一个母题，并按 alpha 裁掉空白。"""
    c = _atlas.crop((col * 512, row * 512, (col + 1) * 512, (row + 1) * 512))
    bb = c.split()[-1].getbbox()
    return c.crop(bb) if bb else c


def painted_bg(size, cell_xy=(0, 0), dark=0.55, tint=(18, 26, 56)):
    """用笔触带做底，压暗 + 冷色偏移，得到「画布」质感。返回 RGBA。"""
    band = cell(*cell_xy).convert("RGB").resize((size, size), Image.LANCZOS)
    band = ImageEnhance.Brightness(band).enhance(dark)
    band = ImageEnhance.Color(band).enhance(0.9)
    tint_img = Image.new("RGB", (size, size), tint)
    out = Image.blend(band, tint_img, 0.28)
    # 四角压暗
    vig = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(vig)
    d.ellipse([-size * 0.25, -size * 0.25, size * 1.25, size * 1.25], fill=255)
    vig = vig.filter(ImageFilter.GaussianBlur(size * 0.12))
    dark_layer = Image.new("RGB", (size, size), (8, 10, 22))
    return Image.composite(out, dark_layer, vig).convert("RGBA")


def paste(canvas, motif, cx, cy, h_ratio=0.86, max_w_ratio=0.94, opacity=1.0, shadow=True):
    w, h = motif.size
    scale = min(canvas.size[0] * h_ratio / h, canvas.size[0] * max_w_ratio / w)
    nw, nh = max(1, int(w * scale)), max(1, int(h * scale))
    m = motif.resize((nw, nh), Image.LANCZOS)
    if opacity < 1.0:
        a = m.split()[-1].point(lambda v: int(v * opacity))
        m.putalpha(a)
    x = int(canvas.size[0] * cx - nw / 2)
    y = int(canvas.size[1] * cy - nh / 2)
    if shadow:
        sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        sh.paste((10, 8, 4, 120), (x + max(1, nw // 40), y + max(1, nh // 40)), m)
        sh = sh.filter(ImageFilter.GaussianBlur(max(1, canvas.size[0] / 64)))
        canvas.alpha_composite(sh)
    canvas.alpha_composite(m, (x, y))
    return canvas


def photo(name, cx=0.5, cy=0.5, zoom=0.8):
    """从画作里方形裁切（zoom 越小=拉得越近）。"""
    im = Image.open(os.path.join(PAINT, name + ".jpg")).convert("RGB")
    w, h = im.size
    side = int(min(w, h) * zoom)
    x = max(0, min(w - side, int(w * cx - side / 2)))
    y = max(0, min(h - side, int(h * cy - side / 2)))
    return im.crop((x, y, x + side, y + side)).convert("RGBA")


def edge_ink(im, color=(28, 22, 16), alpha=90, width=None):
    d = ImageDraw.Draw(im, "RGBA")
    w = im.size[0]
    n = width or max(1, w // 32)
    for i in range(n):
        d.rectangle([i, i, w - 1 - i, w - 1 - i], outline=color + (alpha,))
    return im


# ----------------------------------------------------------------- 配方
def talent(key):
    S = 64
    # 天赋图标：全部用真实梵高画作裁切（通用天赋 + 职业/技能）
    PHOTO_MAP = {
        "starry_river":   ("starry_rhone",       0.50, 0.33, 0.74),   # 罗纳河上的星夜（星空）
        "rhone":          ("starry_rhone",       0.52, 0.76, 0.58),   # 星空下的罗纳河（河面）
        "sunflower":      ("sunflowers",         0.50, 0.50, 0.74),   # 向日葵
        "self_portrait":  ("self_portrait_1889", 0.50, 0.36, 0.95),   # 自画像 1889
        "crows":          ("wheatfield_crows",   0.50, 0.40, 0.74),   # 麦田群鸦
        "bedroom":        ("the_bedroom",        0.60, 0.55, 0.66),   # 阿尔勒的卧室
        "absinthe":       ("still_absinthe",     0.56, 0.58, 0.60),   # 有苦艾酒的咖啡桌
        "irises":         ("irises",             0.58, 0.55, 0.70),   # 鸢尾花
        "cypress":        ("cypresses",          0.46, 0.50, 0.66),   # 柏树
        "cafe":           ("cafe_night",         0.52, 0.44, 0.74),   # 夜间露天咖啡座
        "skill":          ("moon", 0.0, 0.0, 0.0),   # 主动技能：天空中的月亮
    }
    if key == "skill":              # 主动技能：天空中的月亮（atlas 母题）
        c = painted_bg(S, (0, 0), 0.38)
        paste(c, cell(0, 1), 0.5, 0.48, 0.86)
        return edge_ink(c.convert("RGBA"))

    if key in PHOTO_MAP:
        work, cx, cy, z = PHOTO_MAP[key]
        c = photo(work, cx, cy, z).filter(ImageFilter.SMOOTH)
        c = ImageEnhance.Color(c).enhance(1.06)
        c = ImageEnhance.Contrast(c).enhance(1.04)
        c = c.resize((S, S), Image.LANCZOS)      # 图标必须是 64×64
        return edge_ink(c.convert("RGBA"))

    if key == "profession":          # 星夜画师：调色笔触（画师意象）
        c = painted_bg(S, (2, 0), 0.62)
        paste(c, cell(0, 0), 0.5, 0.30, 0.34, 1.0, 0.85)
        paste(c, cell(3, 1), 0.5, 0.72, 0.34, 0.9, 0.95)
    else:
        c = painted_bg(S, (0, 0), 0.5)
    return edge_ink(c.convert("RGBA"))


def buff(key):
    S = 32
    if key == "paint_mark":            # 色斑：一坨厚涂
        c = painted_bg(S, (0, 0), 0.34, tint=(28, 22, 10))
        paste(c, cell(3, 1), 0.5, 0.52, 0.92, 0.98)
    elif key == "galaxy":              # 星河：罗纳河上的星夜（星空部分）
        c = photo("starry_rhone", 0.52, 0.26, 0.42).resize((S, S), Image.LANCZOS)
        c = ImageEnhance.Brightness(c).enhance(1.06)
    elif key == "self_portrait":       # 自画像 1889
        c = photo("self_portrait_1889", 0.50, 0.36, 0.95).resize((S, S), Image.LANCZOS)
    elif key == "time_stall":          # 时滞：残月
        c = painted_bg(S, (0, 0), 0.26)
        paste(c, cell(0, 1), 0.5, 0.5, 0.94)
    elif key == "warmth":              # 暖意：向日葵（暖黄）
        c = photo("sunflowers", 0.50, 0.50, 0.70).resize((S, S), Image.LANCZOS)
        c = ImageEnhance.Color(c).enhance(1.15)
    else:
        c = painted_bg(S, (0, 0), 0.4)
    return c.convert("RGB") if c.mode != "RGB" else c


def debuff_icon():
    S = 32
    c = painted_bg(S, (0, 0), 0.34, tint=(20, 16, 40))
    paste(c, cell(2, 1), 0.5, 0.5, 0.92, 0.98)
    return c.convert("RGB")


TALENTS = ["starry_river", "sunflower", "self_portrait", "crows", "bedroom",
           "absinthe", "irises", "cypress", "rhone", "cafe"]
BUFFS = ["paint_mark", "galaxy", "self_portrait", "time_stall", "warmth"]


def main():
    os.makedirs(RES_TALENT, exist_ok=True)
    os.makedirs(RES_BUFF, exist_ok=True)
    for k in TALENTS:
        talent(k).convert("RGB").save(os.path.join(RES_TALENT, "vangogh_" + k + ".png"))
    talent("profession").convert("RGB").save(os.path.join(RES_TALENT, "vangogh_profession.png"))
    talent("skill").convert("RGB").save(os.path.join(RES_TALENT, "vangogh_skill.png"))
    for k in BUFFS:
        buff(k).save(os.path.join(RES_BUFF, k + ".png"))
    debuff_icon().save(os.path.join(RES_BUFF, "smear.png"))
    print("icons written:", len(TALENTS) + 2, "talents +", len(BUFFS), "buffs")


if __name__ == "__main__":
    main()
