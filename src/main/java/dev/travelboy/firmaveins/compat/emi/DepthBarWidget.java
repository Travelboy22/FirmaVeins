package dev.travelboy.firmaveins.compat.emi;

import java.util.List;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.travelboy.firmaveins.data.VeinInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

/**
 * A vertical bar for the world's full height with the vein's y range filled in, and a blue mark at sea level.
 * The world's limits and sea level are read from the current level when drawn (TFC worlds: y -64 to 320, sea 63).
 * Veins placed relative to the surface get a band at sea level instead, as their real height depends on the
 * terrain.
 */
class DepthBarWidget extends Widget {
    private static final int BORDER = 0xFF373737, BACK = 0xFF8B8B8B, VEIN = 0xFFE0A030, SEA = 0xFF3F76E4;
    private final int x, y, w, h;
    private final VeinInfo vein;

    DepthBarWidget(int x, int y, int w, int h, VeinInfo vein) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.vein = vein;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(x, y, w, h);
    }

    private int minWorld() {
        var level = Minecraft.getInstance().level;
        return Math.min(level != null ? level.getMinBuildHeight() : -64, vein.projected() ? 0 : vein.minY());
    }

    private int maxWorld() {
        var level = Minecraft.getInstance().level;
        return Math.max(level != null ? level.getMaxBuildHeight() : 320, vein.projected() ? 0 : vein.maxY());
    }

    private int seaLevel() {
        var level = Minecraft.getInstance().level;
        return level != null ? level.getSeaLevel() : 63;
    }

    /** Screen row for a world y: top of the bar is the build limit. */
    private int rowOf(int worldY) {
        int min = minWorld(), max = maxWorld();
        float t = (worldY - min) / (float) Math.max(1, max - min);
        return y + h - 1 - Math.round(t * (h - 2));
    }

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        draw.fill(x, y, x + w, y + h, BORDER);
        draw.fill(x + 1, y + 1, x + w - 1, y + h - 1, BACK);
        int lo, hi;
        if (vein.projected()) {
            lo = seaLevel() + vein.minY();
            hi = seaLevel() + vein.maxY();
        } else {
            lo = vein.minY();
            hi = vein.maxY();
        }
        int top = Math.max(y + 1, rowOf(hi)), bottom = Math.min(y + h - 1, rowOf(lo) + 1);
        if (bottom <= top) bottom = top + 1;
        draw.fill(x + 1, top, x + w - 1, bottom, VEIN);
        int sea = rowOf(seaLevel());
        draw.fill(x, sea, x + w, sea + 1, SEA);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        Component range = vein.projected()
            ? Component.translatable("firmaveins.depth_bar.projected", vein.minY(), vein.maxY())
            : Component.translatable("firmaveins.depth_bar.range", vein.minY(), vein.maxY());
        return List.of(
            ClientTooltipComponent.create(range.getVisualOrderText()),
            ClientTooltipComponent.create(Component.translatable("firmaveins.depth_bar.world", minWorld(), maxWorld(), seaLevel())
                .withStyle(ChatFormatting.GRAY).getVisualOrderText()));
    }
}
