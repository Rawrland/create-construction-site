"""Block states, models, loot tables, names and the pickaxe tag for the crane hook (add-auto-hook):
the Release Hook (id auto_hook; called Auto Hook until 28 November 2026) and the Lifting Eye.

Usage: python tools/resources/generate_hook_resources.py [src/main/resources]
The textures come from tools/textures/generate_textures.py (brass, dark steel, polished iron and
auto_hook_cheek, auto_hook_top, lifting_eye_plate). Models are boxes with every face's texture laid
by its position in the block, as in generate_barrier_resources.py. Sizes from the owner's choice of
27 November 2026 (design.md, "Look").
"""
import json
import sys
from pathlib import Path

sys.dont_write_bytecode = True  # no __pycache__ folder next to the scripts
sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_paint_resources import copycat_recipes  # noqa: E402
from paint_dyes import DYES as PAINT_DYES, finish, plain_ids  # noqa: E402

MOD = "create_construction_site"


# The texture of Create's empty copycat, from the installed Create.
COPYCAT = "create:block/copycat_base"


def rl(path):
    return f"{MOD}:{path}"


def tex(name):
    return rl(f"block/{name}")


def box(lo, hi, texture, faces=("north", "east", "south", "west", "up", "down"), special=None):
    """One model element; each face samples the texture where it sits in the block. Every part
    gets all six faces (leaving hidden faces out opened gaps where a neighbour did not quite cover
    them, owner's game test 27 November 2026).
    special: {face: texture} for faces with a texture of their own, or {face: (texture, shift)}
    to sample that texture shifted down by shift rows (several parts share one texture sheet)."""
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    uv = {
        "up": [x0, z0, x1, z1],
        "down": [x0, z0, x1, z1],
        "south": [x0, 16 - y1, x1, 16 - y0],
        "north": [x1, 16 - y1, x0, 16 - y0],
        "west": [z0, 16 - y1, z1, 16 - y0],
        "east": [z1, 16 - y1, z0, 16 - y0],
    }
    special = special or {}
    faces_out = {}
    for f in faces:
        tex_name, shift = special.get(f, texture), 0
        if isinstance(tex_name, tuple):
            tex_name, shift = tex_name
        u0, v0, u1, v1 = uv[f]
        faces_out[f] = {"texture": f"#{tex_name}", "uv": [u0, v0 + shift, u1, v1 + shift]}
    return {"from": list(lo), "to": list(hi), "faces": faces_out}


def model(elements, textures):
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


class Out:
    def __init__(self, root):
        self.root = Path(root)
        self.count = 0

    def write(self, rel, data):
        data = finish(rel, data)
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
        self.count += 1

    def assets(self, rel, data):
        self.write(f"assets/{MOD}/{rel}", data)

    def data(self, rel, data):
        self.write(f"data/{MOD}/{rel}", data)


