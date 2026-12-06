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
