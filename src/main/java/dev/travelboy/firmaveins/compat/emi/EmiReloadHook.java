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
            // status 0: EMI has not started loading for this world yet and will read the new data itself
            if (EmiReloadManager.getStatus() != 0 && FirmaVeinsEmiPlugin.builtVersion() != ClientVeinData.version()) {
                EmiReloadManager.reload();
            }
        } catch (LinkageError e) {
            dev.travelboy.firmaveins.FirmaVeins.LOGGER.warn("Firma Veins: could not ask EMI to reload: {}", e.toString());
        }
    }
}
