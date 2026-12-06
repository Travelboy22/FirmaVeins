package dev.travelboy.firmaveins.compat.emi;

import java.util.List;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.client.ClientVeinData;
import dev.travelboy.firmaveins.config.FirmaVeinsConfig;
import dev.travelboy.firmaveins.data.VeinInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * EMI plugin: one "Ore Vein" page per vein in {@link ClientVeinData}. EMI finds it through {@link EmiEntrypoint}.
 *
 * <p>The prospector's picks (item tag {@code #firmaveins:vein_finders}) are the category's workstations, so
 * looking up the uses of a prospector's pick lists every vein.
 */
@EmiEntrypoint
public class FirmaVeinsEmiPlugin implements EmiPlugin {
    public static final ResourceLocation CATEGORY_ID = FirmaVeins.id("ore_vein");
    public static final TagKey<Item> VEIN_FINDERS = TagKey.create(Registries.ITEM, FirmaVeins.id("vein_finders"));

    public static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(CATEGORY_ID,
        EmiStack.of(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("tfc", "ore/normal_hematite"))));

    private static volatile int builtVersion = -1;

    /** The {@link ClientVeinData#version()} the current EMI recipes were built from. */
    static int builtVersion() {
        return builtVersion;
    }

    @Override
    public void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiIngredient.of(VEIN_FINDERS));

        builtVersion = ClientVeinData.version();
        FieldGuideLink.clear();
        List<VeinInfo> veins = ClientVeinData.veins();
        List<? extends String> hidden = FirmaVeinsConfig.HIDDEN_VEINS.get();
        boolean showRockVeins = FirmaVeinsConfig.SHOW_ROCK_VEINS.get();
        int added = 0;
        for (VeinInfo vein : veins) {
            if (hidden.contains(vein.id().toString())) continue;
            VeinEmiRecipe recipe = new VeinEmiRecipe(vein);
            if (recipe.isEmpty() || (!showRockVeins && !recipe.hasOre())) continue;
            registry.addRecipe(recipe);
            added++;
        }
        FirmaVeins.LOGGER.info("Firma Veins: added {} ore vein pages to EMI ({} veins from the server)", added, veins.size());
    }
}
