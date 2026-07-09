#!/usr/bin/env python3
"""Convert logo.png to Android launcher icons at all required densities."""

from PIL import Image
import os

LOGO_PATH = "/home/morax/Рабочий стол/server-apk/logo.png"
RES_DIR = "/home/morax/Рабочий стол/server-apk/app/src/main/res"
MIPMAP_DIRS = {
    # density: (size_px, dirname)
    48: "mipmap-mdpi",
    72: "mipmap-hdpi",
    96: "mipmap-xhdpi",
    144: "mipmap-xxhdpi",
    192: "mipmap-xxxhdpi",
}

img = Image.open(LOGO_PATH)
print(f"Original: {img.size}, mode={img.mode}")

# Best approach: crop to square first (center crop), then resize
w, h = img.size
min_side = min(w, h)
left = (w - min_side) // 2
top = (h - min_side) // 2
img_sq = img.crop((left, top, left + min_side, top + min_side))
print(f"Cropped to square: {img_sq.size}")

# Convert RGBA to RGB with white background if needed
if img_sq.mode == 'RGBA':
    background = Image.new('RGB', img_sq.size, (255, 255, 255))
    background.paste(img_sq, mask=img_sq.split()[3])
    img_sq = background
elif img_sq.mode != 'RGB':
    img_sq = img_sq.convert('RGB')

# Generate PNG icons for each density
for size, dir_name in MIPMAP_DIRS.items():
    dir_path = os.path.join(RES_DIR, dir_name)
    os.makedirs(dir_path, exist_ok=True)

    resized = img_sq.resize((size, size), Image.LANCZOS)

    # Remove old XML adaptive-icon files, create PNG
    xml_path_regular = os.path.join(dir_path, "ic_launcher.xml")
    xml_path_round = os.path.join(dir_path, "ic_launcher_round.xml")
    for f in [xml_path_regular, xml_path_round]:
        if os.path.exists(f):
            os.remove(f)

    # Save as ic_launcher.png (the actual icon)
    png_path = os.path.join(dir_path, "ic_launcher.png")
    resized.save(png_path, "PNG")

    png_path_round = os.path.join(dir_path, "ic_launcher_round.png")
    resized.save(png_path_round, "PNG")

    print(f"  {dir_name}: {size}x{size} -> saved")

# Also create the drawable foreground (we'll just use a simple approach)
# For clear foreground, we can use white version on green bg
foreground_path = os.path.join(RES_DIR, "drawable", "ic_launcher_foreground.xml")
with open(foreground_path, "w") as f:
    f.write('<?xml version="1.0" encoding="utf-8"?>\n')
    f.write('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n')
    f.write('    android:width="108dp"\n')
    f.write('    android:height="108dp"\n')
    f.write('    android:viewportWidth="108"\n')
    f.write('    android:viewportHeight="108">\n')
    f.write('    <path\n')
    f.write('        android:fillColor="#FFFFFF"\n')
    f.write('        android:pathData="M54,36c-9.9,0 -18,8.1 -18,18s8.1,18 18,18s18,-8.1 18,-18s-8.1,-18 -18,-18zM54,64c-5.5,0 -10,-4.5 -10,-10s4.5,-10 10,-10s10,4.5 10,10s-4.5,10 -10,10z"/>\n')
    f.write('</vector>\n')

print("\nDone! All icons generated.")
