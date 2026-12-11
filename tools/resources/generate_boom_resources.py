"""
Block states, models, loot tables, names and the pickaxe tag for the telescopic boom
(add-telescopic-boom, first test). The placed boom is drawn by its front block in code
(TelescopicBoomRenderer), so the block model only gives the particle texture; the item is the boom
as it looks retracted, one block long, its front (head, socket and shaft end, collar) to the north
so the inventory shows it. The old shared item model (models/item/telescopic_boom.json) is no
longer used and can be deleted by hand. The extension block (the part that is out while the boom stands
still) has no item and drops nothing, so it gets no item model and no loot table.

The Boom Drive of 11 November 2026 is gone again (one shaft at the back does both jobs now): its
names are taken out of the language file and the pickaxe tag, so the tag does not point at a block
that no longer exists. Its old files (blockstates/boom_drive.json, models/block/boom_drive.json,
models/item/boom_drive.json, loot_table/blocks/boom_drive.json) can be deleted by hand.

Textures (use-plated-textures, 22 November 2026): the item models use the base materials (Brass
Plating or its paint, Dark Steel Plating) and only two textures of the boom's own, the hazard head
and the item's head front.

Paint (owner, 22 November 2026): both booms come bare and in the 16 colours, like the tools, each
its own block ("yellow_double_telescopic_boom"). This script also writes their names, the dye and
washing recipes and the item tags (with the paint script's helpers). Run it after the paint script,
which writes the pickaxe tag this one adds to.

Run:  python tools/resources/generate_boom_resources.py [src/main/resources]
"""
import json
import sys
from pathlib import Path

sys.dont_write_bytecode = True  # no __pycache__ folder next to the scripts
sys.path.insert(0, str(Path(__file__).resolve().parent))
from paint_dyes import finish, plain_ids  # noqa: E402
from generate_paint_resources import DYES, Out, copycat_recipes, dye_recipes, name as dye_name, splashing, tag as write_tag  # noqa: E402

MOD = "create_construction_site"
BOOMS = {
    "double_telescopic_boom": "Double Telescopic Boom",
    "triple_telescopic_boom": "Triple Telescopic Boom",
}
FACING = ("north", "east", "south", "west", "up", "down")
EXTENSION = "telescopic_boom_extension"


# The texture of Create's empty copycat, from the installed Create.
COPYCAT = "create:block/copycat_base"


def rl(path):
    return f"{MOD}:{path}"


def write(root, rel, data):
    data = finish(rel, data)
    path = Path(root) / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def box(frm, to, faces):
    return {"from": frm, "to": to, "faces": faces}


def sides(texture, uv):
    """The four sides of a section: the texture's edges run along the boom (north to south), so they
    are turned on the east and west faces."""
    return {"east": {"texture": texture, "uv": uv, "rotation": 90},
            "west": {"texture": texture, "uv": uv, "rotation": 90},
            "up": {"texture": texture, "uv": uv}, "down": {"texture": texture, "uv": uv}}


def painted(dye, texture):
    """A brass part in a paint colour ("yellow_double_telescopic_boom"); bare brass keeps its name."""
    return texture if dye is None else f"{dye}_{texture}"


def plating(dye):
    """The boom's brass parts: Brass Plating, or Brass Plating of the paint colour."""
    return "brass" if dye is None else f"painted_steel_{dye}"


def item_model(sections, dye=None):
    """The boom as it looks retracted, one block long, its front to the north (the face the
    inventory shows on the left): the dark steel head with its shaft socket (a dark opening with the
    shaft end in it, painted in: boom_socket_item_dark), for the triple boom 2 pixels of the middle
    section (its dark collar), the dark steel collar, and the outer section.

    The base materials (use-plated-textures): the sides show a band of the framed plating texture
    from its middle rows, so the frame runs down both long edges, as on the placed boom. The 14-pixel
    collar shows the whole 16-pixel band, so its outline and bevel stay on both edges."""
    head, step, collar = 3, (2 if sections >= 3 else 0), 2
    body_from = head + step + collar
    hazard = sections >= 3
    head_faces = sides("#head", [0, 0, 16, head] if hazard else [0, 2, 16, 2 + head])
    head_faces["north"] = {"texture": "#socket_item", "uv": [0, 0, 16, 16]}
    head_faces["south"] = {"texture": "#steel", "uv": [0, 0, 16, 16]}
    elements = [
        box([0, 0, 0], [16, 16, head], head_faces),
        # The shaft end, just out of the opening.
        box([6, 6, -1], [10, 10, 0], {
            "north": {"texture": "#axis_top", "uv": [6, 6, 10, 10]},
            "east": {"texture": "#axis", "uv": [6, 0, 10, 1], "rotation": 270},
            "west": {"texture": "#axis", "uv": [6, 0, 10, 1], "rotation": 90},
            "up": {"texture": "#axis", "uv": [6, 0, 10, 1], "rotation": 180},
            "down": {"texture": "#axis", "uv": [6, 0, 10, 1]}}),
    ]
    if step:
        elements.append(box([1, 1, head], [15, 15, head + step], sides("#steel", [0, 6, 16, 6 + step])))
    collar_faces = sides("#steel", [0, 6, 16, 6 + collar])
    if step:
        collar_faces["north"] = {"texture": "#steel", "uv": [0, 0, 16, 16]}
    elements.append(box([0, 0, head + step], [16, 16, body_from], collar_faces))
    body = sides("#brass", [0, 2, 16, 2 + 16 - body_from])
    body["south"] = {"texture": "#brass", "uv": [0, 0, 16, 16]}
    elements.append(box([0, 0, body_from], [16, 16, 16], body))
    return {
        "parent": "minecraft:block/block",
        "textures": {"brass": rl("block/" + plating(dye)), "steel": rl("block/dark_steel"),
                     "socket_item": rl("block/boom_socket_item_dark"),
                     "head": rl("block/boom_head_hazard_16" if hazard else "block/dark_steel"),
                     "axis": "create:block/axis", "axis_top": "create:block/axis_top",
                     "particle": rl("block/" + plating(dye) + "_fill")},
        "elements": elements,
    }


