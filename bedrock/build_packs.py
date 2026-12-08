"""Generates the Zac's Multitool Bedrock add-on (behavior pack + resource pack).

Usage: python3 build_packs.py <java_project_dir> <output_dir>
The item texture and pack icon are reused from the Java project so both editions match.
The output folder gets the two pack folders and a ready-to-upload Zacs-Multitool.mcaddon.
"""
import json
import os
import shutil
import sys
import zipfile

JAVA = sys.argv[1]
OUT = sys.argv[2]
HERE = os.path.dirname(os.path.abspath(__file__))
NS = "zacs_multitool"
JA = f"{JAVA}/src/main/resources/assets/{NS}"

BP = f"{OUT}/Zacs Multitool BP"
RP = f"{OUT}/Zacs Multitool RP"

VERSION = [1, 0, 1]  # bump on every build sent out for testing, or Minecraft may keep the old copy
MIN_ENGINE = [1, 26, 60]
# Keep these UUIDs the same in every release, or worlds lose the packs.
BP_UUID = "aaeae4d5-aacf-4cdd-a394-3ae9da8c7dd5"
BP_DATA_UUID = "c8fadb1c-32eb-41c5-b4fa-0aec37460ac5"
BP_SCRIPT_UUID = "12bd8c28-5a4f-480a-9e40-e4fc895e8f9c"
RP_UUID = "c1237cfa-2ac8-482b-b830-af802a77e521"
RP_DATA_UUID = "c73ef22b-94e5-4d07-af32-41f8585ddb9c"

ITEM_FORMAT = "1.26.50"
RECIPE_FORMAT = "1.20.10"
SERVER_API = "2.11.0"
SERVER_UI_API = "2.3.0"


def w(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


for d in (BP, RP):
    shutil.rmtree(d, ignore_errors=True)

# ---------------------------------------------------------------- behavior pack
w(f"{BP}/items/multitool.json", {
    "format_version": ITEM_FORMAT,
    "minecraft:item": {
        "description": {"identifier": f"{NS}:multitool", "menu_category": {"category": "equipment"}},
        "components": {
            "minecraft:display_name": {"value": "Multitool"},
            "minecraft:icon": f"{NS}_multitool",
            "minecraft:max_stack_size": 1,
            "minecraft:hand_equipped": True,
            "minecraft:interact_button": "Multitool Menu",
            "minecraft:tags": {"tags": [f"{NS}:multitool"]},
        },
    },
})

# Same shape as the Java recipe:  . I .  /  L S L  /  . I .
w(f"{BP}/recipes/multitool.json", {
    "format_version": RECIPE_FORMAT,
    "minecraft:recipe_shaped": {
        "description": {"identifier": f"{NS}:multitool"},
        "tags": ["crafting_table"],
        "pattern": [" I ", "LSL", " I "],
        "key": {"I": {"item": "minecraft:iron_ingot"},
                "L": {"item": "minecraft:leather"},
                "S": {"item": "minecraft:stick"}},
        "unlock": [{"item": "minecraft:iron_ingot"}],
        "result": {"item": f"{NS}:multitool"},
    },
})

os.makedirs(f"{BP}/scripts", exist_ok=True)
shutil.copy(f"{HERE}/main.js", f"{BP}/scripts/main.js")
shutil.copy(f"{JA}/icon.png", f"{BP}/pack_icon.png")

w(f"{BP}/manifest.json", {
    "format_version": 2,
    "header": {"name": "Zac's Multitool", "description": "One item that holds your pickaxe, axe, shovel, hoe, shears and sword. By ZacMods.",
               "uuid": BP_UUID, "version": VERSION, "min_engine_version": MIN_ENGINE},
    "modules": [
        {"type": "data", "uuid": BP_DATA_UUID, "version": VERSION},
        {"type": "script", "language": "javascript", "uuid": BP_SCRIPT_UUID, "version": VERSION,
         "entry": "scripts/main.js"}],
    "dependencies": [
        {"uuid": RP_UUID, "version": VERSION},
        {"module_name": "@minecraft/server", "version": SERVER_API},
        {"module_name": "@minecraft/server-ui", "version": SERVER_UI_API}],
    "metadata": {"authors": ["ZacMods"], "license": "MIT"}})

# ---------------------------------------------------------------- resource pack
os.makedirs(f"{RP}/textures/items", exist_ok=True)
shutil.copy(f"{JA}/textures/item/multitool.png", f"{RP}/textures/items/{NS}_multitool.png")
w(f"{RP}/textures/item_texture.json", {
    "resource_pack_name": NS, "texture_name": "atlas.items",
    "texture_data": {f"{NS}_multitool": {"textures": f"textures/items/{NS}_multitool"}}})
shutil.copy(f"{JA}/icon.png", f"{RP}/pack_icon.png")

w(f"{RP}/manifest.json", {
    "format_version": 2,
    "header": {"name": "Zac's Multitool (Resources)", "description": "Textures for Zac's Multitool. By ZacMods.",
               "uuid": RP_UUID, "version": VERSION, "min_engine_version": MIN_ENGINE},
    "modules": [{"type": "resources", "uuid": RP_DATA_UUID, "version": VERSION}],
    "dependencies": [{"uuid": BP_UUID, "version": VERSION}],
    "metadata": {"authors": ["ZacMods"], "license": "MIT"}})

# ---------------------------------------------------------------- .mcaddon
addon = f"{OUT}/Zacs-Multitool.mcaddon"
with zipfile.ZipFile(addon, "w", zipfile.ZIP_DEFLATED) as z:
    for pack in (BP, RP):
        for root, _, names in os.walk(pack):
            for n in sorted(names):
                full = os.path.join(root, n)
                z.write(full, os.path.relpath(full, OUT))
print(f"built {addon}")
