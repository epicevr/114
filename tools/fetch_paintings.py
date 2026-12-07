# -*- coding: utf-8 -*-
"""
从 Artvee（公有领域画作库）抓取梵高作品，存到 tools/paintings/。
用法： python tools/fetch_paintings.py [key ...]
      不带参数则抓全部缺失项。
"""
import os, re, ssl, sys, urllib.request, urllib.parse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "tools", "paintings")
UA = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120 Safari/537.36"}
CTX = ssl.create_default_context()
CTX.check_hostname = False
CTX.verify_mode = ssl.CERT_NONE

# key -> (搜索词, 结果标题必须包含的关键词)
TARGETS = {
    "wheatfield_crows":   ("van gogh wheatfield with crows", ["wheatfield", "wheat field"]),
    "the_bedroom":        ("van gogh the bedroom arles", ["bedroom"]),
    "still_absinthe":     ("van gogh still life with absinthe", ["absinthe"]),
    "cafe_terrace_night": ("van gogh cafe terrace at night", ["cafe", "café", "terrace"]),
    "starry_rhone":       ("van gogh starry night over the rhone", ["rhone", "rhône", "starry"]),
    "self_1889":          ("van gogh self portrait 1889", ["self-portrait", "self portrait"]),
}


def get(url, timeout=30):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=timeout, context=CTX) as r:
        return r.read()


def page_text(url):
    return get(url).decode("utf-8", "ignore")


def candidates(query):
    """搜索页里的 /dl/<slug>/ 链接。"""
    url = "https://artvee.com/?s=" + urllib.parse.quote(query)
    html = page_text(url)
    slugs = re.findall(r'https://artvee\.com/dl/([a-z0-9\-]+)/', html)
    seen, out = set(), []
    for s in slugs:
        if s not in seen:
            seen.add(s)
            out.append(s)
    return out


def painting_image(slug):
    """详情页 og:image + 标题 + 是否为梵高。"""
    html = page_text("https://artvee.com/dl/%s/" % slug)
    title = re.search(r"<title>(.*?)</title>", html, re.S)
    og = re.search(r'property="og:image"\s+content="([^"]+)"', html)
    is_vg = re.search(r"van\s*gogh", html, re.I) is not None
    return (title.group(1).strip() if title else slug), (og.group(1) if og else None), is_vg


def fetch(key, query, keywords, want_van_gogh=True):
    path = os.path.join(OUT, key + ".jpg")
    if os.path.exists(path) and os.path.getsize(path) > 20000:
        print("skip", key)
        return
    for slug in candidates(query)[:12]:
        try:
            title, img, is_vg = painting_image(slug)
        except Exception as e:
            print("  page fail", slug, e)
            continue
        low = title.lower()
        if want_van_gogh and not is_vg:
            continue
        if not any(k in low for k in keywords):
            continue
        if not img:
            continue
        try:
            data = get(img, 60)
        except Exception as e:
            print("  dl fail", img, e)
            continue
        if len(data) < 20000:
            continue
        os.makedirs(OUT, exist_ok=True)
        open(path, "wb").write(data)
        print("ok  %-20s %-55s %d KB  <- %s" % (key, title[:55], len(data) // 1024, img))
        return
    print("!! 未找到", key)


if __name__ == "__main__":
    want = sys.argv[1:] or list(TARGETS)
    for key in want:
        if key not in TARGETS:
            print("未知 key:", key)
            continue
        q, kw = TARGETS[key]
        fetch(key, q, kw)
