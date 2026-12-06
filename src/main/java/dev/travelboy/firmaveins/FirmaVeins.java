package dev.travelboy.firmaveins;

import com.mojang.logging.LogUtils;
import dev.travelboy.firmaveins.client.ClientVeinData;
import dev.travelboy.firmaveins.config.FirmaVeinsConfig;
import dev.travelboy.firmaveins.data.VeinScanner;
import dev.travelboy.firmaveins.network.VeinSyncPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * Entry point of Firma Veins for EMI.
 *
 * <p>How the pieces fit together:
 * <ol>
 *   <li>The server reads every TFC vein from its worldgen registries ({@link VeinScanner}): the vein configs through
 *   TFC's own parsed records, the biomes that place each vein, and the drops of each ore block from its loot table.
 *   Worldgen data never reaches the client in vanilla, so this has to happen on the server.</li>
 *   <li>{@link VeinSyncPayload} sends that list to each player on login and to everyone after {@code /reload}
 *   ({@link OnDatapackSyncEvent}).</li>
 *   <li>The client keeps it in {@link ClientVeinData}; the EMI plugin ({@code compat.emi}) turns each vein into an
 *   "Ore Vein" page, and asks EMI to rebuild when new data arrives after EMI already loaded.</li>
 * </ol>
 * The payload is optional, so players without the mod can still join a server that has it, and a client with the
 * mod on a server without it simply shows no vein pages.
 */
@Mod(FirmaVeins.MOD_ID)
public class FirmaVeins {
    public static final String MOD_ID = "firmaveins";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FirmaVeins(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, FirmaVeinsConfig.CLIENT_SPEC);
        modBus.addListener(FirmaVeins::registerPayloads);

        NeoForge.EVENT_BUS.addListener(FirmaVeins::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(FirmaVeins::onServerStopped);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> FirmaVeinsCommand.register(e.getDispatcher()));
        if (FMLEnvironment.dist == Dist.CLIENT) ClientVeinData.init();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // optional(): vanilla-compatible, a client without the mod can still connect
        event.registrar("2").optional().playToClient(VeinSyncPayload.TYPE, VeinSyncPayload.STREAM_CODEC,
            (payload, context) -> ClientVeinData.receive(payload));
    }

    /** Fires for a joining player (player set) and after /reload (player null): send the current vein list. */
    private static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) VeinScanner.invalidate();
        VeinSyncPayload payload = VeinScanner.payload(event.getPlayerList().getServer());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        VeinScanner.invalidate();
    }
}
