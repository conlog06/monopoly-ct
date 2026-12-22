#!/usr/bin/env python3
"""Monopoly-Assets fürs CrafterTeam-Netzwerk-Pack (wird ins LobbySystem-Pack übernommen: tools/monopoly-pack/).
Würfel als 3D-Modelle mit Augen, je Shop-Farbe. Vergabe über custom_model_data (String "monopoly_die") auf dem
jeweiligen Block-Item – ohne Pack sieht man einfach den Block.
Aufruf: python3 tools/build_pack.py  →  resourcepack/ + tools/monopoly-pack.zip
"""
import io, json, os, zipfile
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "resourcepack")
ZIP = os.path.join(ROOT, "tools", "monopoly-pack.zip")

# Cosmetic-Name → (Block-Item, Fläche, Rand, Augen)
DICE = {
    "white": ("white_concrete", (242, 242, 238), (196, 196, 190), (24, 24, 28)),
    "gold": ("gold_block", (250, 206, 64), (206, 150, 24), (96, 58, 0)),
    "emerald": ("emerald_block", (46, 196, 96), (22, 140, 62), (240, 255, 244)),
    "diamond": ("diamond_block", (96, 228, 222), (48, 170, 170), (10, 60, 84)),
    "amethyst": ("amethyst_block", (164, 104, 222), (118, 66, 176), (252, 244, 255)),
    "netherite": ("netherite_block", (66, 60, 66), (40, 36, 40), (232, 200, 120)),
}
PIPS = {
    1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
    5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (0, 1), (0, 2), (2, 0), (2, 1), (2, 2)],
}
# Fläche → Augenzahl (gegenüber = 7)
FACES = {"up": 1, "north": 2, "east": 3, "west": 4, "south": 5, "down": 6}


def face(n, base, rim, pip):
    s = 32
    im = Image.new("RGBA", (s, s), rim + (255,))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([1, 1, s - 2, s - 2], radius=6, fill=base + (255,))
    for gx, gy in PIPS[n]:
        cx, cy = 8 + gx * 8, 8 + gy * 8
        d.ellipse([cx - 3, cy - 3, cx + 3, cy + 3], fill=pip + (255,))
    buf = io.BytesIO()
    im.save(buf, "PNG")
    return buf.getvalue()


def main():
    files = {}
    for name, (item, base, rim, pip) in DICE.items():
        tex = {}
        for n in range(1, 7):
            files[f"assets/monopoly/textures/item/die/{name}_{n}.png"] = face(n, base, rim, pip)
            tex[str(n)] = f"monopoly:item/die/{name}_{n}"
        tex["particle"] = tex["1"]
        uv = [0, 0, 16, 16]
        model = {
            "textures": tex,
            "elements": [{"from": [0, 0, 0], "to": [16, 16, 16],
                          "faces": {f: {"uv": uv, "texture": "#" + str(v)} for f, v in FACES.items()}}],
            "display": {"fixed": {"scale": [1, 1, 1]}, "gui": {"rotation": [30, 45, 0], "scale": [0.625, 0.625, 0.625]}},
        }
        files[f"assets/monopoly/models/item/die_{name}.json"] = json.dumps(model, indent=2).encode()
        files[f"assets/minecraft/items/{item}.json"] = json.dumps({"model": {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
            "cases": [{"when": "monopoly_die", "model": {"type": "minecraft:model", "model": f"monopoly:item/die_{name}"}}],
            "fallback": {"type": "minecraft:model", "model": f"minecraft:block/{item}"}}}, indent=2).encode()
    files["pack.mcmeta"] = json.dumps({"pack": {"description": "§aMonopoly §7– CrafterTeam", "pack_format": 46,
                                                "supported_formats": {"min_inclusive": 46, "max_inclusive": 9999},
                                                "min_format": 46, "max_format": 9999}}, indent=2).encode()
    for path, data in files.items():
        p = os.path.join(OUT, path)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, "wb").write(data)
    with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED) as z:
        for path in sorted(files):
            info = zipfile.ZipInfo(path, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, files[path])
    print("Pack:", ZIP, len(files), "Dateien")


if __name__ == "__main__":
    main()
