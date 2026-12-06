package dev.travelboy.firmaveins.client;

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
    private static volatile VeinSyncPayload data = new VeinSyncPayload(List.of(), Map.of());
    private static volatile int version;

    private ClientVeinData() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            data = new VeinSyncPayload(List.of(), Map.of());
            version++;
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

    public static int version() {
        return version;
    }
}
