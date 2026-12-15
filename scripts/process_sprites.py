#!/usr/bin/env python3
"""
Automated alpha-cut, enclosed interior cutout, 2px magenta despill, resize,
and dark checkerboard contact-sheet QA for Crater Command 16-bit assets.
"""
from __future__ import annotations

import glob
import math
import os
from collections import deque
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

ART_DIR = "/Users/guy/.gemini/antigravity-cli/brain/4140af4a-e61a-48ef-82ee-c612963a3bad"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
CONTACT_PATH = os.path.join(ART_DIR, "scratch", "sprite_contact_sheet.png")

BACKDROPS = [
    "bg_biome_alpine",
    "bg_biome_canyon",
    "bg_biome_volcano",
    "bg_biome_glacier",
    "bg_biome_neon",
]

SPRITES: dict[str, int] = {
    # Tanks & props (8)
    "tank_hull_base": 44,
    "tank_turret_barrel": 24,
    "tank_hull_heavy": 44,
    "tank_wreck_charred": 40,
    "prop_parachute": 46,
    "prop_supply_crate": 34,
    "prop_bridge_truss": 28,
    "prop_ammo_cache": 28,
    # Projectiles & FX (10)
    "proj_shell": 18,
    "proj_nuke": 24,
    "proj_mirv": 22,
    "proj_roller": 22,
    "proj_drill": 22,
    "proj_dirt_clod": 20,
    "proj_napalm": 20,
    "fx_explosion_1": 64,
    "fx_explosion_2": 64,
    "fx_smoke_puff": 32,
    # Armory icons (16)
    "icon_shell_light": 44,
    "icon_shell_heavy": 44,
    "icon_nuke": 44,
    "icon_mirv": 44,
    "icon_chaos": 44,
    "icon_roller": 44,
    "icon_skipper": 44,
    "icon_drill": 44,
    "icon_excavator": 44,
    "icon_dirt": 44,
    "icon_bridge": 44,
    "icon_napalm": 44,
    "icon_laser": 44,
    "icon_shield": 44,
    "icon_parachute": 44,
    "icon_fuel": 44,
}


def find_latest(name: str) -> str:
    matches = sorted(glob.glob(os.path.join(ART_DIR, f"{name}_*.jpg")))
    if not matches:
        raise FileNotFoundError(f"Missing generated image for {name} in {ART_DIR}")
    return matches[-1]


def process_backdrop(name: str) -> Image.Image:
    img = Image.open(find_latest(name)).convert("RGB")
    img = img.resize((1024, 576), Image.Resampling.LANCZOS)
    img = ImageEnhance.Brightness(img).enhance(0.72)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.30 * (nx * nx * 0.55 + ny * ny * 0.45), 0.55, 1.0)[..., None]
    out = Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def process_sprite(name: str, target_h: int) -> Image.Image:
    arr = np.array(Image.open(find_latest(name)).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()

    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))

    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    # Interior pure-magenta pass for enclosed cutouts
    r_ch = arr[:, :, 0].astype(np.int16)
    g_ch = arr[:, :, 1].astype(np.int16)
    b_ch = arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0)
        | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1)
        | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0

    # 2-pixel edge despill to remove pink JPEG halos
    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = (
            dilated
            | np.roll(dilated, -1, axis=0)
            | np.roll(dilated, 1, axis=0)
            | np.roll(dilated, -1, axis=1)
            | np.roll(dilated, 1, axis=1)
        )
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64

    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def build_contact_sheet(bg_imgs: list[tuple[str, Image.Image]], spr_imgs: list[tuple[str, Image.Image]]) -> None:
    os.makedirs(os.path.dirname(CONTACT_PATH), exist_ok=True)
    cols = 6
    cell_w, cell_h = 180, 120
    bg_rows = math.ceil(len(bg_imgs) / 3)
    spr_rows = math.ceil(len(spr_imgs) / cols)
    total_w = cols * cell_w
    total_h = bg_rows * 150 + spr_rows * cell_h + 24

    sheet = Image.new("RGB", (total_w, total_h), (28, 20, 18))
    draw = ImageDraw.Draw(sheet)

    # Dark checkerboard background
    tile = 12
    for y in range(0, total_h, tile):
        for x in range(0, total_w, tile):
            if ((x // tile) + (y // tile)) % 2 == 1:
                draw.rectangle([x, y, x + tile - 1, y + tile - 1], fill=(44, 32, 28))

    # Backdrops along top
    for i, (name, img) in enumerate(bg_imgs):
        r, c = divmod(i, 3)
        thumb = img.resize((320, 118), Image.Resampling.LANCZOS)
        x0 = c * 350 + 12
        y0 = r * 145 + 10
        sheet.paste(thumb, (x0, y0))
        draw.text((x0 + 4, y0 + 122), name, fill=(248, 250, 252))

    y_offset = bg_rows * 145 + 24
    for i, (name, img) in enumerate(spr_imgs):
        r, c = divmod(i, cols)
        x0 = c * cell_w
        y0 = y_offset + r * cell_h
        # Scale up slightly so small icons are easy to inspect on contact sheet
        scale = min((cell_w - 28) / max(1, img.width), (cell_h - 32) / max(1, img.height))
        preview = img.resize((max(1, int(img.width * scale)), max(1, int(img.height * scale))), Image.Resampling.NEAREST)
        px = x0 + (cell_w - preview.width) // 2
        py = y0 + (cell_h - 22 - preview.height) // 2
        sheet.paste(preview, (px, py), preview)
        draw.text((x0 + 8, y0 + cell_h - 18), name, fill=(248, 250, 252))

    sheet.save(CONTACT_PATH)
    print(f"Saved contact sheet: {CONTACT_PATH}")


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    bg_imgs = [(name, process_backdrop(name)) for name in BACKDROPS]
    spr_imgs = [(name, process_sprite(name, th)) for name, th in SPRITES.items()]
    build_contact_sheet(bg_imgs, spr_imgs)
    print(f"Processed {len(bg_imgs)} backdrops and {len(spr_imgs)} sprites into {OUT_DIR}")


if __name__ == "__main__":
    main()
