# -*- coding: utf-8 -*-
"""把天赋/buff 图标拼成一张对照图，输出到 docs/images/icons.png。"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TAL = os.path.join(ROOT, "src/main/resources/assets/immortal/textures/gui/profession/icons")
BUF = os.path.join(ROOT, "src/main/resources/assets/vangogh/textures/mob_effect")

TALENTS = [
    ("vangogh_profession", "职业"), ("vangogh_skill", "技能"),
    ("vangogh_starry_river", "罗纳河上的星夜"), ("vangogh_rhone", "星空下的罗纳河"),
    ("vangogh_sunflower", "向日葵"), ("vangogh_cypress", "柏树"),
    ("vangogh_crows", "麦田群鸦"), ("vangogh_cafe", "夜间露天咖啡座"),
    ("vangogh_bedroom", "阿尔勒的卧室"), ("vangogh_self_portrait", "自画像·1889"),
    ("vangogh_absinthe", "苦艾酒"), ("vangogh_irises", "鸢尾花"),
]
BUFFS = [("paint_mark", "色斑"), ("galaxy", "星河"), ("self_portrait", "自画像"),
         ("time_stall", "时滞"), ("warmth", "暖意")]


def main():
    cell, pad, lab = 96, 8, 14
    cols = 6
    rows = (len(TALENTS) + cols - 1) // cols
    W = cols * (cell + pad) + pad
    H = 20 + rows * (cell + pad + lab) + 20 + cell + lab + pad
    img = Image.new("RGB", (W, H), (26, 26, 30))
    d = ImageDraw.Draw(img)
    y = 8
    for i, (n, _) in enumerate(TALENTS):
        p = os.path.join(TAL, n + ".png")
        im = Image.open(p).convert("RGB").resize((cell, cell), Image.LANCZOS)
        x = pad + (i % cols) * (cell + pad)
        yy = y + (i // cols) * (cell + pad + lab)
        img.paste(im, (x, yy))
        d.rectangle([x - 1, yy - 1, x + cell, yy + cell], outline=(64, 64, 74))
        d.text((x, yy + cell + 1), str(i + 1), fill=(190, 190, 190))
    y2 = y + rows * (cell + pad + lab) + 12
    for i, (n, _) in enumerate(BUFFS):
        p = os.path.join(BUF, n + ".png")
        im = Image.open(p).convert("RGB").resize((cell, cell), Image.NEAREST)
        x = pad + i * (cell + pad)
        img.paste(im, (x, y2))
        d.rectangle([x - 1, y2 - 1, x + cell, y2 + cell], outline=(64, 64, 74))
        d.text((x, y2 + cell + 1), str(i + 1), fill=(190, 190, 190))
    out = os.path.join(ROOT, "docs/images/icons.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    print("saved", out, img.size)


if __name__ == "__main__":
    main()
