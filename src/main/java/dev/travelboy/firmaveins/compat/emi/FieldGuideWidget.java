package dev.travelboy.firmaveins.compat.emi;

import java.util.List;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * A small Field Guide icon on a vein page. Clicking it opens TFC's Field Guide (a Patchouli book) at the page about
 * this ore. TFC requires Patchouli, so the API is always there.
 */
class FieldGuideWidget extends Widget {
    private final int x, y;
    private final String anchor;
    private ItemStack icon;

    FieldGuideWidget(int x, int y, String anchor) {
        this.x = x;
        this.y = y;
        this.anchor = anchor;
    }

    @Override
    public Bounds getBounds() {
        return new Bounds(x, y, 16, 16);
    }

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        if (icon == null) icon = PatchouliAPI.get().getBookStack(FieldGuideLink.BOOK);
        if (getBounds().contains(mouseX, mouseY)) draw.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
        draw.renderItem(icon, x, y);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        return List.of(
            ClientTooltipComponent.create(Component.translatable("firmaveins.field_guide").getVisualOrderText()),
            ClientTooltipComponent.create(Component.translatable("firmaveins.field_guide.hint").withStyle(ChatFormatting.GRAY).getVisualOrderText()));
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return false;
        PatchouliAPI.get().openBookEntry(FieldGuideLink.BOOK, FieldGuideLink.ENTRY, FieldGuideLink.pageOf(anchor));
        return true;
    }
}
