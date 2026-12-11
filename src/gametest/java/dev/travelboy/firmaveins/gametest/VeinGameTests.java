package dev.travelboy.firmaveins.gametest;

import java.util.List;

import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.data.VeinInfo;
import dev.travelboy.firmaveins.data.VeinScanner;
import dev.travelboy.firmaveins.network.VeinSyncPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Dev-only tests (not in the mod jar): the server scan against stock TFC 4.2.16's vein data, and the network
 * round trip. Run with {@code gradlew runGameTestServer}.
 */
@GameTestHolder(FirmaVeins.MOD_ID)
@PrefixGameTestTemplate(false)
public class VeinGameTests {
    private static final String T = "empty";

    private static VeinSyncPayload scan(GameTestHelper h) {
        return VeinScanner.scan(h.getLevel().getServer());
    }

    private static VeinInfo vein(GameTestHelper h, VeinSyncPayload p, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("tfc", path);
        return p.veins().stream().filter(v -> v.id().equals(id)).findFirst()
            .orElseThrow(() -> new AssertionError("missing vein " + id));
    }

    private static float share(VeinInfo.Host host, String block) {
        float total = 0, own = 0;
        for (VeinInfo.WeightedBlock w : host.ores()) {
            total += w.weight();
            if (w.block().toString().equals(block)) own = w.weight();
        }
        return own / total;
    }

    @GameTest(template = T)
    public static void stockTfcHas52Veins(GameTestHelper h) {
        VeinSyncPayload p = scan(h);
        h.assertTrue(p.veins().size() == 52, "expected the 52 veins of TFC 4.2.16, got " + p.veins().size());
        long clusters = p.veins().stream().filter(v -> v.shape().equals("cluster")).count();
        long discs = p.veins().stream().filter(v -> v.shape().equals("disc")).count();
        long pipes = p.veins().stream().filter(v -> v.shape().equals("pipe")).count();
        long kaolin = p.veins().stream().filter(v -> v.shape().equals("kaolin")).count();
        h.assertTrue(clusters == 33 && discs == 13 && pipes == 5 && kaolin == 1,
            "shapes 33/13/5/1, got " + clusters + "/" + discs + "/" + pipes + "/" + kaolin);
        h.succeed();
    }

