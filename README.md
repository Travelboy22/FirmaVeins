# Firma Veins for EMI

Shows every TerraFirmaCraft ore vein in [EMI](https://modrinth.com/mod/emi). Look up the recipes of an ore block,
a mined ore, a small surface nugget or kaolin clay, and EMI opens an "Ore Vein" page that tells you where and how
that ore generates.

TerraFirmaCraft places its ores with its own vein features, not with vanilla's ore feature, so the usual "ore
generation" plugins for JEI and EMI show nothing in a TFC world. This mod reads TFC's veins directly.

## What a vein page shows

- **The vein's name.** Hover it to see the placed feature id (for example `tfc:vein/montane_hematite`).
- **Ore grades.** One slot per grade (poor, normal, rich, and any extra block such as a native copper deposit),
  cycling through the rock variants of that grade, with each grade's share of the vein's ore blocks underneath.
  Kaolin veins say "By depth" instead: red clay near the top, pink below, white at the bottom.
- **Drops.** Under each grade, the items it drops when mined, read from the block's loot table.
- **Surface hint.** The small ore piece that lies on the ground above the vein. Hover it for the chance and the
  depth limit.
- **Field Guide button.** Opens TFC's Field Guide at the ore's page, where the guide has one.
- **Shape and size.** Cluster (size), disc (size and thickness) or pipe (height and radius; hover for skew and
  slant).
- **Density.** How much of the vein's shape becomes ore.
- **Rarity.** One vein per this many chunks.
- **Height.** The y range, or the range from the surface for veins that follow the terrain (kaolin, the ruby
  marble belt, coal and others). The bar on the right edge shows the range against the whole world height, with
  sea level marked in blue.
- **Where.** The dimension when it isn't the overworld (for example "Nether"), then the biome groups that place
  the vein ("Most biomes", "Mountains", "Rivers and lakes", "Uplands", "Collisional mountains"). Biomes that place a
  vein without one of these groups, like Beneath's Nether veins, are named when they fit, else counted. Hover it
  for every biome, sorted by the dimension it generates in.
- **Only next to lava**, for veins that need it (sulfur).
- **Host rocks.** The rocks the vein replaces.

## Looking things up in EMI

| You look up | EMI shows |
|---|---|
| Recipes of an ore block (any rock variant), e.g. Rich Basalt Hematite | its veins |
| Recipes of a mined ore item, e.g. Rich Hematite | its veins |
| Recipes of a small surface piece, e.g. Small Hematite | its veins |
| Recipes of kaolin clay, kaolin clay grass, a gem ore, coal, gypsum and so on | their veins |
| Uses of a raw rock, e.g. Raw Basalt | every vein found in that rock |
| Uses of a prospector's pick | every vein |

## Where the data comes from

The server reads the veins from its worldgen registries when a player joins and after every `/reload`, and sends
them to the client:

- the vein numbers from TFC's own parsed vein configs (cluster, disc, pipe and kaolin disc veins), never from raw
  JSON, so a datapack or KubeJS change to a vein shows exactly as the game uses it (Minecraft loads worldgen data
  only with the world, so a changed vein shows after a restart; tag changes such as `#firmaveins:hidden` show
  after `/reload`);
- which biomes place each vein from the biome registry (TFC 4.2 biomes are data), through the placed-feature tags
  `#tfc:in_biome/veins` and `#tfc:in_biome/veins/*` or directly (biome modifiers, as Beneath does);
- which dimension each biome generates in, from the biome sources of the world's loaded dimensions;
- the drops of every ore block from its loot table.

Only veins that at least one biome places are listed: a vein a pack removed from every biome tag no longer
generates, so it gets no page. Veins from addons that use TFC's vein feature types are picked up the same way.

The mod is needed on the server (or in singleplayer) to send the data, and on the client with EMI to show it. A
client without the mod can still join a server that has it. On a server without the mod, the client shows no vein
pages.

## For modpack makers

### Client config: `config/firmaveins-client.toml`

| Option | Default | What it does |
|---|---|---|
| `show_biome_list` | `true` | List the biomes when hovering the "Where" line. |
| `max_biomes_listed` | `16` (0 to 500) | About this many biome names show at once; scroll the mouse wheel over the "Where" line to see the rest. |
| `field_guide_button` | `true` | Show the Field Guide button on veins whose ore has a guide page. |
| `show_rock_veins` | `true` | Also show veins that place no ore (TFC's granite, diorite and gabbro dikes and gravel veins). |
| `hidden_veins` | `[]` | Placed feature ids to hide on this client, e.g. `["tfc:vein/gravel"]`. |

### Tags

| Tag | Type | Default | Use |
|---|---|---|---|
| `#firmaveins:hidden` | placed feature (`worldgen/placed_feature`) | empty | Veins listed here get no page, for every player. |
| `#firmaveins:ore_blocks` | block | `#c:ores` and the three kaolin clays | A vein counts as an ore vein (for `show_rock_veins`) if it places one of these, or a block whose id names it an ore (`ore/...`, `..._ore`), since some addons don't tag their ores. |
| `#firmaveins:vein_finders` | item | `#c:tools/propick` | Shown as the category's workstations; their uses list every vein. |

### Names

Vein and group names come from the lang file, with a readable fallback built from the id:

- `firmaveins.vein.<namespace>.<path with dots>`, for example `firmaveins.vein.tfc.vein.montane_hematite`;
- `firmaveins.group.<namespace>.<path with dots>`, for example `firmaveins.group.tfc.in_biome.veins.montane`.

A resource pack can add names for new veins or groups.

### KubeJS

No KubeJS plugin is needed: the mod reads whatever KubeJS leaves in the registries. Change a vein with a datapack
JSON (KubeJS `ServerEvents.highPriorityData` or a datapack folder) and its page follows. To hide veins from a
script, add them to the tag:

```js
// server_scripts/firmaveins.js
ServerEvents.tags('worldgen/placed_feature', event => {
  event.add('firmaveins:hidden', ['tfc:vein/gravel', 'tfc:vein/granite_dike'])
})
```

### Command

`/firmaveins list [filter]` (permission level 2) prints every vein the server found with its shape, rarity,
density, height, rock count, biome groups, the number of biomes placing it directly and its dimensions. Stock
TFC 4.2.16 has 52.

### Language keys

Dimension names: `firmaveins.dimension.<namespace>.<path>` (Overworld, Nether and End are included); other
dimensions fall back to their id in title case.

## Requirements

| | |
|---|---|
| Minecraft | 1.21.1 |
| Loader | NeoForge 21.1 |
| TerraFirmaCraft | 4.2.16 or newer (required) |
| EMI | 1.1 or newer (required on the client) |

## Building from source

```
./gradlew build
```

The jar is written to `build/libs/firmaveins-<version>+1.21.1.jar`. `./gradlew runGameTestServer` runs the
GameTests in `src/gametest` (vein count, every TFC vein against its JSON file, the network round trip, dimensions).
`./gradlew runClient` starts a dev client with TFC, Patchouli and EMI.

## Branches

- `1.21.1`: NeoForge 1.21.1 with TerraFirmaCraft 4.2 (this branch).

## License and credit

MIT, see `LICENSE`. Made by Travelboy22.