def loot(out, block_id):
    out.data(f"loot_table/blocks/{block_id}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": rl(block_id)}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def hook_block():
    """The brass hook block on top of both hooks, drawn facing east (y 9..16): a 1-pixel flat top
    where the rope is tied, dark sheaves between two cheeks 7 pixels high (owner, 28 November
    2026: one pixel lower than before, so the channel recess sits right under the top). Both
    cheeks have a recess 1 pixel deep: the north one 12 by 5 pixels with a red and a blue pad,
    where the two items of the hook's Redstone Link channel are shown and set (HookLinkSlot); the
    south one around the warning badge, 8 by 3 (owner: "not flat"). The front, back, bottom and
    the lips of the recesses have the plating's darker edge (owner: "put the edge darker line
    there as well").

    Only two textures for all of it (owner: no new textures): auto_hook_cheek holds the rim of the
    cheek sides (rows 0..6) and the framed front and back (rows 7..13); auto_hook_link_panel holds
    the pads (rows 0..6), the warning band (rows 8..10) and the framed cheek bottom (rows 12..14).
    Faces sample them by position, shifted to their rows."""
    side = ("cheek", 7)              # front and back: rows 7..13 of the cheek sheet
    lip = ("cheek", 0)               # set per part below: the rim row 6 of the cheek sheet
    rim = {"north": "cheek", "south": "cheek", "east": side, "west": side}

    def part(lo, hi, bottom_shift=None, **faces):
        f = dict(rim)
        if bottom_shift is not None:
            f["down"] = ("link", bottom_shift)
        f.update(faces)
        return box(lo, hi, "brass", special=f)

    def lip(z):
        # The faces of a recess's lips that look into it (the top of the lower lip, the underside
        # of the upper one) show the dark rim row (row 6 of the cheek sheet).
        return ("cheek", 6 - z)

    return [
        # The top, in three strips so the underside of the north strip can be the channel
        # recess's upper lip (owner's game test, 28 November 2026).
        part([1, 15, 2], [15, 16, 3], up="top", down=lip(2)),
        # The middle strip with a dent 6 by 4 pixels and 1 deep in the middle, a polished iron bar
        # across it from cheek to cheek where the rope is tied (owner, 29 November 2026: "a small
        # dent at the top, where there is a bar"). The dent's floor is the sheaves' dark steel.
        part([1, 15, 3], [15, 16, 6], up="top"),
        part([1, 15, 10], [15, 16, 13], up="top"),
        part([1, 15, 6], [5, 16, 10], up="top"),
        part([11, 15, 6], [15, 16, 10], up="top"),
        box([7.5, 15, 6], [8.5, 15.75, 10], "iron"),
        part([1, 15, 13], [15, 16, 14], up="top"),
        # North cheek: the back with the pads, and a lip below and at both ends (the top is above).
        part([1, 9, 3], [15, 15, 5], bottom_shift=10, north="link"),
        part([1, 9, 2], [15, 10, 3], bottom_shift=10, up=lip(2)),
        part([1, 10, 2], [2, 15, 3]),
        part([14, 10, 2], [15, 15, 3]),
        # South cheek: the back with the badge, and a frame all round it.
        part([1, 9, 11], [15, 15, 13], bottom_shift=1, south=("link", 6)),
        part([1, 9, 13], [15, 11, 14], bottom_shift=1, up=lip(13)),
        part([1, 14, 13], [15, 15, 14], down=lip(13)),
        part([1, 11, 13], [4, 14, 14]),
        part([12, 11, 13], [15, 14, 14]),
        box([3, 8, 5], [13, 15, 11], "steel"),
    ]


