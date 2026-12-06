package dev.travelboy.firmaveins;

import java.util.Locale;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.travelboy.firmaveins.data.VeinInfo;
import dev.travelboy.firmaveins.data.VeinScanner;
import dev.travelboy.firmaveins.network.VeinSyncPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /firmaveins list [filter]}: prints the veins the server found, one line each, with the numbers the EMI
 * page shows. For pack makers checking a datapack or KubeJS change, and for testing (stock TFC 4.2.16 has 52).
 * Needs permission level 2.
 */
final class FirmaVeinsCommand {
    private FirmaVeinsCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(FirmaVeins.MOD_ID)
            .requires(s -> s.hasPermission(2))
            .then(Commands.literal("list")
                .executes(c -> list(c, ""))
                .then(Commands.argument("filter", StringArgumentType.greedyString())
                    .executes(c -> list(c, StringArgumentType.getString(c, "filter"))))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx, String filter) {
        VeinSyncPayload payload = VeinScanner.payload(ctx.getSource().getServer());
        String f = filter.toLowerCase(Locale.ROOT);
        int shown = 0;
        for (VeinInfo v : payload.veins()) {
            if (!f.isEmpty() && !v.id().toString().contains(f)) continue;
            shown++;
            String line = String.format(Locale.ROOT, "%s: %s, 1 in %d chunks, density %d%%, y %d to %d%s, %d rocks, groups %s",
                v.id(), v.shape(), v.rarity(), Math.round(v.density() * 100), v.minY(), v.maxY(),
                v.projected() ? " (from surface)" : "", v.hosts().size(), v.groups());
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        int total = shown;
        ctx.getSource().sendSuccess(() -> Component.literal(total + " of " + payload.veins().size() + " veins"), false);
        return total;
    }
}
