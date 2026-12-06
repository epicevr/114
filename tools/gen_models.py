import json, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "resources", "assets")
items = ["pigment_tube", "spare_canvas", "palette_knife", "absinthe", "sketchbook"]
treasures = ["starry_night", "sunflowers", "starry_river", "wheatfield_crows", "arles_bedroom",
             "cafe_terrace", "irises", "dr_gachet", "auvers_church", "self_portrait",
             "wheatfield_cypress"]
talents = ["starry_river", "sunflower", "self_portrait", "crows", "bedroom",
           "absinthe", "irises", "cypress", "rhone", "cafe"]
def model(layer0):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": layer0}}
def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
# 通用物品与收藏品都注册在 immortal_dlc 命名空间
for name in items:
    write(os.path.join(RES, "immortal_dlc/models/item/%s.json" % name), model("vangogh:item/" + name))
for name in treasures:
    write(os.path.join(RES, "immortal_dlc/models/item/treasure_%s.json" % name),
          model("vangogh:item/treasure_" + name))
for name in talents:
    write(os.path.join(RES, "immortal_dlc/models/item/talent_vangogh_%s.json" % name),
          model("immortal:gui/profession/icons/vangogh_" + name))
print("models ok")
