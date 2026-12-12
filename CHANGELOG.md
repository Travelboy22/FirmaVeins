# Firma Veins for EMI 1.0.4 (Minecraft 1.21.1, NeoForge)

## Added

- The biome list in the "Where" tooltip scrolls. Hover the "Where" line and turn the mouse wheel to move through
  every biome the vein generates in; the tooltip says how many are above and below. The dimension heading stays on
  top while you scroll, and each new hover starts at the top. Scrolling anywhere else on the page still turns EMI
  pages as before.
- `max_biomes_listed` (default 16) now sets about how many biomes show at once, instead of cutting the list.

## Changed

- Biome rows are split by their width on screen, so a row no longer wraps onto a second line in a small window.

# Firma Veins for EMI 1.0.3 (Minecraft 1.21.1, NeoForge)

## Fixed

- Rejoining a server (or opening a world after leaving another) rebuilt EMI twice: once because Firma Veins saw
  EMI's build from the last world and asked for a new one, and once more by EMI itself for the new world. About 3
  seconds of extra loading on every rejoin. Firma Veins now only asks EMI to rebuild when EMI has already built for
  the current world, as after a `/reload`. Nothing changes on the pages.

## Tested (two players on a dedicated server)

- Two dev clients on a local dedicated server, with Beneath, Firmalife and KubeJS on all three: both get the full
  vein list on join (59 pages).
- `/reload` after a KubeJS tag change (un-hiding the granite dike): both clients rebuild EMI once and show 60.
- A player who left, missed a `/reload` that hid two more veins and rejoined sees the new list (58); so does the
  player who stayed.
- Joins and leaves log no errors on either side.
- Worldgen data (the vein configs themselves) only loads with the world, so a `/reload` cannot change a vein's
  numbers; tag changes (`#firmaveins:hidden`) do apply on `/reload`.
# Firma Veins for EMI 1.0.2 (Minecraft 1.21.1, NeoForge)

## Fixed

- With `show_rock_veins = false`, addon ore veins whose blocks are in no ore tag were hidden as if they were rock
  veins. Beneath's Nether ores (`beneath:ore/...`, `minecraft:nether_quartz_ore`) are in no `#c:ores` tag, so 6 of
  its 7 veins disappeared. A block now also counts as ore when its id names it one (`ore/...`, `.../ore/...`,
  `..._ore`, `ore_...`), besides `#firmaveins:ore_blocks`. Beneath's crackrack pipe still counts as a rock vein.
  The option is off by default, so default setups were not affected.

## Tested (full test pass)

- Clean build; GameTests 6 of 6, including a new one that checks every TFC vein against its JSON file (rarity,
  density, y range, size, height, radius, near lava, surface projection, every host rock with its ore shares, and
  the surface hint): 52 of 52 match.
- Local dedicated server with a dev client joining, both with Beneath, Firmalife and KubeJS: 60 veins after a
  KubeJS script hid the gravel vein; the same script's data change to Surface Hematite (1 in 77, 55%, y 10 to 111)
  showed on its page; Firmalife chromite and Beneath Nether gold pages open from their nuggets and ores; lookups
  from ore block, ore item and small nugget work; all 60 pages render with no errors.
- `/reload` after hiding one more vein: the server rescans (59), the client rebuilds EMI once (59 pages), no errors.
- Client config: `show_rock_veins = false` with `hidden_veins = ["tfc:vein/emerald"]` gives 55 pages (before this
  fix: 50).

# Firma Veins for EMI 1.0.1 (Minecraft 1.21.1, NeoForge)

## New

- **Dimensions on vein pages.** The "Where" line starts with the dimension when a vein is not an overworld vein
  ("Where: Nether: 5 biomes"). The tooltip lists every biome grouped by dimension ("Overworld, 125 biomes:",
  "Nether, 5 biomes:"), and biomes that no dimension of the world generates are listed separately.
- **Veins placed without a tag are named.** Veins a biome modifier adds straight to biomes (Beneath's 7 Nether
  veins) used to show only a count. Their biomes are now named on the page when the names fit in three lines, and
  always in the tooltip.
- `/firmaveins list` also prints how many biomes place each vein directly and the dimensions it generates in.

## How it works

- The server reads each loaded dimension's biome source (`possibleBiomes()`) and sends, per dimension, the vein
  biomes it can produce (`VeinSyncPayload.dimensionBiomes`). Biomes are data and belong to no dimension by
  themselves, so this is the only reliable source.
- The network payload changed, so its version is now `2`. A 1.0.0 client on a 1.0.1 server (or the other way
  round) simply gets no vein pages instead of an error.
- GameTests run in their own folder (`run-gametest`), so mods put in `run/mods` for client tests don't change the
  vein count. New test: dimensions come only from loaded levels and only vein biomes are sent.

## Tested

