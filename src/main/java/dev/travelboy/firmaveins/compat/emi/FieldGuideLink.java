package dev.travelboy.firmaveins.compat.emi;

import java.io.Reader;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.data.VeinInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/**
 * Finds the page of TFC's Field Guide entry "Ores and Minerals" that describes a vein's ore.
 *
 * <p>The entry marks each ore's page with an anchor named after the mineral ({@code hematite}, {@code native_copper},
 * {@code kaolinite}, ...). The anchor for a vein comes from its ore block ids with the grade taken off
 * ({@code tfc:ore/rich_hematite} gives {@code hematite}). Anchors are read from the entry's JSON in the client
 * resources once per EMI reload, so a resource pack that rewrites the guide still links correctly. A vein whose ore
 * has no anchor (the dikes, gravel) gets no button.
 */
final class FieldGuideLink {
    static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath("tfc", "field_guide");
    static final ResourceLocation ENTRY = ResourceLocation.fromNamespaceAndPath("tfc", "the_world/ores_and_minerals");
    private static final ResourceLocation ENTRY_FILE =
        ResourceLocation.fromNamespaceAndPath("tfc", "patchouli_books/field_guide/en_us/entries/the_world/ores_and_minerals.json");

    private static Map<String, Integer> anchors;

    private FieldGuideLink() {}

    /** Forget the cached anchors, so the next EMI reload reads them again. */
    static synchronized void clear() {
        anchors = null;
    }

    /** The anchor for this vein's ore, or null if the guide has no page for it. */
    static String anchorFor(VeinInfo vein, Collection<String> gradeKeys) {
        Map<String, Integer> known = anchors();
        if ("kaolin".equals(vein.shape())) return known.containsKey("kaolinite") ? "kaolinite" : null;
        for (String key : gradeKeys) {
            String name = key.substring(key.lastIndexOf('/') + 1);
            name = name.substring(name.indexOf(':') + 1);
            for (String grade : new String[] {"poor_", "normal_", "rich_", "small_"}) {
                if (name.startsWith(grade)) name = name.substring(grade.length());
            }
            if (known.containsKey(name)) return name;
        }
        return null;
    }

    /** Page index of an anchor in the entry (Patchouli opens the spread holding it), or 0. */
    static int pageOf(String anchor) {
        return anchors().getOrDefault(anchor, 0);
    }

    private static synchronized Map<String, Integer> anchors() {
        if (anchors == null) anchors = load();
        return anchors;
    }

    private static Map<String, Integer> load() {
        Map<String, Integer> out = new HashMap<>();
        try {
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(ENTRY_FILE);
            if (resource.isEmpty()) return out;
            try (Reader reader = resource.get().openAsReader()) {
                JsonObject entry = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray pages = entry.getAsJsonArray("pages");
                for (int i = 0; i < pages.size(); i++) {
                    JsonElement page = pages.get(i);
                    if (page.isJsonObject() && page.getAsJsonObject().has("anchor")) {
                        out.put(page.getAsJsonObject().get("anchor").getAsString(), i);
                    }
                }
            }
        } catch (Exception e) {
            FirmaVeins.LOGGER.warn("Firma Veins: could not read the Field Guide ore entry: {}", e.toString());
        }
        return out;
    }
}