    /**
     * Every TFC vein against its own JSON file, as the server's resource manager loads it: rarity, density, y range,
     * size, height, radius, near_lava, surface projection, every host rock with its ores and weights, and the
     * indicator. This is what each EMI page is built from.
     */
    @GameTest(template = T)
    public static void everyTfcVeinMatchesItsJson(GameTestHelper h) {
        VeinSyncPayload p = scan(h);
        var resources = h.getLevel().getServer().getResourceManager()
            .listResources("worldgen/configured_feature/vein", rl -> rl.getNamespace().equals("tfc") && rl.getPath().endsWith(".json"));
        java.util.List<String> problems = new java.util.ArrayList<>();
        int checked = 0;
        for (var entry : resources.entrySet()) {
            String path = entry.getKey().getPath();
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
            com.google.gson.JsonObject c;
            try (var reader = entry.getValue().openAsReader()) {
                c = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("config");
            } catch (Exception e) {
                problems.add(name + ": unreadable " + e);
                continue;
            }
            VeinInfo v = p.veins().stream().filter(x -> x.id().getPath().equals("vein/" + name)).findFirst().orElse(null);
            if (v == null) { problems.add(name + ": no vein"); continue; }
            checked++;
            check(problems, name, "rarity", c.get("rarity").getAsInt(), v.rarity());
            if (c.has("density")) check(problems, name, "density", Math.round(c.get("density").getAsFloat() * 1000), Math.round(v.density() * 1000));
            check(problems, name, "min_y", c.get("min_y").getAsInt(), v.minY());
            check(problems, name, "max_y", c.get("max_y").getAsInt(), v.maxY());
            check(problems, name, "near_lava", c.has("near_lava") && c.get("near_lava").getAsBoolean() ? 1 : 0, v.nearLava() ? 1 : 0);
            check(problems, name, "project", c.has("project") && c.get("project").getAsBoolean() ? 1 : 0, v.projected() ? 1 : 0);
            if (c.has("size")) check(problems, name, "size", c.get("size").getAsInt(), v.size());
            if (c.has("height")) check(problems, name, "height", c.get("height").getAsInt(), v.height());
            if (c.has("radius")) check(problems, name, "radius", c.get("radius").getAsInt(), v.radius());
            // Hosts: each replaced block gets the "with" list, weights relative (default 1)
            int hostCount = 0;
            for (var b : c.getAsJsonArray("blocks")) {
                var with = b.getAsJsonObject().getAsJsonArray("with");
                java.util.Map<String, Float> expected = new java.util.LinkedHashMap<>();
                float total = 0;
                for (var w : with) {
                    float weight = w.getAsJsonObject().has("weight") ? w.getAsJsonObject().get("weight").getAsFloat() : 1f;
                    expected.merge(w.getAsJsonObject().get("block").getAsString(), weight, Float::sum);
                    total += weight;
                }
                for (var r : b.getAsJsonObject().getAsJsonArray("replace")) {
                    hostCount++;
                    String rock = r.getAsString();
                    VeinInfo.Host host = v.hosts().stream().filter(x -> x.rock().toString().equals(rock)).findFirst().orElse(null);
                    if (host == null) { problems.add(name + ": missing host " + rock); continue; }
                    float hostTotal = 0;
                    for (VeinInfo.WeightedBlock w : host.ores()) hostTotal += w.weight();
                    for (var e : expected.entrySet()) {
                        float got = 0;
                        for (VeinInfo.WeightedBlock w : host.ores()) if (w.block().toString().equals(e.getKey())) got = w.weight() / hostTotal;
                        if (Math.abs(got - e.getValue() / total) > 1e-3) problems.add(name + ": " + rock + " -> " + e.getKey() + " share " + got);
                    }
                    if (host.ores().size() != expected.size()) problems.add(name + ": " + rock + " has " + host.ores().size() + " ores");
                }
            }
            if (!"kaolin".equals(v.shape())) check(problems, name, "hosts", hostCount, v.hosts().size());
            if (c.has("indicator")) {
                var ind = c.getAsJsonObject("indicator");
                if (v.indicator() == null) problems.add(name + ": no indicator");
                else {
                    check(problems, name, "indicator rarity", ind.get("rarity").getAsInt(), v.indicator().rarity());
                    check(problems, name, "indicator depth", ind.get("depth").getAsInt(), v.indicator().depth());
                    String block = ind.getAsJsonArray("blocks").get(0).getAsJsonObject().get("block").getAsString();
                    if (v.indicator().blocks().stream().noneMatch(w -> w.block().toString().equals(block))) problems.add(name + ": indicator block " + block);
                }
            } else if (v.indicator() != null) {
                problems.add(name + ": unexpected indicator");
            }
        }
        FirmaVeins.LOGGER.info("Firma Veins test: checked {} TFC veins against their JSON, {} problems", checked, problems.size());
        problems.forEach(x -> FirmaVeins.LOGGER.error("Firma Veins test: {}", x));
        h.assertTrue(checked == 52, "52 vein files checked, got " + checked);
        h.assertTrue(problems.isEmpty(), problems.size() + " mismatches, first: " + (problems.isEmpty() ? "" : problems.get(0)));
        h.succeed();
    }

    private static void check(java.util.List<String> problems, String vein, String field, int expected, int got) {
        if (expected != got) problems.add(vein + ": " + field + " expected " + expected + " got " + got);
    }

