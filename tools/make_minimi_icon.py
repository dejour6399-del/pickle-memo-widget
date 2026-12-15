#!/usr/bin/env python3
"""미니미 앱 아이콘 생성 (MY TODO v0.8.9-minimi-icon)

downloads/minimi-profile-id.png (민트 양모펠트 ㅊ 캐릭터)에서 캐릭터를 오려
안드로이드 런처 아이콘 리소스를 만든다.

- 레거시: mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png, ic_launcher_round.png
- 어댑티브: 같은 폴더의 ic_launcher_foreground.png (108dp = 108/162/216/324/432px)
"""
import os
from collections import deque

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

SRC = "/workspace/downloads/minimi-profile-id.png"
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
CREAM = (250, 247, 242)  # #FAF7F2
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LEGACY_SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
SS = 4  # supersampling


def extract_character():
    """캐릭터를 배경에서 오려 RGBA 로 반환 (부드러운 펠트 가장자리 유지)."""
    im = Image.open(SRC).convert("RGB")
    a = np.asarray(im).astype(np.int16)
    mx = a.max(axis=2)
    mn = a.min(axis=2)
    chroma = mx - mn  # 민트 펠트는 채도가 있고 배경(크림/흰색)은 무채색
    lum = a.mean(axis=2)

    # 캐릭터 후보: 색이 있거나(민트) 어두운(눈) 화소
    core = (chroma > 14) | (lum < 190)
    # 배경 후보: 그 외
    bglike = ~core
    h, w = bglike.shape
    # 테두리에서 연결된 배경만 배경으로 (눈의 흰 하이라이트는 내부라 보존됨)
    seen = np.zeros_like(bglike, dtype=bool)
    dq = deque()
    for x in range(w):
        for y in (0, h - 1):
            if bglike[y, x] and not seen[y, x]:
                seen[y, x] = True
                dq.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if bglike[y, x] and not seen[y, x]:
                seen[y, x] = True
                dq.append((y, x))
    while dq:
        y, x = dq.popleft()
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            ny, nx = y + dy, x + dx
            if 0 <= ny < h and 0 <= nx < w and not seen[ny, nx] and bglike[ny, nx]:
                seen[ny, nx] = True
                dq.append((ny, nx))

    alpha = np.where(seen, 0, 255).astype(np.uint8)
    amask = Image.fromarray(alpha, "L").filter(ImageFilter.GaussianBlur(1.6))
    rgba = im.convert("RGBA")
    rgba.putalpha(amask)

    bbox = amask.point(lambda v: 255 if v > 40 else 0).getbbox()
    return rgba.crop(bbox), bbox


def render(char, canvas_px, char_ratio, shape):
    """char 를 크림 배경 위 char_ratio 만큼 크기로 중앙 배치."""
    S = canvas_px * SS
    if shape == "none":
        bg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    else:
        bg = Image.new("RGBA", (S, S), CREAM + (255,))
        if shape == "circle":
            mask = Image.new("L", (S, S), 0)
            ImageDraw.Draw(mask).ellipse((0, 0, S - 1, S - 1), fill=255)
            bg.putalpha(mask)

    cw, ch = char.size
    target_w = S * char_ratio
    target_h = target_w * ch / cw
    c = char.resize((max(1, round(target_w)), max(1, round(target_h))), Image.LANCZOS)
    bg.alpha_composite(c, ((S - c.width) // 2, (S - c.height) // 2))
    return bg.resize((canvas_px, canvas_px), Image.LANCZOS)


def main():
    char, bbox = extract_character()
    print("character bbox:", bbox, "size:", char.size)
    ar = char.size[0] / char.size[1]
    print("aspect(w/h): %.3f" % ar)

    for d, size in LEGACY_SIZES.items():
        out = os.path.join(RES, "mipmap-" + d)
        os.makedirs(out, exist_ok=True)
        render(char, size, 0.72, "square").convert("RGBA").save(os.path.join(out, "ic_launcher.png"))
        render(char, size, 0.66, "circle").save(os.path.join(out, "ic_launcher_round.png"))
        fg_px = round(108 * DENSITIES[d])
        render(char, fg_px, 0.56, "none").save(os.path.join(out, "ic_launcher_foreground.png"))
        print(d, size, "fg", fg_px)


if __name__ == "__main__":
    main()
