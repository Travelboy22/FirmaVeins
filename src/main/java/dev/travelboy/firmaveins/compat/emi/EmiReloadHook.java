package dev.travelboy.firmaveins.compat.emi;

import dev.emi.emi.runtime.EmiReloadManager;
import dev.travelboy.firmaveins.client.ClientVeinData;

/**
 * Rebuilds EMI when vein data arrives after EMI already read the old data (a late login payload, or /reload).
 * Kept in its own class so EMI classes are only loaded when EMI is installed.
 *
 * <p>Uses EMI's runtime reload manager, which is not part of its API package; if a future EMI moves it, the
 * failure is caught and the pages update on the next normal EMI reload instead.
 */
public final class EmiReloadHook {
    private EmiReloadHook() {}

    public static void onNewData() {
        try {
            // status 0: EMI has not started loading yet. A build from before this session began is the last world's:
            // EMI rebuilds on its own when a world is joined, so asking here as well would build twice on a rejoin.
            int built = FirmaVeinsEmiPlugin.builtVersion();
            if (EmiReloadManager.getStatus() != 0 && built >= ClientVeinData.sessionStart()
                    && built != ClientVeinData.version()) {
                EmiReloadManager.reload();
            }
        } catch (LinkageError e) {
            dev.travelboy.firmaveins.FirmaVeins.LOGGER.warn("Firma Veins: could not ask EMI to reload: {}", e.toString());
        }
    }
}
