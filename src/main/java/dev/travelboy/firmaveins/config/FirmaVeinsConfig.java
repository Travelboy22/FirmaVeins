package dev.travelboy.firmaveins.config;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client config ({@code config/firmaveins-client.toml}): how the EMI vein pages look. Which veins exist and their
 * numbers always come from the server's worldgen data; to hide a vein for every player, add it to the
 * placed-feature tag {@code #firmaveins:hidden} instead.
 */
public final class FirmaVeinsConfig {
    public static final ModConfigSpec CLIENT_SPEC;

    public static final ModConfigSpec.BooleanValue SHOW_BIOME_LIST;
    public static final ModConfigSpec.IntValue MAX_BIOMES_LISTED;
    public static final ModConfigSpec.BooleanValue FIELD_GUIDE_BUTTON;
    public static final ModConfigSpec.BooleanValue SHOW_ROCK_VEINS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HIDDEN_VEINS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SHOW_BIOME_LIST = b
            .comment("List the biomes a vein generates in when hovering its \"Where\" line. Default: true")
            .define("show_biome_list", true);
        MAX_BIOMES_LISTED = b
            .comment("About this many biome names show at once in that list; scroll the mouse wheel over the line to see the rest. Default: 16, range 0 to 500")
            .defineInRange("max_biomes_listed", 16, 0, 500);
        FIELD_GUIDE_BUTTON = b
            .comment("Show a button that opens the TerraFirmaCraft Field Guide at the ore's page, where it has one. Default: true")
            .define("field_guide_button", true);
        SHOW_ROCK_VEINS = b
            .comment("Also show veins that place only rock, gravel or clay (TFC's dikes and gravel veins), not ore. Default: true")
            .define("show_rock_veins", true);
        HIDDEN_VEINS = b
            .comment("Placed feature ids of veins to hide on this client, such as \"tfc:vein/gravel\". Default: empty")
            .defineListAllowEmpty("hidden_veins", List.of(), () -> "tfc:vein/gravel",
                o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
        CLIENT_SPEC = b.build();
    }

    private FirmaVeinsConfig() {}
}
