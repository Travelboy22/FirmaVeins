package dev.travelboy.firmaveins.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.data.VeinInfo;
import dev.travelboy.firmaveins.network.VeinSyncPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client copy of the server's vein list. Replaced by every {@link VeinSyncPayload} and cleared on logout.
 *
 * <p>EMI builds its recipes on its own reload thread, which may run before or after the payload arrives. Each new
 * payload bumps {@link #version()}; the EMI plugin records which version it built from, and if EMI already started
 * loading with an older one, {@code EmiReloadHook} asks it to rebuild.
 */
public final class ClientVeinData {
    private static volatile VeinSyncPayload data = VeinSyncPayload.EMPTY;
    private static volatile int version;
    /** {@link #version} when this world or server session began; EMI builds from before it belong to an old world. */
    private static volatile int sessionStart;

    private ClientVeinData() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            data = VeinSyncPayload.EMPTY;
            version++;
            sessionStart = version;
        });
    }

    public static void receive(VeinSyncPayload payload) {
        data = payload;
        version++;
        FirmaVeins.LOGGER.debug("Firma Veins: received {} veins from the server", payload.veins().size());
        if (ModList.get().isLoaded("emi")) dev.travelboy.firmaveins.compat.emi.EmiReloadHook.onNewData();
    }

    public static List<VeinInfo> veins() {
        return data.veins();
    }

    /** Biomes that use a placed-feature tag; empty when no biome uses it. */
    public static List<ResourceLocation> biomesOf(ResourceLocation group) {
        return data.groupBiomes().getOrDefault(group, List.of());
    }

    /**
     * The dimensions each of these biomes generates in, in the server's dimension order, each with the biomes of the
     * list it holds. Biomes no dimension produces are left out.
     */
    public static Map<ResourceLocation, List<ResourceLocation>> byDimension(Collection<ResourceLocation> biomes) {
        Map<ResourceLocation, List<ResourceLocation>> out = new LinkedHashMap<>();
        data.dimensionBiomes().forEach((dimension, inDimension) -> {
            List<ResourceLocation> here = new ArrayList<>();
            for (ResourceLocation biome : biomes) if (inDimension.contains(biome)) here.add(biome);
            if (!here.isEmpty()) out.put(dimension, here);
        });
        return out;
    }

    public static int version() {
        return version;
    }

    public static int sessionStart() {
        return sessionStart;
    }
}