def main(root):
    assets = f"assets/{MOD}"
    write(root, f"{assets}/models/block/telescopic_boom.json",
          {"textures": {"particle": rl("block/brass_fill")}})
    lang_path = Path(root) / f"{assets}/lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    # Bare brass and the 16 paint colours (owner, 22 November 2026): "yellow_double_telescopic_boom"
    # and so on. Only the brass parts take the paint; the block model only gives the particles.
    out = Out(root)
    for dye in DYES:
        write(root, f"{assets}/models/block/{dye}_telescopic_boom.json",
              {"textures": {"particle": rl(f"block/painted_steel_{dye}_fill")}})
    for base, title in BOOMS.items():
        all_ids = []
        for dye in [None] + DYES:
            block = painted(dye, base)
            all_ids.append(rl(block))
            model = rl("block/" + painted(dye, "telescopic_boom"))
            write(root, f"{assets}/blockstates/{block}.json",
                  {"variants": {f"facing={f},shaft={h},through={t}": {"model": model}
                                for f in FACING for h in ("false", "true") for t in ("false", "true")}})
            write(root, f"{assets}/models/item/{block}.json", item_model(3 if base.startswith("triple") else 2, dye))
            write(root, f"data/{MOD}/loot_table/blocks/{block}.json", {
                "type": "minecraft:block",
                "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": rl(block)}],
                           "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
            lang[f"block.{MOD}.{block}"] = title if dye is None else f"{dye_name(dye)} {title}"
            if dye is not None:
                # Painted like the tools: one boom and a dye, or eight around a dye.
                dye_recipes(out, f"{MOD}:{base}s", dye, rl(block), f"{MOD}:dyed_{base}")
        # The copycat version (add-copycat-tools): its brass parts show Create's empty copycat.
        copycat = f"copycat_{base}"
        write(root, f"{assets}/models/block/copycat_telescopic_boom.json", {"textures": {"particle": COPYCAT}})
        write(root, f"{assets}/blockstates/{copycat}.json",
              {"variants": {f"facing={f},shaft={h},through={t}": {"model": rl("block/copycat_telescopic_boom")}
                            for f in FACING for h in ("false", "true") for t in ("false", "true")}})
        item = item_model(3 if base.startswith("triple") else 2)
        item["textures"].update(brass=COPYCAT, particle=COPYCAT)
        # The copycat texture lies on the outer section as on the placed boom: lined up with the block,
        # cut off at the collar (owner, 11 December 2026). Without a uv, Minecraft takes the face's
        # own part of the texture; the band of the plating would start from the other end.
        item["elements"][-1]["faces"] = {face: {"texture": "#brass"}
                                         for face in ("east", "west", "up", "down", "south")}
        write(root, f"{assets}/models/item/{copycat}.json", {"render_type": "minecraft:cutout", **item})
        write(root, f"data/{MOD}/loot_table/blocks/{copycat}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": rl(copycat)}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        lang[f"block.{MOD}.{copycat}"] = f"Copycat {title}"
        copycat_recipes(out, base)
        # Item tags of every version and of the painted ones; washing back to bare with a fan. The copycat
        # can be washed, but not painted.
        write_tag(out, MOD, f"item/{base}s", all_ids)
        write_tag(out, MOD, f"item/painted_{base}s", all_ids[1:] + [rl(copycat)])
        splashing(out, f"washing_{base}", f"{MOD}:painted_{base}s", rl(base))
    write(root, f"{assets}/blockstates/{EXTENSION}.json",
          {"variants": {f"facing={f},shaft={h},size={s}": {"model": rl("block/telescopic_boom")}
                        for f in FACING for h in ("false", "true") for s in range(12, 17)}})
    for key in [k for k in lang if k.startswith(f"block.{MOD}.boom_drive")]:
        del lang[key]
    # No Shift tooltip: the booms are explained in their Ponder scenes (owner, 22 November 2026).
    for key in [k for k in lang if k.startswith((f"block.{MOD}.double_telescopic_boom.tooltip",
                                                 f"block.{MOD}.triple_telescopic_boom.tooltip"))]:
        del lang[key]
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    # Metal: mined fastest with a pickaxe. Added to the tag the paint script writes.
    tag_path = Path(root) / "data/minecraft/tags/block/mineable/pickaxe.json"
    tag = json.loads(tag_path.read_text(encoding="utf-8"))
    tag["values"] = plain_ids(tag["values"])
    for block in [painted(dye, base) for base in BOOMS for dye in [None, "copycat"] + DYES] + [EXTENSION]:
        if rl(block) not in tag["values"]:
            tag["values"].append(rl(block))
    if rl("boom_drive") in tag["values"]:
        tag["values"].remove(rl("boom_drive"))
    tag = finish("data/minecraft/tags/block/mineable/pickaxe.json", tag)
    tag_path.write_text(json.dumps(tag, indent=2) + "\n", encoding="utf-8")
    print("wrote the boom's block states, models, loot tables, names, paint recipes, tags and pickaxe tag")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "src/main/resources")
