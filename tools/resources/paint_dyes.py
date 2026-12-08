"""
The paint colours for the resource scripts (add-dye-depot-colours, 6 December 2026).

DYES is every paint colour in creative order: the 16 vanilla dyes like vanilla's wool, then Dye
Depot's 16 in its own order. The resource scripts write models, names and loot for all of them;
those of Dye Depot's colours are only used when Dye Depot is installed (ToolPaint.VERSIONS). So
that the game loads cleanly without it, every file the scripts write goes through finish():

- a recipe that names a Dye Depot colour (one of our "<colour>_..." items or the c:dyes/<colour>
  tag) gets a neoforge:mod_loaded condition on dye_depot, so it is skipped without Dye Depot;
- the loot table of a block in a Dye Depot colour gets the same condition (without it the game logs
  an error per block, because the item it drops is not registered; NeoForge checks the condition
  before it reads the table);
- a tag entry for one of our "<colour>_..." blocks or items becomes {"id": ..., "required": false},
  so the tag still loads when the block is not registered.

The colours themselves (for the textures) are in docs/notes/paint-colours.md.
"""
import re

MOD = "create_construction_site"
VANILLA_DYES = ["white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow",
                "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"]
# Dye Depot's colours, in its own order (DDDyes, ids 16 to 31).
DYE_DEPOT_DYES = ["maroon", "rose", "coral", "indigo", "navy", "slate", "olive", "amber",
                  "beige", "teal", "mint", "aqua", "verdant", "forest", "ginger", "tan"]
DYES = VANILLA_DYES + DYE_DEPOT_DYES

_NAMES = "|".join(DYE_DEPOT_DYES)
_OUR_ID = re.compile(rf"^{MOD}:(?:{_NAMES})_[a-z0-9_]+$")
_IN_TEXT = re.compile(rf'"(?:{MOD}:(?:{_NAMES})_[a-z0-9_]+|c:dyes/(?:{_NAMES}))"')
CONDITION = [{"type": "neoforge:mod_loaded", "modid": "dye_depot"}]


def needs_dye_depot(value):
    """True for one of our blocks or items in a Dye Depot colour ("create_construction_site:navy_...")."""
    return isinstance(value, str) and bool(_OUR_ID.match(value))


def plain_ids(values):
    """A tag's values as plain ids (entries written as {"id": ..., "required": false} unwrapped)."""
    return [v["id"] if isinstance(v, dict) else v for v in values]


def finish(rel, data):
    """The data to write at rel (a path under the resources folder), made safe without Dye Depot."""
    rel = rel.replace("\\", "/")
    if ("/recipe/" in rel or "/loot_table/" in rel) and isinstance(data, dict) and "neoforge:conditions" not in data:
        import json
        if _IN_TEXT.search(json.dumps(data)):
            data = {"neoforge:conditions": CONDITION, **data}
    elif "/tags/" in rel and isinstance(data, dict) and isinstance(data.get("values"), list):
        data = dict(data)
        data["values"] = [{"id": v, "required": False} if needs_dye_depot(v) else v
                          for v in plain_ids(data["values"])]
    return data
