package dev.travelboy.firmaveins.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.network.VeinSyncPayload;
import net.dries007.tfc.common.TFCTags;
import net.dries007.tfc.common.blocks.TFCBlocks;
import net.dries007.tfc.util.collections.IWeighted;
import net.dries007.tfc.world.feature.vein.ClusterVeinConfig;
import net.dries007.tfc.world.feature.vein.DiscVeinConfig;
import net.dries007.tfc.world.feature.vein.IVeinConfig;
import net.dries007.tfc.world.feature.vein.KaolinDiscVeinFeature;
import net.dries007.tfc.world.feature.vein.PipeVeinConfig;
import net.dries007.tfc.world.feature.vein.VeinConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Builds the vein list on the server.
 *
 * <p>A vein is any placed feature whose configured feature uses one of TFC's vein configs ({@link IVeinConfig}:
 * cluster, disc, pipe and kaolin disc veins, and any addon feature that reuses them) and that at least one biome
 * places. A vein a pack has taken out of every biome's feature tags no longer generates, so it is not listed.
 * Veins in the placed-feature tag {@code #firmaveins:hidden} are left out on purpose.
 *
 * <p>The result is cached until the next {@code /reload} or server stop, since scanning reads every ore block's
 * loot table.
 */
public final class VeinScanner {
    /** Placed-feature tag: veins listed here get no EMI page. Empty by default. */
    public static final TagKey<PlacedFeature> HIDDEN = TagKey.create(Registries.PLACED_FEATURE, FirmaVeins.id("hidden"));

    private static VeinSyncPayload cached;

    private VeinScanner() {}

    public static synchronized void invalidate() {
        cached = null;
    }

    public static synchronized VeinSyncPayload payload(MinecraftServer server) {
        if (cached == null) {
            cached = scan(server);
            FirmaVeins.LOGGER.info("Firma Veins: found {} ore veins to show in EMI", cached.veins().size());
        }
        return cached;
    }

    public static VeinSyncPayload scan(MinecraftServer server) {
        RegistryAccess access = server.registryAccess();
        Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);

        // Which biomes place which vein, and through which placed-feature tag
        Map<ResourceLocation, Holder<PlacedFeature>> veinHolders = new TreeMap<>();
        Map<ResourceLocation, Set<ResourceLocation>> groupBiomes = new TreeMap<>();
        Map<ResourceLocation, Set<ResourceLocation>> veinGroups = new HashMap<>();
        Map<ResourceLocation, Set<ResourceLocation>> veinDirect = new HashMap<>();
        for (Map.Entry<ResourceKey<Biome>, Biome> biome : biomes.entrySet()) {
            ResourceLocation biomeId = biome.getKey().location();
            // What the biome really places: NeoForge's biome modifiers rebuild these lists as plain holder lists,
            // so placed-feature tags are no longer visible here
            Map<ResourceLocation, Holder<PlacedFeature>> placedHere = new LinkedHashMap<>();
            for (HolderSet<PlacedFeature> set : biome.getValue().getGenerationSettings().features()) {
                for (Holder<PlacedFeature> holder : set) {
                    Optional<ResourceKey<PlacedFeature>> key = holder.unwrapKey();
                    if (key.isEmpty() || !isVein(holder.value()) || holder.is(HIDDEN)) continue;
                    placedHere.put(key.get().location(), holder);
                }
            }
            // ...and through which tags, from the biome as loaded from data, before modifiers
            Set<ResourceLocation> viaTag = new LinkedHashSet<>();
            for (HolderSet<PlacedFeature> set : biome.getValue().modifiableBiomeInfo().getOriginalBiomeInfo().generationSettings().features()) {
                Optional<TagKey<PlacedFeature>> tag = set.unwrapKey();
                if (tag.isEmpty()) continue;
                ResourceLocation tagId = tag.get().location();
                for (Holder<PlacedFeature> holder : set) {
                    Optional<ResourceKey<PlacedFeature>> key = holder.unwrapKey();
                    if (key.isEmpty() || !placedHere.containsKey(key.get().location())) continue;
                    ResourceLocation veinId = key.get().location();
                    groupBiomes.computeIfAbsent(tagId, k -> new TreeSet<>()).add(biomeId);
                    veinGroups.computeIfAbsent(veinId, k -> new TreeSet<>()).add(tagId);
                    viaTag.add(veinId);
                }
            }
            placedHere.forEach((veinId, holder) -> {
                veinHolders.put(veinId, holder);
                if (!viaTag.contains(veinId)) veinDirect.computeIfAbsent(veinId, k -> new TreeSet<>()).add(biomeId);
            });
        }

        Map<Block, List<ResourceLocation>> dropCache = new HashMap<>();
        List<VeinInfo> veins = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Holder<PlacedFeature>> e : veinHolders.entrySet()) {
            try {
                veins.add(build(server, e.getKey(), e.getValue().value().feature().value(),
                    List.copyOf(veinGroups.getOrDefault(e.getKey(), Set.of())),
                    List.copyOf(veinDirect.getOrDefault(e.getKey(), Set.of())), dropCache));
            } catch (RuntimeException ex) {
                FirmaVeins.LOGGER.warn("Firma Veins: skipped vein {}: {}", e.getKey(), ex.toString());
            }
        }

        Map<ResourceLocation, List<ResourceLocation>> groups = new LinkedHashMap<>();
        groupBiomes.forEach((k, v) -> groups.put(k, List.copyOf(v)));
        return new VeinSyncPayload(veins, groups, dimensionBiomes(server, groupBiomes, veinDirect));
    }

    /**
     * For each loaded dimension, the vein biomes its biome source can produce. Biomes are data and belong to no
     * dimension by themselves; this is what tells the Nether's veins (Beneath) apart from the overworld's.
     */
    private static Map<ResourceLocation, List<ResourceLocation>> dimensionBiomes(MinecraftServer server,
            Map<ResourceLocation, Set<ResourceLocation>> groupBiomes, Map<ResourceLocation, Set<ResourceLocation>> veinDirect) {
        Set<ResourceLocation> veinBiomes = new LinkedHashSet<>();
        groupBiomes.values().forEach(veinBiomes::addAll);
        veinDirect.values().forEach(veinBiomes::addAll);
        Map<ResourceLocation, List<ResourceLocation>> out = new LinkedHashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            Set<ResourceLocation> here = new TreeSet<>();
            for (Holder<Biome> biome : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
                biome.unwrapKey().map(ResourceKey::location).filter(veinBiomes::contains).ifPresent(here::add);
            }
            if (!here.isEmpty()) out.put(level.dimension().location(), List.copyOf(here));
        }
        return out;
    }

    private static boolean isVein(PlacedFeature placed) {
        return placed.feature().value().config() instanceof IVeinConfig;
    }

    private static VeinInfo build(MinecraftServer server, ResourceLocation id, ConfiguredFeature<?, ?> feature,
                                  List<ResourceLocation> groups, List<ResourceLocation> directBiomes,
                                  Map<Block, List<ResourceLocation>> dropCache) {
        IVeinConfig veinConfig = (IVeinConfig) feature.config();
        VeinConfig c = veinConfig.config();

        String shape = "other";
        int size = 0, height = 0, radius = 0;
        int[] skew = new int[0], slant = new int[0];
        if (veinConfig instanceof ClusterVeinConfig cluster) {
            shape = "cluster";
            size = cluster.size();
        } else if (veinConfig instanceof DiscVeinConfig disc) {
            shape = feature.feature() instanceof KaolinDiscVeinFeature ? "kaolin" : "disc";
            size = disc.size();
            height = disc.height();
        } else if (veinConfig instanceof PipeVeinConfig pipe) {
            shape = "pipe";
            height = pipe.height();
            radius = pipe.radius();
            skew = new int[] {pipe.minSkew(), pipe.maxSkew()};
            slant = new int[] {pipe.minSlant(), pipe.maxSlant()};
        }

        List<VeinInfo.Host> hosts = new ArrayList<>();
        if ("kaolin".equals(shape)) {
            hosts.addAll(kaolinHosts());
        } else {
            c.states().forEach((rock, ores) -> hosts.add(new VeinInfo.Host(blockId(rock), weighted(ores))));
            hosts.sort(Comparator.comparing(h -> h.rock().toString()));
        }

        VeinInfo.Indicator indicator = c.indicator().map(ind -> new VeinInfo.Indicator(ind.rarity(), ind.depth(),
            ind.undergroundRarity(), ind.undergroundCount(), weighted(ind.states()))).orElse(null);

        // Loot of every ore and indicator block, so EMI can also link the dropped items to this page
        Map<ResourceLocation, List<ResourceLocation>> drops = new LinkedHashMap<>();
        Set<ResourceLocation> placedBlocks = new LinkedHashSet<>();
        hosts.forEach(h -> h.ores().forEach(w -> placedBlocks.add(w.block())));
        if (indicator != null) indicator.blocks().forEach(w -> placedBlocks.add(w.block()));
        for (ResourceLocation blockId : placedBlocks) {
            Block block = BuiltInRegistries.BLOCK.get(blockId);
            List<ResourceLocation> items = dropCache.computeIfAbsent(block, b -> lootItems(server, b));
            if (!items.isEmpty()) drops.put(blockId, items);
        }

        return new VeinInfo(id, shape, c.rarity(), c.density(), c.minY(), c.maxY(), c.projectToSurface(), c.nearLava(),
            size, height, radius, skew, slant, hosts, indicator, groups, directBiomes, drops);
    }

    /**
     * TFC stores weights cumulatively (35, 75, 100 for 35/40/25), keyed by running total. Turn them back into each
     * entry's own weight and merge entries for the same block.
     */
    private static List<VeinInfo.WeightedBlock> weighted(IWeighted<BlockState> states) {
        List<Pair<BlockState, Double>> values = new ArrayList<>(states.weightedValues());
        values.sort(Comparator.comparingDouble(Pair::getSecond));
        Map<ResourceLocation, Float> merged = new LinkedHashMap<>();
        double previous = 0;
        for (Pair<BlockState, Double> p : values) {
            double own = p.getSecond() - previous;
            previous = p.getSecond();
            merged.merge(blockId(p.getFirst().getBlock()), (float) own, Float::sum);
        }
        List<VeinInfo.WeightedBlock> out = new ArrayList<>();
        merged.forEach((block, weight) -> out.add(new VeinInfo.WeightedBlock(block, weight)));
        return out;
    }

    /**
     * Kaolin discs have no block list in their config: TFC's KaolinDiscVeinFeature turns grass into kaolin clay
     * grass and anything in {@code #tfc:kaolin_clay_replaceable} into red, pink or white kaolin clay, by depth
     * (red at the top, pink below, white at the bottom).
     */
    private static List<VeinInfo.Host> kaolinHosts() {
        List<VeinInfo.Host> hosts = new ArrayList<>();
        List<VeinInfo.WeightedBlock> grass = List.of(new VeinInfo.WeightedBlock(blockId(TFCBlocks.KAOLIN_CLAY_GRASS.get()), 1f));
        List<VeinInfo.WeightedBlock> clay = List.of(
            new VeinInfo.WeightedBlock(blockId(TFCBlocks.RED_KAOLIN_CLAY.get()), VeinInfo.BY_DEPTH),
            new VeinInfo.WeightedBlock(blockId(TFCBlocks.PINK_KAOLIN_CLAY.get()), VeinInfo.BY_DEPTH),
            new VeinInfo.WeightedBlock(blockId(TFCBlocks.WHITE_KAOLIN_CLAY.get()), VeinInfo.BY_DEPTH));
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        BuiltInRegistries.BLOCK.getTag(TFCTags.Blocks.GRASS).ifPresent(set -> set.forEach(h -> {
            if (seen.add(blockId(h.value()))) hosts.add(new VeinInfo.Host(blockId(h.value()), grass));
        }));
        BuiltInRegistries.BLOCK.getTag(TFCTags.Blocks.KAOLIN_CLAY_REPLACEABLE).ifPresent(set -> set.forEach(h -> {
            if (seen.add(blockId(h.value()))) hosts.add(new VeinInfo.Host(blockId(h.value()), clay));
        }));
        return hosts;
    }

    /**
     * Items a block's loot table can drop, other than the block itself. The table is encoded back to JSON and every
     * {@code minecraft:item} entry's name is collected, which works for any table shape (alternatives, conditions,
     * nested pools) without touching private fields.
     */
    private static List<ResourceLocation> lootItems(MinecraftServer server, Block block) {
        LootTable table = server.reloadableRegistries().getLootTable(block.getLootTable());
        if (table == LootTable.EMPTY) return List.of();
        Optional<JsonElement> json = LootTable.DIRECT_CODEC
            .encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), table).result();
        if (json.isEmpty()) return List.of();
        Set<ResourceLocation> items = new LinkedHashSet<>();
        collectItems(json.get(), items);
        ResourceLocation self = BuiltInRegistries.ITEM.getKey(block.asItem());
        items.remove(self);
        items.removeIf(i -> !BuiltInRegistries.ITEM.containsKey(i));
        return List.copyOf(items);
    }

    private static void collectItems(JsonElement json, Set<ResourceLocation> out) {
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(e -> collectItems(e, out));
        } else if (json.isJsonObject()) {
            var obj = json.getAsJsonObject();
            if (obj.has("type") && obj.get("type").isJsonPrimitive() && "minecraft:item".equals(obj.get("type").getAsString())
                && obj.has("name") && obj.get("name").isJsonPrimitive()) {
                ResourceLocation id = ResourceLocation.tryParse(obj.get("name").getAsString());
                if (id != null) out.add(id);
            }
            obj.entrySet().forEach(e -> collectItems(e.getValue(), out));
        }
    }

    private static ResourceLocation blockId(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }
}
