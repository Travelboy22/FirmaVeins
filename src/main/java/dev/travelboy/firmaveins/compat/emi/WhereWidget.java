package dev.travelboy.firmaveins.compat.emi;

import java.util.ArrayList;
import java.util.List;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The hover area of the "Where" lines. Its tooltip shows a fixed head (the full line, the groups) and then the biome
 * list, of which only a window is shown at once when it is long; the mouse wheel moves that window while the tooltip
 * is up. EMI turns recipe pages with the wheel, so the scroll is taken before EMI sees it, and only then.
 */
class WhereWidget extends Widget {
    /** One line of the biome list and how many biomes it names (0 for a dimension heading). */
    record Row(Component text, int biomes) {}

    private static WhereWidget shown;
    private static long shownAt;
    private static boolean listening;

    private final Bounds bounds;
    private final List<Component> head;
    private final List<Row> rows;
    private final int window;
    private int offset;
    private long lastShown;

    /**
     * @param window how many rows of the list are shown at once; a list that fits is shown whole and doesn't scroll
     */
    WhereWidget(int x, int y, int w, int h, List<Component> head, List<Row> rows, int window) {
        this.bounds = new Bounds(x, y, w, h);
        this.head = head;
        this.rows = rows;
        this.window = Math.max(1, window);
        listen();
    }

    private static void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            WhereWidget w = shown;
            // The tooltip is asked for every frame while it is up: a stale one means the mouse has left
            if (w == null || System.nanoTime() - shownAt > 150_000_000L || !w.scrolls()) return;
            double d = e.getScrollDeltaY();
            int step = d == 0 ? 0 : -(int) Math.copySign(Math.max(1, Math.round(Math.abs(d))), d);
            w.offset = Math.max(0, Math.min(w.rows.size() - w.window, w.offset + step));
            e.setCanceled(true);
        });
    }

    boolean scrolls() {
        return rows.size() > window;
    }

    @Override
    public Bounds getBounds() {
        return bounds;
    }

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        // The text is drawn by the recipe; this widget is only the hover area
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        long now = System.nanoTime();
        if (now - lastShown > 300_000_000L) offset = 0; // a new hover starts at the top of the list
        lastShown = now;
        shown = this;
        shownAt = now;
        List<ClientTooltipComponent> out = new ArrayList<>();
        for (Component c : lines()) out.add(ClientTooltipComponent.create(c.getVisualOrderText()));
        return out;
    }

    /** The tooltip's lines for the current scroll position. */
    List<Component> lines() {
        List<Component> out = new ArrayList<>(head);
        if (!scrolls()) {
            rows.forEach(r -> out.add(r.text()));
            return out;
        }
        int above = 0, below = 0;
        for (int i = 0; i < offset; i++) above += rows.get(i).biomes();
        for (int i = offset + window; i < rows.size(); i++) below += rows.get(i).biomes();
        // Keep the heading of the dimension the window starts in
        if (rows.get(offset).biomes() > 0) {
            for (int i = offset - 1; i >= 0; i--) {
                if (rows.get(i).biomes() == 0) {
                    out.add(rows.get(i).text());
                    break;
                }
            }
        }
        if (above > 0) out.add(Component.translatable("firmaveins.where.above", above).withStyle(ChatFormatting.DARK_GRAY));
        for (int i = offset; i < offset + window; i++) out.add(rows.get(i).text());
        if (below > 0) out.add(Component.translatable("firmaveins.where.more", below).withStyle(ChatFormatting.DARK_GRAY));
        out.add(Component.translatable("firmaveins.where.scroll").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        return out;
    }
}
