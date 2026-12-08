"""
The Cylinder Mount's two block models (pin across x, and turned: pin across z), with the
platings' edges (owner, 6 November 2026): a dark steel base plate framed like Dark Steel
Plating, dark steel ears framed like a plate on every face (21 November 2026), and a polished iron
pin with a light and a dark edge along it and framed ends. Textures from tools/textures/generate_textures.py.

Paint (owner, 22 November 2026): the Hydraulic Cylinder item comes bare and in the 16 colours
("yellow_hydraulic_cylinder"); only its brass collars take the paint, the mounts stay dark steel.
This script writes the painted items' models (the bare model, models/item/hydraulic_cylinder.json,
with the collars' texture swapped), their names, the dye and washing recipes and the item tags.

Run:  python generate_cylinder_resources.py <src/main/resources folder>
"""
import json
import sys
from pathlib import Path

sys.dont_write_bytecode = True  # no __pycache__ folder next to the scripts
sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_paint_resources import DYES, Out, copycat_recipes, dye_recipes, name as dye_name, splashing, tag as write_tag  # noqa: E402

MOD = "create_construction_site"
FACES = ("north", "east", "south", "west", "up", "down")


def tex(name):
    return f"{MOD}:block/{name}"


def element(lo, hi, faces):
    return {"from": lo, "to": hi, "faces": {f: faces[f] for f in FACES}}


def face(texture, uv, rotation=0):
    d = {"texture": texture, "uv": uv}
    if rotation:
        d["rotation"] = rotation
    return d


def mount(turned):
    base_side = face("#base", [2, 0, 14, 3])
    base_top = face("#base", [2, 2, 14, 14])
    base = element([2, 0, 2], [14, 3, 14], {"north": base_side, "east": base_side, "south": base_side,
                                            "west": base_side, "up": base_top, "down": base_top})
    # The ears (owner, 21 November 2026): the wide sides a framed plate, the narrow faces and the
    # top the plate's edge strip (outline and light bevel), so no face is plain fill.
    wide = face("#ear", [0, 0, 6, 9])
    narrow = face("#ear", [0, 0, 2, 9])
    top = face("#ear", [0, 0, 6, 2], 90)
    pin_side = face("#pin", [0, 0, 4, 12], 90)   # light and dark edge along the pin
    pin_flat = face("#pin", [0, 0, 4, 12])
    pin_end = face("#pin_end", [0, 0, 4, 4])  # framed square, like the cylinder's rod end
    if not turned:
        ears = [([3, 3, 5], [5, 12, 11]), ([11, 3, 5], [13, 12, 11])]
        ear_faces = {"north": narrow, "south": narrow, "east": wide, "west": wide, "up": top, "down": top}
        pin = element([2, 6, 6], [14, 10, 10], {"north": pin_side, "south": pin_side, "up": pin_side,
                                                "down": pin_side, "east": pin_end, "west": pin_end})
    else:
        ears = [([5, 3, 3], [11, 12, 5]), ([5, 3, 11], [11, 12, 13])]
        ear_faces = {"north": wide, "south": wide, "east": narrow, "west": narrow, "up": top, "down": top}
        pin = element([6, 6, 2], [10, 10, 14], {"east": pin_side, "west": pin_side, "up": pin_flat,
                                                "down": pin_flat, "north": pin_end, "south": pin_end})
    return {"parent": "minecraft:block/block",
            "textures": {"base": tex("cylinder_mount_base"), "ear": tex("cylinder_mount_ear"),
                         "pin": tex("cylinder_rod"), "pin_end": tex("cylinder_rod_end"), "particle": tex("dark_steel_fill")},
            "elements": [base] + [element(lo, hi, ear_faces) for lo, hi in ears] + [pin]}


def main(root):
    folder = Path(root) / f"assets/{MOD}/models/block"
    folder.mkdir(parents=True, exist_ok=True)
    for name, turned in (("cylinder_mount", False), ("cylinder_mount_turned", True)):
        (folder / f"{name}.json").write_text(json.dumps(mount(turned), indent=2) + "\n", encoding="utf-8")
    print("wrote the two Cylinder Mount models")
    painted_cylinders(root)


def painted_cylinders(root):
    """The painted Hydraulic Cylinder items: models, names, dye and washing recipes, item tags."""
    assets = Path(root) / f"assets/{MOD}"
    bare = json.loads((assets / "models/item/hydraulic_cylinder.json").read_text(encoding="utf-8"))
    lang_path = assets / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    out = Out(root)
    ids = [f"{MOD}:hydraulic_cylinder"]
    for dye in DYES:
        item = f"{dye}_hydraulic_cylinder"
        ids.append(f"{MOD}:{item}")
        model = json.loads(json.dumps(bare))
        model["textures"]["brass"] = tex(f"painted_steel_{dye}_fill")
        out.assets(f"models/item/{item}.json", model)
        lang[f"item.{MOD}.{item}"] = f"{dye_name(dye)} Hydraulic Cylinder"
        dye_recipes(out, f"{MOD}:hydraulic_cylinders", dye, f"{MOD}:{item}", f"{MOD}:dyed_hydraulic_cylinder")
    # The copycat version (add-copycat-tools): its collars show Create's empty copycat.
    model = json.loads(json.dumps(bare))
    model["textures"]["brass"] = "create:block/copycat_base"
    out.assets("models/item/copycat_hydraulic_cylinder.json", {"render_type": "minecraft:cutout", **model})
    lang[f"item.{MOD}.copycat_hydraulic_cylinder"] = "Copycat Hydraulic Cylinder"
    copycat_recipes(out, "hydraulic_cylinder")
    write_tag(out, MOD, "item/hydraulic_cylinders", ids)
    write_tag(out, MOD, "item/painted_hydraulic_cylinders", ids[1:] + [f"{MOD}:copycat_hydraulic_cylinder"])
    splashing(out, "washing_hydraulic_cylinder", f"{MOD}:painted_hydraulic_cylinders", f"{MOD}:hydraulic_cylinder")
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("wrote the painted Hydraulic Cylinders")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "src/main/resources")
