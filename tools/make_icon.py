# -*- coding: utf-8 -*-
"""从 assets/icon_1024.png 生成各密度的 ic_launcher.png（Pillow）"""
from PIL import Image
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = Image.open(os.path.join(ROOT, "assets", "icon_1024.png")).convert("RGB")

densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
for name, px in densities.items():
    d = os.path.join(ROOT, "src", "res", "mipmap-" + name)
    os.makedirs(d, exist_ok=True)
    src.resize((px, px), Image.LANCZOS).save(os.path.join(d, "ic_launcher.png"))
    print("wrote", name, px)