def auto_hook(out, lang):
    """Drawn facing east (+x: the lamp's side, the way the pin shoots out). On top the brass hook
    block (8 px): two cheeks with the striped badge, a flat top where the rope is tied, dark sheaves
    between the cheeks. Under it the bolt (owner, 28 November 2026, picked over a J-hook that
    cannot really let go): a polished iron swivel collar, a dark steel housing with a red lamp, and
    two jaws with a slot between them where the ring's top sits. Locked, a polished iron pin runs
    across the slot through the ring and the lamp is lit; open, the pin is pulled back into the east
    jaw and the ring drops out of the slot."""
    t = {"brass": tex("brass_fill"), "cheek": tex("auto_hook_cheek"), "top": tex("auto_hook_top"),
         "steel": tex("dark_steel_fill"), "steel_frame": tex("dark_steel"), "iron": tex("polished_iron_fill"),
         "lamp_on": tex("auto_hook_lamp_on"), "lamp_off": tex("auto_hook_lamp_off"),
         "link": tex("auto_hook_link_panel"), "particle": tex("brass")}
    body = hook_block() + [
        box([6, 7, 6], [10, 8, 10], "iron"),
        box([3, 4, 5], [13, 7, 11], "steel"),
        box([3, 0, 6], [6, 4, 10], "steel"),
        box([9.5, 0, 6], [13, 4, 10], "steel"),
    ]
    lamp_off = box([13, 4.5, 7], [13.5, 6.5, 9], "lamp_off")
    lamp_on = box([13, 4.5, 7], [13.5, 6.5, 9], "lamp_on")
    lamp_on["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    # The pin sticks out past the jaws on both sides, so it shows from the side (owner, 28 November
    # 2026); pulled back, its end sticks out of the east jaw instead.
    pin_open = box([9.5, 1, 7.5], [15.5, 2, 8.5], "iron")
    pin_locked = box([1.5, 1, 7.5], [14.5, 2, 8.5], "iron")
    out.assets("models/block/auto_hook.json", model(body + [pin_open, lamp_off], t))
    out.assets("models/block/auto_hook_latched.json", model(body + [pin_locked, lamp_on], t))
    variants = {}
    for facing, turn in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
        for latched in ("false", "true"):
            v = {"model": rl("block/auto_hook_latched" if latched == "true" else "block/auto_hook")}
            if turn:
                v["y"] = turn
            variants[f"facing={facing},latched={latched}"] = v
    out.assets("blockstates/auto_hook.json", {"variants": variants})
    out.assets("models/item/auto_hook.json", {"parent": rl("block/auto_hook")})
    loot(out, "auto_hook")
    lang[f"block.{MOD}.auto_hook"] = "Release Hook"  # id stays auto_hook (renamed 28 November 2026)
    goggles = f"gui.goggles.{MOD}.auto_hook."
    lang.pop(goggles + "title", None)  # the goggles show the hook's own name (both hooks)
    lang[goggles + "latched"] = "Latched: holding a load"
    lang[goggles + "open"] = "Open"
    lang[goggles + "signal"] = "Redstone signal: catch and hold"
    lang[goggles + "no_signal"] = "No redstone signal: release"
    # The channel window was dropped (owner, 28 November 2026): its names go.
    for key in ("channel", "slot_1", "slot_2"):
        lang.pop(f"gui.{MOD}.hook_channel.{key}", None)
    # Ponder scenes of both hooks (HookScenes; owner, 28 November 2026: the two hooks and one on a
    # Gantry, the channel, hooks on a rope): header and texts in the order shown.
    scenes = {
            "auto_hook_hooks": {
                    "header": "Release Hook and Crane Hook",
                    "texts": [
                            "The Release Hook shoots a bolt through a Lifting Eye's ring; the load swings only about the bolt, like a door on its hinge",
                            "The Crane Hook is the classic hook with a latch: the load swings any way and turns freely",
                            "Fixed to a Gantry, a hook catches a Lifting Eye that comes within a block of it, while it gets a redstone signal",
                            "Here a Redstone Block next to the hook, moving along with the Gantry, gives it the signal: the bolt shoots through the ring",
                            "Take the signal away and the hook lets go: the load drops, wherever it is. The next scene shows how to switch it from afar"
                    ]
            },
            "auto_hook_channel": {
                    "header": "A Hook's Redstone Link Channel",
                    "texts": [
                            "Like a Redstone Link, every hook has a channel of its own: the red and the blue pad in the recess on its side",
                            "Right-click each pad with an item to set the channel",
                            "A Redstone Link with the same items on the same colours sends to it, for example from the crane's cab",
                            "Redstone right next to the hook works too; on a moving contraption only redstone moving along with it, such as a Redstone Block"
                    ]
            },
            "auto_hook_lifting": {
                    "header": "Hooks on a Rope",
                    "texts": [
                            "A hook can also hang on a Create Aeronautics rope, tied to its flat top with a Rope Coupling",
                            "Build it into its own physics body with a weight block or two and the Physics Assembler",
                            "A Lifting Eye marks where a load is lifted. Place it before the load is assembled",
                            "Without a redstone signal, the hook passes eyes by",
                            "Give it a signal on its channel, for example from a Redstone Link in the crane's cab",
                            "While it gets a signal, a bolt shoots through an eye that reaches the hook's slot",
                            "The load hangs from one point, so it can swing and turn under the hook",
                            "When the signal goes off, the bolt pulls back and the load drops, wherever it is"
                    ]
            }
    }
    for scene, content in scenes.items():
        ponder = f"{MOD}.ponder.{scene}."
        for n in range(1, 21):
            lang.pop(ponder + f"text_{n}", None)
        lang[ponder + "header"] = content["header"]
        for n, text in enumerate(content["texts"], start=1):
            lang[ponder + f"text_{n}"] = text

def crane_hook(out, lang):
    """The Crane Hook (owner, 28 November 2026: both hooks, "one is like a hinge locked, the other
    is rotating free"): the same brass block over the J-hook with a latch, chosen on 27 November
    2026. Drawn with the mouth to the east (+x): 8 px dark steel hook, 4 px deep, 2 px bars,
    polished iron swivel collar; the latch closes the gap above the tip (open: swung up 45 degrees).
    The load turns freely on it (the joint is in AeroAutoHookBlockEntity).

    The hook part under the collar turns with the held eye (owner, 28 November 2026), so it is not
    in the block model: crane_hook is the brass block and the collar, and the J-hook with its latch
    is crane_hook_swivel (latch open) or crane_hook_swivel_latched, drawn turned by
    CraneHookRenderer. The item shows the whole hook, latch closed."""
    t = {"brass": tex("brass_fill"), "cheek": tex("auto_hook_cheek"), "top": tex("auto_hook_top"),
         "steel": tex("dark_steel_fill"), "iron": tex("polished_iron_fill"),
         "link": tex("auto_hook_link_panel"), "particle": tex("brass")}
    block = hook_block() + [
        box([6, 7, 6], [10, 8, 10], "iron"),
    ]
    hook = [
        box([4, 5, 6], [10, 7, 10], "steel"),
        box([3, 1, 6], [6, 5, 10], "steel"),
        box([4, 0, 6], [12, 2, 10], "steel"),
        box([10, 2, 6], [13, 4, 10], "steel"),
    ]
    latch = box([10, 4, 7], [13, 5, 9], "iron")
    latch_open = dict(latch, rotation={"origin": [10, 5, 8], "axis": "z", "angle": 45})
    out.assets("models/block/crane_hook.json", model(block, t))
    out.assets("models/block/crane_hook_swivel.json", model(hook + [latch_open], t))
    out.assets("models/block/crane_hook_swivel_latched.json", model(hook + [latch], t))
    variants = {}
    for facing, turn in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
        for latched in ("false", "true"):
            v = {"model": rl("block/crane_hook")}
            if turn:
                v["y"] = turn
            variants[f"facing={facing},latched={latched}"] = v
    out.assets("blockstates/crane_hook.json", {"variants": variants})
    out.assets("models/item/crane_hook.json", model(block + hook + [latch], t))
    loot(out, "crane_hook")
    lang[f"block.{MOD}.crane_hook"] = "Crane Hook"


def lifting_eye(out, lang):
    """On the floor, facing north: the ring's opening looks north and south. A thick polished iron
    ring (3 px thick, 2 px all the way round: legs, 2 x 2 shoulders, top; owner 27 November 2026) on dark steel feet and a dark steel plate."""
    t = {"plate": tex("lifting_eye_plate"), "steel": tex("dark_steel_fill"), "iron": tex("polished_iron_fill"),
         "particle": tex("dark_steel")}
    elements = [
        box([1, 0, 3], [15, 1, 14], "steel", special={"up": "plate"}),
        box([2, 1, 6], [6, 3, 11], "steel"),
        box([10, 1, 6], [14, 3, 11], "steel"),
        box([3, 3, 7], [5, 9, 10], "iron"),
        box([11, 3, 7], [13, 9, 10], "iron"),
        box([4, 9, 7], [6, 11, 10], "iron"),
        box([10, 9, 7], [12, 11, 10], "iron"),
        box([6, 10, 7], [10, 12, 10], "iron"),
    ]
    out.assets("models/block/lifting_eye.json", model(elements, t))
    variants = {}
    for facing, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        # Turned the way vanilla turns buttons: on its back for walls, upside down for ceilings.
        floor = {"model": rl("block/lifting_eye")}
        if turn:
            floor["y"] = turn
        variants[f"face=floor,facing={facing}"] = floor
        variants[f"face=ceiling,facing={facing}"] = {"model": rl("block/lifting_eye"), "x": 180,
                                                     "y": (turn + 180) % 360}
        wall = {"model": rl("block/lifting_eye"), "x": 90}
        if turn:
            wall["y"] = turn
        variants[f"face=wall,facing={facing}"] = wall
    out.assets("blockstates/lifting_eye.json", {"variants": variants})
    out.assets("models/item/lifting_eye.json", {"parent": rl("block/lifting_eye")})
    loot(out, "lifting_eye")
    lang[f"block.{MOD}.lifting_eye"] = "Lifting Eye"


DYES = PAINT_DYES  # vanilla's 16 and Dye Depot's 16 (paint_dyes.py)


def dye_name(dye):
    return " ".join(w.capitalize() for w in dye.split("_"))


def tag(out, rel, values):
    out.write(f"data/{MOD}/tags/{rel}.json", {"replace": False, "values": values})


def dye_recipes(out, kind_tag, dye, result, group):
    """One plus one dye, and eight around one dye, like the tools (generate_paint_resources.py)."""
    item = {"tag": kind_tag}
    colour = {"tag": f"c:dyes/{dye}"}
    rid = result.split(":")[1]
    out.data(f"recipe/dyeing/{rid}.json", {
        "type": "minecraft:crafting_shapeless", "category": "building",
        "ingredients": [colour, item], "result": {"count": 1, "id": result}})
    out.data(f"recipe/dyeing/{rid}_8.json", {
        "type": "minecraft:crafting_shaped", "category": "building", "group": group,
        "pattern": ["###", "#D#", "###"], "key": {"#": item, "D": colour},
        "result": {"count": 8, "id": result}})


def painted_versions(out, lang):
    """
    Both hooks and the Operator Console in the 16 paint colours (owner, 28 November 2026), like the
    tools: "red_auto_hook" and so on. Only the brass takes the paint: the hook block's sheets
    (auto_hook_cheek_<colour>, _top_, _link_panel_<colour>, from generate_textures.py) and its
    brass fill (painted_steel_<colour>_fill), the console's brass casing (painted_steel_<colour>).
    Each painted model is the bare one with other textures. Dye recipes (one and a dye, or eight
    around a dye), washing back with a fan (splashing) or a water cauldron (PaintWashing), item tags
    of every version and of the painted ones, loot tables and names.
    """
    kinds = {"auto_hook": ("Release Hook", ["auto_hook", "auto_hook_latched"]),
             "crane_hook": ("Crane Hook", ["crane_hook"]),
             "operator_console": ("Operator Console", ["operator_console"])}
    for base, (title, models) in kinds.items():
        ids = [rl(base)]
        # "copycat" last: the copycat version (add-copycat-tools) is one more set of textures. Its brass
        # parts show Create's empty copycat, which CopycatPartsModel swaps for the copied block. The
        # channel pads, the warning badge and what is around them stay, on dark steel.
        for dye in DYES + ["copycat"]:
            copycat = dye == "copycat"
            block = f"{dye}_{base}"
            ids.append(rl(block))
            extra = {"render_type": "minecraft:cutout"} if copycat else {}
            if copycat:
                textures = {"brass": COPYCAT, "particle": COPYCAT}
                if base != "operator_console":
                    textures.update(cheek=COPYCAT, top=COPYCAT, link=tex("auto_hook_link_panel_copycat"))
            elif base == "operator_console":
                textures = {"brass": tex(f"painted_steel_{dye}"), "particle": tex(f"painted_steel_{dye}")}
            else:
                textures = {"brass": tex(f"painted_steel_{dye}_fill"), "cheek": tex(f"auto_hook_cheek_{dye}"),
                            "top": tex(f"auto_hook_top_{dye}"), "link": tex(f"auto_hook_link_panel_{dye}"),
                            "particle": tex(f"painted_steel_{dye}")}
            for m in models:
                out.assets(f"models/block/{dye}_{m}.json", {"parent": rl(f"block/{m}"), **extra, "textures": textures})
            out.assets(f"models/item/{block}.json", {"parent": rl(f"item/{base}"), **extra, "textures": textures})
            if base == "operator_console":
                turns = {"north": 0, "east": 90, "south": 180, "west": 270}
                variants = {f"facing={f}": dict({"model": rl(f"block/{block}")}, **({"y": t} if t else {}))
                            for f, t in turns.items()}
            else:
                variants = {}
                for facing, turn in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
                    for latched in ("false", "true"):
                        m = models[1] if latched == "true" and len(models) > 1 else models[0]
                        v = {"model": rl(f"block/{dye}_{m}")}
                        if turn:
                            v["y"] = turn
                        variants[f"facing={facing},latched={latched}"] = v
            out.assets(f"blockstates/{block}.json", {"variants": variants})
            loot(out, block)
            lang[f"block.{MOD}.{block}"] = f"{dye_name(dye)} {title}"
            if copycat:
                copycat_recipes(out, base)
            else:
                dye_recipes(out, f"{MOD}:{base}s", dye, rl(block), f"{MOD}:dyed_{base}")
        # The copycat can be washed, but not painted.
        tag(out, f"item/{base}s", ids[:-1])
        tag(out, f"item/painted_{base}s", ids[1:])
        out.data(f"recipe/splashing/washing_{base}.json", {
            "type": "create:splashing", "ingredients": [{"tag": f"{MOD}:painted_{base}s"}],
            "results": [{"id": rl(base)}]})


def rope_knot(out):
    """The rope knot on the bar in the top's dent, drawn by the hooks' renderer (CraneHookRenderer)
    only while a rope is tied on, like Simulated's Rope Connector (owner, 29 November 2026: "the
    knot is only there when the rope is connected", as wide as the dent so it looks like it can
    lift the load). Drawn facing east like the block: the wrap runs along the bar (z, the whole
    length of the dent), 5 pixels across and standing 1 pixel above the top. Simulated's own rope
    texture, its strands laid round the bar."""
    rope = "simulated:block/rope_particle"
    faces = {
        "up": {"uv": [3, 3, 7, 8], "rotation": 90, "texture": "#rope"},
        "down": {"uv": [3, 3, 7, 8], "rotation": 90, "texture": "#rope"},
        "east": {"uv": [2, 4, 6, 6], "texture": "#rope"},
        "west": {"uv": [10, 4, 14, 6], "texture": "#rope"},
        "north": {"uv": [5, 9, 10, 11], "texture": "#rope"},
        "south": {"uv": [5, 9, 10, 11], "texture": "#rope"},
    }
    out.assets("models/block/hook_rope_knot.json", {
        "parent": "minecraft:block/block", "textures": {"rope": rope, "particle": rope},
        "elements": [{"from": [5.5, 15, 6], "to": [10.5, 17, 10], "faces": faces}]})


def main(root):
    out = Out(root)
    lang_path = Path(root) / f"assets/{MOD}/lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    auto_hook(out, lang)
    crane_hook(out, lang)
    lifting_eye(out, lang)
    rope_knot(out)
    painted_versions(out, lang)
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    # Metal: mined fastest with a pickaxe (the eye needs one to drop). Added to the tag the paint script writes.
    tag_path = Path(root) / "data/minecraft/tags/block/mineable/pickaxe.json"
    if tag_path.exists():
        tag = json.loads(tag_path.read_text(encoding="utf-8"))
        tag["values"] = plain_ids(tag["values"])
        blocks = ["auto_hook", "crane_hook", "lifting_eye", "operator_console"]
        blocks += [f"{dye}_{base}" for base in ("auto_hook", "crane_hook", "operator_console") for dye in DYES + ["copycat"]]
        # The Boom Winch was a test block (removed 29 November 2026).
        tag["values"] = [value for value in tag["values"] if value != rl("boom_winch")]
        for block in blocks:
            if rl(block) not in tag["values"]:
                tag["values"].append(rl(block))
        tag = finish("data/minecraft/tags/block/mineable/pickaxe.json", tag)
        tag_path.write_text(json.dumps(tag, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {out.count} files, the language file and the pickaxe tag")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "src/main/resources")