    @GameTest(template = T)
    public static void montaneHematiteMatchesJson(GameTestHelper h) {
        VeinInfo v = vein(h, scan(h), "vein/montane_hematite");
        h.assertTrue(v.shape().equals("cluster") && v.rarity() == 25 && Math.abs(v.density() - 0.4f) < 1e-4
            && v.minY() == 90 && v.maxY() == 250 && v.size() == 20, "numbers: " + v);
        h.assertTrue(v.hosts().size() == 4, "4 host rocks, got " + v.hosts().size());
        VeinInfo.Host basalt = v.hosts().stream().filter(x -> x.rock().getPath().equals("rock/raw/basalt")).findFirst().orElseThrow();
        h.assertTrue(Math.abs(share(basalt, "tfc:ore/poor_hematite/basalt") - 0.35f) < 1e-3
            && Math.abs(share(basalt, "tfc:ore/normal_hematite/basalt") - 0.40f) < 1e-3
            && Math.abs(share(basalt, "tfc:ore/rich_hematite/basalt") - 0.25f) < 1e-3, "grades 35/40/25: " + basalt);
        h.assertTrue(v.indicator() != null && v.indicator().rarity() == 24 && v.indicator().depth() == 35
            && v.indicator().blocks().get(0).block().toString().equals("tfc:ore/small_hematite"), "indicator: " + v.indicator());
        h.assertTrue(v.groups().contains(ResourceLocation.fromNamespaceAndPath("tfc", "in_biome/veins/montane")), "montane group");
        List<ResourceLocation> drops = v.drops().get(ResourceLocation.parse("tfc:ore/rich_hematite/basalt"));
        h.assertTrue(drops != null && drops.contains(ResourceLocation.parse("tfc:ore/rich_hematite")), "rich hematite drops: " + drops);
        h.succeed();
    }

    @GameTest(template = T)
    public static void emeraldPipeAndKaolin(GameTestHelper h) {
        VeinSyncPayload p = scan(h);
        VeinInfo e = vein(h, p, "vein/emerald");
        h.assertTrue(e.shape().equals("pipe") && e.rarity() == 80 && e.height() == 60 && e.radius() == 5
            && e.skew()[0] == 5 && e.skew()[1] == 13 && e.slant()[0] == 0 && e.slant()[1] == 2
            && e.minY() == -64 && e.maxY() == 100, "emerald: " + e);
        VeinInfo k = vein(h, p, "vein/kaolin_disc");
        h.assertTrue(k.shape().equals("kaolin") && k.projected() && k.minY() == -7 && k.maxY() == 1 && !k.hosts().isEmpty(),
            "kaolin: " + k);
        VeinInfo s = vein(h, p, "vein/sulfur");
        h.assertTrue(s.nearLava(), "sulfur is near lava only");
        h.succeed();
    }

    @GameTest(template = T)
    public static void dimensionsComeFromLoadedLevels(GameTestHelper h) {
        VeinSyncPayload p = scan(h);
        java.util.Set<ResourceLocation> levels = new java.util.HashSet<>();
        h.getLevel().getServer().getAllLevels().forEach(l -> levels.add(l.dimension().location()));
        h.assertTrue(levels.containsAll(p.dimensionBiomes().keySet()), "dimensions " + p.dimensionBiomes().keySet() + " within " + levels);
        java.util.Set<ResourceLocation> veinBiomes = new java.util.HashSet<>();
        p.groupBiomes().values().forEach(veinBiomes::addAll);
        p.veins().forEach(v -> veinBiomes.addAll(v.directBiomes()));
        p.dimensionBiomes().values().forEach(list -> h.assertTrue(veinBiomes.containsAll(list), "only vein biomes are sent"));
        FirmaVeins.LOGGER.info("Firma Veins test: vein biomes by dimension {}", p.dimensionBiomes().keySet());
        h.succeed();
    }

    @GameTest(template = T)
    public static void payloadRoundTrip(GameTestHelper h) {
        VeinSyncPayload p = scan(h);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        VeinSyncPayload.STREAM_CODEC.encode(buf, p);
        int bytes = buf.readableBytes();
        VeinSyncPayload back = VeinSyncPayload.STREAM_CODEC.decode(buf);
        h.assertTrue(back.veins().size() == p.veins().size() && back.groupBiomes().equals(p.groupBiomes())
            && back.dimensionBiomes().equals(p.dimensionBiomes()), "round trip");
        h.assertTrue(back.veins().get(0).hosts().equals(p.veins().get(0).hosts()), "hosts survive");
        h.assertTrue(bytes < 1_000_000, "payload under 1 MB, got " + bytes);
        FirmaVeins.LOGGER.info("Firma Veins test: payload is {} bytes", bytes);
        h.succeed();
    }
}
