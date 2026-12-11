"""Writes data/firmaveins_showcase/function/build.mcfunction for the Firma Veins showcase world.

Usage: python showcase_build.py <out.mcfunction> [x0 y0 z0]
x0, z0 is the north-west corner of the site and y0 the ground level players stand on.

Three real TFC veins, each cut in half so the inside shows, in their own host rock.
The blocks, grades and densities follow TFC 4.2's vein JSON; the sizes are shrunk to fit.
"""
import json, math, random, sys, pathlib

out = pathlib.Path(sys.argv[1])
X0, Y0, Z0 = (int(v) for v in sys.argv[2:5]) if len(sys.argv) >= 5 else (0, 70, 0)
rng = random.Random(42)  # same layout on every rebuild

L = []
def c(cmd):
    L.append(cmd)

def P(x, y, z):
    """Site offset to absolute coordinates."""
    return f"{X0 + x} {Y0 + y} {Z0 + z}"

def fill(x1, y1, z1, x2, y2, z2, block, mode=""):
    c(f"fill {P(x1, y1, z1)} {P(x2, y2, z2)} {block}{(' ' + mode) if mode else ''}")

def setb(x, y, z, block):
    c(f"setblock {P(x, y, z)} {block}")

def snbt_json(text):
    j = json.dumps(text)
    return '"' + j.replace('\\', '\\\\').replace('"', '\\"') + '"'

def sign(x, z, lines, rot=8):
    lines = (list(lines) + ["", "", "", ""])[:4]  # a sign needs exactly four lines or the text is dropped
    msgs = ",".join(snbt_json(t) for t in lines)
    c(f"setblock {P(x, 0, z)} minecraft:oak_sign[rotation={rot}]{{front_text:{{messages:[{msgs}]}}}}")

def weighted(choices):
    total = sum(w for w, _ in choices)
    r = rng.uniform(0, total)
    for w, b in choices:
        r -= w
        if r <= 0:
            return b
    return choices[-1][1]

# Site: x -4..60, z -18..16. Ground is y-1, players stand on y 0.
W0, W1, N0, N1 = -4, 60, -18, 16
c("# Firma Veins showcase. Rebuild with /function firmaveins_showcase:build")
c(f"kill @e[type=!minecraft:player,x={X0 + W0},y={Y0 - 10},z={Z0 + N0},dx={W1 - W0},dy=40,dz={N1 - N0}]")
for y in range(0, 31, 10):
    fill(W0, y, N0, W1, y + 9, N1, "minecraft:air")
fill(W0, -10, N0, W1, -6, N1, "tfc:rock/raw/granite")
fill(W0, -5, N0, W1, -2, N1, "tfc:dirt/mollisol")
fill(W0, -1, N0, W1, -1, N1, "tfc:grass/mollisol")

# Each exhibit is a block of host rock; its north half is then cleared, so the cut face at z = CUT shows the vein.
CUT = 6

# 1. Cluster: Surface Native Copper in rhyolite. Density 0.25; grades poor 70, normal 25, rich 5, deposit 10.
cx, cy, cz, R = 6, 6, CUT, 5.0
fill(0, 0, 0, 12, 12, 12, "tfc:rock/raw/rhyolite")
copper = [(70, "tfc:ore/poor_native_copper/rhyolite"), (25, "tfc:ore/normal_native_copper/rhyolite"),
          (5, "tfc:ore/rich_native_copper/rhyolite"), (10, "tfc:deposit/native_copper/rhyolite")]
for x in range(1, 12):
    for y in range(1, 12):
        for z in range(CUT, 12):
            d = math.sqrt(((x - cx) / R) ** 2 + ((y - cy) / (R * 0.8)) ** 2 + ((z - cz) / R) ** 2)
            if d <= 1 and rng.random() < 0.25 + 0.35 * (1 - d):  # TFC packs ore toward the cluster's center
                setb(x, y, z, weighted(copper))