- With Beneath 2.0.5 in a TFC world: 59 veins (52 TFC, 7 Beneath), every Beneath vein in the Nether over its 5
  biomes; TFC veins in the Overworld. GameTests 5 of 5.

# Firma Veins for EMI 1.0.0

First release.

## New

- **EMI category "Ore Vein"** (`firmaveins:ore_vein`): one page per TerraFirmaCraft vein. Stock TFC 4.2.16 gives
  52 pages: 33 cluster veins, 13 disc veins, 5 pipe veins and the kaolin disc.
- Each page shows the ore grades (one slot per grade, cycling through the rock variants) with each grade's share
  of the vein's ore blocks, the items each grade drops, the surface hint block, the shape and size (cluster size;
  disc size and thickness; pipe height, radius, skew and slant), density, rarity (1 in N chunks), the y range or
  the range from the surface, a depth bar against the world height with sea level marked, the biome groups with a
  full biome list on hover, "only next to lava" where it applies, and the host rocks.
- **Lookups:** every ore block, every dropped item, the surface hint and the kaolin clays are recipe outputs, so
  EMI's "recipes" key on any of them opens their veins. Host rocks are catalysts, so "uses" of a raw rock lists the
  veins found in it. The prospector's picks (`#c:tools/propick`, through `#firmaveins:vein_finders`) are the
  category's workstations.
- **Field Guide button:** opens TFC's Field Guide entry `tfc:the_world/ores_and_minerals` at the ore's page. The
  page is found from the anchors in the entry's JSON (read from the client resources on each EMI reload), matched
  to the ore name taken from the block ids (`tfc:ore/rich_hematite` gives `hematite`; kaolin gives `kaolinite`).
- **`/firmaveins list [filter]`** (permission level 2): one line per vein with shape, rarity, density, height,
  rock count and placed-feature tags, and the total.

## How it works

- The server builds the list from its registries (`VeinScanner`): every placed feature whose configured feature
  config is a TFC `IVeinConfig` (`ClusterVeinConfig`, `DiscVeinConfig`, `PipeVeinConfig`, and
  `KaolinDiscVeinFeature` for kaolin) and that at least one biome places. The numbers come from TFC's parsed
  `VeinConfig`, so datapack and KubeJS edits show exactly as the game uses them. TFC's `IWeighted` stores weights
  as running totals; they are turned back into each entry's own weight.
- Biomes: the biome registry's generation settings give what each biome really places (after NeoForge biome
  modifiers). Biome modifiers flatten feature tags into plain lists, so the tag a vein came through
  (`#tfc:in_biome/veins`, `#tfc:in_biome/veins/montane`, `/river`, `/kaolin`, `/collisional_mountains`) is read
  from the biome's original settings. A vein added to a biome without a tag is listed as "N biomes".
- Kaolin discs have no block list in their config: the page shows what `KaolinDiscVeinFeature` places (kaolin clay
  grass on `#tfc:grass`; red, pink and white kaolin clay by depth on `#tfc:kaolin_clay_replaceable`).
- Drops: each ore and indicator block's loot table is encoded back to JSON and every `minecraft:item` entry is
  collected, so any table shape works.
- Network: payload `firmaveins:veins` (play phase, server to client, optional so vanilla-compatible clients can
  still join), sent from `OnDatapackSyncEvent` on login and after `/reload`. Biome lists are sent once per tag.
  Stock TFC: about 80 KB. The scan is cached until the next `/reload` or server stop.
- Client: the data is kept until logout. If it arrives after EMI has already loaded, EMI is asked to reload
  (`EmiReloadManager`), so pages never go stale.

## For modpack makers

- Client config `config/firmaveins-client.toml`: `show_biome_list` (true), `max_biomes_listed` (16, 0 to 500),
  `field_guide_button` (true), `show_rock_veins` (true; dikes and gravel veins), `hidden_veins` (list of placed
  feature ids).
- Placed-feature tag `#firmaveins:hidden` (empty): hides veins for everyone. With KubeJS:
  `ServerEvents.tags('worldgen/placed_feature', e => e.add('firmaveins:hidden', 'tfc:vein/gravel'))`.
- Block tag `#firmaveins:ore_blocks` (`#c:ores` and the kaolin clays): decides which veins count as ore veins for
  `show_rock_veins`.
- Item tag `#firmaveins:vein_finders` (`#c:tools/propick`): the category's workstations.
- Lang keys for names: `firmaveins.vein.<namespace>.<path>` and `firmaveins.group.<namespace>.<path>` (slashes
  become dots), with a title-case fallback from the id.
- No KubeJS plugin: the mod reads what KubeJS leaves in the registries, so no script API is needed.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1
- TerraFirmaCraft 4.2.16 or newer (required, both sides)
- EMI 1.1 or newer (required on the client; not needed on a dedicated server)
- The mod must be on the server to send the vein data; a client on a server without it shows no vein pages.
