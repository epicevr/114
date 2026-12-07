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
    if key == "starry_river":          # 罗纳河上的星夜：月亮 + 河面反光
        c = painted_bg(S, (0, 0), 0.5)
        band = cell(0, 0)
        bw = S
        bh = max(6, int(S * 0.30))
        band = band.resize((bw, bh), Image.LANCZOS)
        c.alpha_composite(band, (0, S - bh))
        paste(c, cell(0, 1), 0.5, 0.40, 0.62)
    elif key == "rhone":               # 星空下的罗纳河：星 + 河面
        c = painted_bg(S, (0, 0), 0.45)
        band = cell(0, 0).resize((S, max(6, int(S * 0.28))), Image.LANCZOS)
        c.alpha_composite(band, (0, S - band.size[1]))
        paste(c, cell(1, 1), 0.5, 0.42, 0.60)
    elif key == "sunflower":
        c = painted_bg(S, (0, 0), 0.42)
        paste(c, cell(2, 2), 0.5, 0.52, 0.88)
    elif key == "cypress":
        c = painted_bg(S, (0, 0), 0.40)
        paste(c, cell(0, 2), 0.5, 0.52, 0.94)
    elif key == "crows":               # 麦田群鸦：乌鸦 + 麦浪
        c = painted_bg(S, (3, 1), 0.42, tint=(46, 26, 10))
        gold = cell(3, 1).resize((S, max(8, int(S * 0.36))), Image.LANCZOS)
        c.alpha_composite(gold, (0, S - gold.size[1]))
        paste(c, cell(1, 2), 0.5, 0.40, 0.62)
    elif key == "cafe":                # 夜间露天咖啡座：亮灯的房子
        c = painted_bg(S, (0, 0), 0.35, tint=(20, 16, 40))
        paste(c, cell(1, 3), 0.5, 0.54, 0.80)
    elif key == "bedroom":             # 阿尔勒的卧室：用油彩拼一张床 + 夜窗
        c = painted_bg(S, (3, 1), 0.30, tint=(52, 34, 18))
        blue = cell(2, 1).convert("RGB").resize((S, S), Image.LANCZOS)
        wood = cell(3, 1).convert("RGB").resize((S, S), Image.LANCZOS)

        def fill(mask, tex, alpha=255):
            m = Image.new("L", (S, S), 0)
            m.paste(mask, (0, 0))
            t = tex.convert("RGBA").copy()
            t.putalpha(m.point(lambda v: v * alpha // 255))
            c.alpha_composite(t)

        mk = Image.new("L", (S, S), 0)
        d = ImageDraw.Draw(mk)
        d.rectangle([12, 16, 14, 50], fill=255)          # 床头板
        d.rectangle([12, 44, 52, 48], fill=255)          # 床沿
        d.rectangle([14, 48, 17, 57], fill=255)          # 床腿
        d.rectangle([47, 48, 50, 57], fill=255)
        fill(mk, wood)

        mk = Image.new("L", (S, S), 0)
        d = ImageDraw.Draw(mk)
        d.rectangle([15, 28, 52, 45], fill=255)          # 被子
        fill(mk, blue)

        d = ImageDraw.Draw(c)
        d.rounded_rectangle([18, 22, 32, 29], radius=3, fill=(246, 240, 218, 255))   # 枕头
        d.rounded_rectangle([34, 22, 46, 29], radius=3, fill=(236, 228, 202, 255))
        # 夜窗
        d.rectangle([45, 10, 58, 24], fill=(30, 46, 96, 255))
        d.rectangle([48, 13, 51, 16], fill=(250, 226, 130, 255))
        d.rectangle([54, 18, 56, 20], fill=(250, 226, 130, 255))
        d.rectangle([44, 9, 59, 10], fill=(96, 74, 44, 255))
        d.rectangle([44, 24, 59, 25], fill=(96, 74, 44, 255))
    elif key == "irises":              # 鸢尾花：真正的《鸢尾花》
        c = photo("irises", 0.58, 0.55, 0.72)
        c = ImageEnhance.Color(c).enhance(1.05)
    elif key == "self_portrait":       # 自画像
        c = photo("self_straw_hat", 0.5, 0.30, 0.66)
    elif key == "absinthe":            # 苦艾酒：绿色酒杯（杯身用油彩填充，杯脚/糖块单独画）
        c = painted_bg(S, (0, 0), 0.30, tint=(14, 18, 26))
        tbl = Image.new("RGBA", (S, 7), (78, 52, 30, 235))
        c.alpha_composite(tbl, (0, S - 9))

        # 1) 杯身剪影 → 用绿色油彩填充
        bowl_mask = Image.new("L", (S, S), 0)
        dm = ImageDraw.Draw(bowl_mask)
        dm.polygon([(22, 12), (42, 12), (38, 30), (26, 30)], fill=255)
        tex = cell(3, 1).convert("RGB").resize((S, S), Image.LANCZOS)
        tex = ImageEnhance.Color(tex).enhance(0.8)
        green = Image.new("RGB", (S, S), (96, 150, 62))
        tex = Image.blend(tex, green, 0.45).convert("RGBA")
        tex.putalpha(bowl_mask)
        c.alpha_composite(tex)

        # 2) 杯口高光、杯脚、底座、糖块、勺子（清晰的浅色，保证 64px 下认得出）
        d = ImageDraw.Draw(c)
        d.ellipse([21, 10, 43, 15], fill=(246, 242, 222, 255))       # 杯口
        d.rectangle([30, 30, 33, 40], fill=(240, 234, 210, 255))     # 杯脚
        d.ellipse([24, 38, 40, 44], fill=(238, 230, 204, 255))       # 底座
        d.rectangle([36, 8, 44, 15], fill=(250, 248, 238, 255))      # 糖块
        d.line([(24, 10), (46, 8)], fill=(214, 204, 176, 255), width=2)   # 勺子
        d.line([(24, 12), (26, 29)], fill=(255, 255, 255, 70), width=1)   # 杯身高光
    elif key == "profession":          # 星夜画师：调色笔触
        c = painted_bg(S, (2, 0), 0.62)
        paste(c, cell(0, 0), 0.5, 0.30, 0.34, 1.0, 0.85)
        paste(c, cell(3, 1), 0.5, 0.72, 0.34, 0.9, 0.95)
    elif key == "skill":               # 星夜降临：月亮
        c = painted_bg(S, (0, 0), 0.38)
        paste(c, cell(0, 1), 0.5, 0.48, 0.84)
    else:
        c = painted_bg(S, (0, 0), 0.5)
    return edge_ink(c.convert("RGBA"))


def buff(key):
    S = 32
    if key == "paint_mark":            # 色斑：一坨厚涂
        c = painted_bg(S, (0, 0), 0.34, tint=(28, 22, 10))
        paste(c, cell(3, 1), 0.5, 0.52, 0.92, 0.98)
    elif key == "galaxy":              # 星河：星
        c = painted_bg(S, (0, 0), 0.30)
        paste(c, cell(1, 1), 0.5, 0.5, 0.92)
    elif key == "self_portrait":
        c = photo("self_straw_hat", 0.5, 0.28, 0.62).resize((S, S), Image.LANCZOS)
    elif key == "time_stall":          # 时滞：残月
        c = painted_bg(S, (0, 0), 0.26)
        paste(c, cell(0, 1), 0.5, 0.5, 0.94)
    elif key == "warmth":              # 暖意：亮灯的窗
        c = painted_bg(S, (1, 3), 0.55, tint=(40, 24, 8))
        paste(c, cell(1, 3), 0.5, 0.52, 0.92)
    else:
        c = painted_bg(S, (0, 0), 0.4)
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
    print("icons written:", len(TALENTS) + 2, "talents +", len(BUFFS), "buffs")


if __name__ == "__main__":
    main()