# 2. Disc: Bituminous Coal in shale. A flat layer 3 high, density 0.9.
fill(18, 0, 0, 40, 8, 12, "tfc:rock/raw/shale")
for x in range(19, 40):
    for z in range(CUT, 12):
        if ((x - 29) / 10.5) ** 2 + ((z - CUT) / 10.5) ** 2 <= 1:
            for y in range(3, 6):
                if rng.random() < 0.9:
                    setb(x, y, z, "tfc:bituminous_coal")

# 3. Pipe: Kimberlite (diamond) in gabbro. A slanted column, radius 5, density 0.15.
fill(46, 0, 0, 58, 20, 12, "tfc:rock/raw/gabbro")
for y in range(0, 21):
    px = 50 + y * 4 / 20  # skew: the pipe leans east as it rises
    for x in range(46, 59):
        for z in range(CUT, 12):
            if (x - px) ** 2 + (z - CUT) ** 2 <= 4.5 ** 2 and rng.random() < 0.15:
                setb(x, y, z, "tfc:ore/diamond/gabbro")

# Cut away the north half of every exhibit.
for x1, x2, top in ((0, 12, 12), (18, 40, 8), (46, 58, 20)):
    fill(x1, 0, 0, x2, top, CUT - 1, "minecraft:air")

sign(6, -2, ["Surface Copper", "Cluster vein", "Hover an ore,", "press R in EMI"])
sign(4, -2, ["Poor, normal,", "rich ore and", "deposits: any", "of them work"])
sign(29, -2, ["Bituminous Coal", "Disc vein", "Hover the coal,", "press R in EMI"])
sign(52, -2, ["Kimberlite", "Pipe vein", "Hover the ore,", "press R in EMI"])
sign(50, -2, ["Diamonds are", "rare in a pipe:", "density 15%"])

# Spawn corner: chest of samples, field guide on a lectern, signs on using EMI.
items = [
    ("tfc:metal/propick/copper", 1),
    ("tfc:ore/small_native_copper", 16), ("tfc:ore/poor_native_copper", 8),
    ("tfc:ore/normal_native_copper", 8), ("tfc:ore/rich_native_copper", 8),
    ("tfc:ore/bituminous_coal", 16), ("tfc:ore/diamond", 4), ("tfc:kaolin_clay", 8),
    ("tfc:ore/small_hematite", 16), ("tfc:ore/small_magnetite", 16), ("tfc:ore/small_limonite", 16),
    ("tfc:ore/small_cassiterite", 16), ("tfc:ore/small_malachite", 16), ("tfc:ore/small_tetrahedrite", 16),
    ("tfc:ore/small_bismuthinite", 16), ("tfc:ore/small_sphalerite", 16), ("tfc:ore/small_garnierite", 16),
    ("tfc:ore/small_native_gold", 16), ("tfc:ore/small_native_silver", 16),
]
parts = [f'{{Slot:{i}b,id:"{id_}",count:{n}}}' for i, (id_, n) in enumerate(items)]
c(f"setblock {P(26, 0, -16)} minecraft:chest[facing=south]{{Items:[{','.join(parts)}]}}")
guide = '{id:"patchouli:guide_book",count:1,components:{"patchouli:book":"tfc:field_guide"}}'
c(f"setblock {P(30, 0, -16)} minecraft:lectern[facing=south,has_book=true]{{Book:{guide}}}")
sign(27, -16, ["Firma Veins", "Samples and", "nuggets in the", "chest"], rot=0)
sign(29, -16, ["Book button on", "a vein page", "opens its Field", "Guide entry"], rot=0)
sign(24, -14, ["Prospector's", "pick: press U", "to list every", "vein"], rot=0)
sign(32, -14, ["/firmaveins list", "prints the veins", "this world has"], rot=0)

c("gamerule doMobSpawning false")
c("gamerule doWeatherCycle false")
c("weather clear")
c(f"setworldspawn {P(28, 0, -12)}")
c(f"tp @a {P(28, 0, -12)} 0 20")
c('tellraw @a {"text":"Firma Veins showcase built. Hover any ore and press R to see its vein in EMI."}')

out.parent.mkdir(parents=True, exist_ok=True)
out.write_text("\n".join(L) + "\n", encoding="utf-8")
print(len(L), "commands")
