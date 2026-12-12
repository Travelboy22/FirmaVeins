package dev.travelboy.firmaveins.compat.emi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.client.ClientVeinData;
import dev.travelboy.firmaveins.config.FirmaVeinsConfig;
import dev.travelboy.firmaveins.data.VeinInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * One EMI page for one vein.
 *
 * <p>Layout (160 wide): the vein's name on top; a row of ore slots, one per grade (each cycles through the rock
 * variants of that grade) with its share underneath and, below that, what the grade drops when mined; the surface
 * hint and the field guide button on the right; the text lines (shape, density, rarity, height, where, near lava);
 * then the host rocks. A depth bar on the right edge shows the height range against the world's height.
 *
 * <p>Ore blocks of one grade are grouped by removing a host rock's name from the end of the block id
 * ({@code tfc:ore/rich_hematite/basalt} in {@code tfc:rock/raw/basalt} becomes {@code tfc:ore/rich_hematite}), so
 * the 4 to 20 rock variants of an ore share one slot. Blocks that don't follow that naming get a slot each.
 *
 * <p>Every ore block, every dropped item and the surface hint are outputs, so EMI's "recipes" lookup on any of them
 * opens this page; the host rocks are catalysts, so "uses" of a rock lists the veins found in it.
 */
public class VeinEmiRecipe implements EmiRecipe {
    static final int WIDTH = 160;
    private static final int TEXT = 0x404040;
    private static final int MAX_GRADES = 4;
    private static final int ROCKS_PER_ROW = 8;
    private static final int MAX_ROCK_ROWS = 2;
    /** Biomes that place a vein without a tag are named on the page up to this many, else counted. */
    private static final int MAX_NAMED_BIOMES = 6;
    private static final ResourceLocation OVERWORLD = ResourceLocation.withDefaultNamespace("overworld");
    private static final TagKey<Block> ORE_BLOCKS = TagKey.create(Registries.BLOCK, FirmaVeins.id("ore_blocks"));

    private final VeinInfo vein;
    private final ResourceLocation id;
    private final List<Grade> grades = new ArrayList<>();
    private final List<EmiStack> rocks = new ArrayList<>();
    private final List<EmiStack> indicator = new ArrayList<>();
    private final List<EmiStack> outputs = new ArrayList<>();
    private final boolean hasOre;
    private final String fieldGuideAnchor;

    /** One grade (or one plain ore): its blocks across all host rocks, its share and what it drops. */
    private record Grade(List<EmiStack> blocks, float share, List<EmiStack> drops) {}

    public VeinEmiRecipe(VeinInfo vein) {
        this.vein = vein;
        this.id = FirmaVeins.id("/vein/" + vein.id().getNamespace() + "/" + vein.id().getPath());

        // Group ore blocks into grades, averaging each grade's share over the rocks it appears in
        Map<String, List<ResourceLocation>> blocksByGrade = new LinkedHashMap<>();
        Map<String, float[]> shareByGrade = new LinkedHashMap<>(); // {sum of shares, count}, or {-1, 0} by depth
        Set<ResourceLocation> rockIds = new LinkedHashSet<>();
        Set<String> rockNames = new LinkedHashSet<>();
        for (VeinInfo.Host host : vein.hosts()) rockNames.add(lastPart(host.rock().getPath()));
        for (VeinInfo.Host host : vein.hosts()) {
            rockIds.add(host.rock());
            float total = 0;
            for (VeinInfo.WeightedBlock w : host.ores()) if (w.weight() > 0) total += w.weight();
            for (VeinInfo.WeightedBlock w : host.ores()) {
                String key = gradeKey(w.block(), rockNames);
                blocksByGrade.computeIfAbsent(key, k -> new ArrayList<>()).add(w.block());
                float[] share = shareByGrade.computeIfAbsent(key, k -> new float[2]);
                if (w.weight() < 0 || total <= 0) {
                    share[0] = -1;
                } else if (share[0] >= 0) {
                    share[0] += w.weight() / total;
                    share[1]++;
                }
            }
        }

        boolean ore = false;
        Set<Item> seenOutputs = new LinkedHashSet<>();
        for (Map.Entry<String, List<ResourceLocation>> e : blocksByGrade.entrySet()) {
            List<EmiStack> blocks = stacksOfBlocks(e.getValue());
            if (blocks.isEmpty()) continue;
            List<EmiStack> drops = new ArrayList<>();
            Set<ResourceLocation> dropIds = new LinkedHashSet<>();
            for (ResourceLocation b : e.getValue()) dropIds.addAll(vein.drops().getOrDefault(b, List.of()));
            for (ResourceLocation item : dropIds) addItem(drops, item);
            float[] s = shareByGrade.get(e.getKey());
            grades.add(new Grade(blocks, s[0] < 0 ? -1 : s[0] / Math.max(1, s[1]), drops));
            for (ResourceLocation b : e.getValue()) {
                if (isOreBlock(b)) ore = true;
            }
        }
        this.hasOre = ore;
        for (ResourceLocation rock : rockIds) addBlock(rocks, rock);

        if (vein.indicator() != null) {
            for (VeinInfo.WeightedBlock w : vein.indicator().blocks()) addBlock(indicator, w.block());
        }

        for (Grade g : grades) {
            g.blocks().forEach(s -> addOutput(s, seenOutputs));
            g.drops().forEach(s -> addOutput(s, seenOutputs));
        }
        indicator.forEach(s -> addOutput(s, seenOutputs));
        if (vein.indicator() != null) {
            List<EmiStack> hintDrops = new ArrayList<>();
            for (VeinInfo.WeightedBlock w : vein.indicator().blocks()) {
                for (ResourceLocation item : vein.drops().getOrDefault(w.block(), List.of())) addItem(hintDrops, item);
            }
            hintDrops.forEach(s -> addOutput(s, seenOutputs));
        }

        this.fieldGuideAnchor = FieldGuideLink.anchorFor(vein, blocksByGrade.keySet());
    }

    boolean isEmpty() {
        return grades.isEmpty();
    }

    /**
     * A block counts as ore if it is in {@code #firmaveins:ore_blocks} ({@code #c:ores} and the kaolin clays) or its
     * id names it an ore ({@code beneath:ore/nether_cursecoal}, {@code minecraft:nether_quartz_ore}): addons don't
     * always tag their ores, and Beneath's Nether ores are in no ore tag at all.
     */
    static boolean isOreBlock(ResourceLocation id) {
        if (BuiltInRegistries.BLOCK.get(id).builtInRegistryHolder().is(ORE_BLOCKS)) return true;
        String path = id.getPath();
        return path.startsWith("ore/") || path.contains("/ore/") || path.endsWith("_ore") || path.startsWith("ore_");
    }

    /** False for veins that only place rock, gravel or the like (no block that {@link #isOreBlock} accepts). */
    boolean hasOre() {
        return hasOre;
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return FirmaVeinsEmiPlugin.CATEGORY;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return List.of();
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
        return List.copyOf(rocks);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public int getDisplayWidth() {
        return WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return rocksY() + 10 + rockRows() * 18;
    }

    private int textLines() {
        return 5 + (whereLines().size() - 1) + (vein.nearLava() ? 1 : 0);
    }

    /**
     * The "Where" line wrapped at commas to at most three lines. Biomes placed without a tag are named when that
     * fits, else counted (their names stay in the tooltip).
     */
    private List<String> whereLines() {
        List<String> named = wrap(whereLine(true).getString());
        return named != null ? named : java.util.Objects.requireNonNullElseGet(wrap(whereLine(false).getString()),
            () -> List.of(Minecraft.getInstance().font.plainSubstrByWidth(whereLine(false).getString(), WIDTH - 17) + "..."));
    }

    /** The text wrapped at ", " (or ": ") into at most three lines, or null if it doesn't fit. */
    private static List<String> wrap(String text) {
        Font font = Minecraft.getInstance().font;
        int maxWidth = WIDTH - 14;
        String rest = text;
        List<String> out = new ArrayList<>();
        while (font.width(rest) > maxWidth && out.size() < 2) {
            String fits = font.plainSubstrByWidth(rest, maxWidth);
            int cut = fits.lastIndexOf(", ");
            if (cut <= 0) cut = fits.lastIndexOf(": ");
            if (cut <= 0) return null;
            out.add(rest.substring(0, cut + 1));
            rest = "  " + rest.substring(cut + 1).trim();
        }
        if (font.width(rest) > maxWidth) return null;
        out.add(rest);
        return out;
    }

    private int textY() {
        boolean anyDrops = grades.stream().anyMatch(g -> !g.drops().isEmpty());
        return anyDrops ? 60 : 40;
    }

    private int rocksY() {
        return textY() + textLines() * 10 + 2;
    }

    private int rockRows() {
        return Math.max(1, Math.min(MAX_ROCK_ROWS, (rocks.size() + ROCKS_PER_ROW - 1) / ROCKS_PER_ROW));
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        Font font = Minecraft.getInstance().font;

        // Name, with the feature id on hover for pack makers
        widgets.addText(veinName(vein.id()), 0, 0, TEXT, false);
        widgets.addTooltipText(List.of(veinName(vein.id()), Component.literal(vein.id().toString()).withStyle(ChatFormatting.DARK_GRAY)),
            0, 0, 140, 9);

        // Grades: block slot, share, drops
        boolean byDepth = grades.stream().anyMatch(g -> g.share() < 0);
        // Shares only mean something when grades compete for the same rock: a dike that turns raw rock into raw
        // diorite and hardened rock into hardened diorite has two grades at 100% each, which would only confuse
        boolean showShares = grades.size() > 1 && !byDepth && grades.stream().anyMatch(g -> g.share() < 0.995f);
        int shown = Math.min(grades.size(), MAX_GRADES);
        for (int i = 0; i < shown; i++) {
            List<Grade> merged = i == MAX_GRADES - 1 && grades.size() > MAX_GRADES ? grades.subList(i, grades.size()) : List.of(grades.get(i));
            Grade g = merged.get(0);
            int x = i * 20;
            List<EmiStack> blocks = new ArrayList<>();
            merged.forEach(m -> blocks.addAll(m.blocks()));
            SlotWidget slot = widgets.addSlot(EmiIngredient.of(blocks), x, 10).recipeContext(this);
            if (merged.size() == 1 && g.share() >= 0) {
                slot.appendTooltip(Component.translatable("firmaveins.share", percent(g.share())).withStyle(ChatFormatting.GOLD));
                // Whole numbers under the slots; the exact value is in the tooltip
                if (showShares) {
                    String pct = Math.round(g.share() * 100) + "%";
                    widgets.addText(Component.literal(pct), x + 9 - font.width(pct) / 2, 30, TEXT, false);
                }
            } else if (merged.size() == 1) {
                slot.appendTooltip(Component.translatable("firmaveins.by_depth").withStyle(ChatFormatting.GOLD));
            }
            List<EmiStack> drops = new ArrayList<>();
            merged.forEach(m -> drops.addAll(m.drops()));
            if (!drops.isEmpty()) {
                widgets.addSlot(EmiIngredient.of(drops), x, 40).recipeContext(this)
                    .appendTooltip(Component.translatable("firmaveins.drops").withStyle(ChatFormatting.GRAY));
            }
        }
        if (byDepth) {
            widgets.addTooltipText(List.of(Component.translatable("firmaveins.by_depth")), 0, 28, shown * 20, 10);
            widgets.addText(Component.translatable("firmaveins.by_depth.short"), 0, 30, TEXT, false);
        }

        // Surface hint
        int rightX = 86;
        if (!indicator.isEmpty()) {
            VeinInfo.Indicator ind = vein.indicator();
            SlotWidget slot = widgets.addSlot(EmiIngredient.of(indicator), rightX, 10).recipeContext(this);
            slot.appendTooltip(Component.translatable("firmaveins.indicator.title").withStyle(ChatFormatting.GOLD));
            slot.appendTooltip(Component.translatable("firmaveins.indicator.chance", ind.rarity(), ind.depth()).withStyle(ChatFormatting.GRAY));
            if (ind.undergroundCount() > 0) {
                slot.appendTooltip(Component.translatable("firmaveins.indicator.underground").withStyle(ChatFormatting.GRAY));
            }
            widgets.addText(Component.translatable("firmaveins.indicator.label"), rightX, 30, TEXT, false);
        }

        // Field guide button
        if (fieldGuideAnchor != null && FirmaVeinsConfig.FIELD_GUIDE_BUTTON.get()) {
            widgets.add(new FieldGuideWidget(rightX + 42, 11, fieldGuideAnchor));
        }

        // Text lines, each with a tooltip explaining it
        int y = textY();
        y = line(widgets, font, y, shapeLine(), shapeTooltip());
        y = line(widgets, font, y, Component.translatable("firmaveins.density", percent(vein.density())),
            List.of(Component.translatable("firmaveins.density.tooltip", percent(vein.density()))));
        y = line(widgets, font, y, Component.translatable("firmaveins.rarity", vein.rarity()),
            List.of(Component.translatable("firmaveins.rarity.tooltip", vein.rarity())));
        y = line(widgets, font, y, heightLine(), List.of(heightTooltip()));
        List<String> where = whereLines();
        List<Component> whereHead = new ArrayList<>();
        whereHead.add(whereLine(true));
        whereHead.addAll(whereGroups());
        List<WhereWidget.Row> whereRows = biomeRows();
        widgets.add(new WhereWidget(0, y - 1, WIDTH - 14, where.size() * 10, whereHead, whereRows,
            windowFor(whereRows, FirmaVeinsConfig.MAX_BIOMES_LISTED.get())));
        for (String part : where) {
            widgets.addText(Component.literal(part), 0, y, TEXT, false);
            y += 10;
        }
        if (vein.nearLava()) {
            y = line(widgets, font, y, Component.translatable("firmaveins.near_lava"),
                List.of(Component.translatable("firmaveins.near_lava.tooltip")));
        }

        // Depth bar along the right edge, beside the slots and text
        widgets.add(new DepthBarWidget(WIDTH - 10, 10, 9, rocksY() - 14, vein));

        // Host rocks
        int ry = rocksY();
        boolean kaolin = "kaolin".equals(vein.shape());
        widgets.addText(Component.translatable(kaolin ? "firmaveins.replaces" : "firmaveins.rocks", rocks.size()), 0, ry, TEXT, false);
        int max = ROCKS_PER_ROW * MAX_ROCK_ROWS;
        for (int i = 0; i < Math.min(rocks.size(), max); i++) {
            EmiIngredient stack = i == max - 1 && rocks.size() > max ? EmiIngredient.of(rocks.subList(i, rocks.size())) : rocks.get(i);
            widgets.addSlot(stack, (i % ROCKS_PER_ROW) * 18, ry + 10 + (i / ROCKS_PER_ROW) * 18).catalyst(true)
                .appendTooltip(Component.translatable(kaolin ? "firmaveins.replaces.tooltip" : "firmaveins.rock.tooltip").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Adds one text line, shortened with "..." if it would run into the depth bar, and its hover tooltip. */
    private static int line(WidgetHolder widgets, Font font, int y, Component text, List<Component> tooltip) {
        int maxWidth = WIDTH - 14;
        String s = text.getString();
        if (font.width(s) > maxWidth) {
            s = font.plainSubstrByWidth(s, maxWidth - font.width("...")) + "...";
        }
        widgets.addText(Component.literal(s), 0, y, TEXT, false);
        List<Component> tip = new ArrayList<>();
        tip.add(text);
        tip.addAll(tooltip);
        widgets.addTooltipText(tip, 0, y - 1, maxWidth, 10);
        return y + 10;
    }

    private Component shapeLine() {
        return switch (vein.shape()) {
            case "cluster" -> Component.translatable("firmaveins.shape.cluster", vein.size());
            case "disc" -> Component.translatable("firmaveins.shape.disc", vein.size(), vein.height());
            case "kaolin" -> Component.translatable("firmaveins.shape.kaolin", vein.size(), vein.height());
            case "pipe" -> Component.translatable("firmaveins.shape.pipe", vein.height(), vein.radius());
            default -> Component.translatable("firmaveins.shape.other");
        };
    }

    private List<Component> shapeTooltip() {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("firmaveins.shape." + vein.shape() + ".tooltip").withStyle(ChatFormatting.GRAY));
        if ("pipe".equals(vein.shape()) && vein.skew().length == 2 && vein.slant().length == 2) {
            tip.add(Component.translatable("firmaveins.shape.pipe.lean", vein.skew()[0], vein.skew()[1], vein.slant()[0], vein.slant()[1])
                .withStyle(ChatFormatting.GRAY));
        }
        return tip;
    }

    private Component heightLine() {
        if (vein.projected()) {
            return Component.translatable("firmaveins.height.projected", signed(vein.minY()), signed(vein.maxY()));
        }
        return Component.translatable("firmaveins.height", vein.minY(), vein.maxY());
    }

    private Component heightTooltip() {
        if (vein.projected()) return Component.translatable("firmaveins.height.projected.tooltip").withStyle(ChatFormatting.GRAY);
        return Component.translatable("firmaveins.height.tooltip").withStyle(ChatFormatting.GRAY);
    }

    /** Every biome that places this vein, through a tag or directly. */
    private Set<ResourceLocation> allBiomes() {
        Set<ResourceLocation> biomes = new LinkedHashSet<>();
        for (ResourceLocation group : vein.groups()) biomes.addAll(ClientVeinData.biomesOf(group));
        biomes.addAll(vein.directBiomes());
        return biomes;
    }

    /**
     * "Where: " then the dimension when it isn't only the overworld ("Nether: "), then the biome groups, and the
     * biomes that place the vein without a tag: by name when there are a few (Beneath's Nether veins), else counted.
     */
    private Component whereLine(boolean nameBiomes) {
        List<Component> names = new ArrayList<>();
        for (ResourceLocation group : vein.groups()) names.add(groupName(group));
        if (!vein.directBiomes().isEmpty()) {
            if (nameBiomes && vein.directBiomes().size() <= MAX_NAMED_BIOMES) {
                for (ResourceLocation biome : vein.directBiomes()) names.add(biomeName(biome));
            } else {
                names.add(Component.translatable("firmaveins.where.direct", vein.directBiomes().size()));
            }
        }
        if (names.isEmpty()) return Component.translatable("firmaveins.where.none");
        MutableComponent joined = Component.empty();
        Set<ResourceLocation> dimensions = ClientVeinData.byDimension(allBiomes()).keySet();
        if (!dimensions.isEmpty() && !dimensions.equals(Set.of(OVERWORLD))) {
            int i = 0;
            for (ResourceLocation dimension : dimensions) {
                if (i++ > 0) joined.append(", ");
                joined.append(dimensionName(dimension));
            }
            joined.append(": ");
        }
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(names.get(i));
        }
        return Component.translatable("firmaveins.where", joined);
    }

    /** The groups with their biome counts, for the top of the "Where" tooltip. */
    private List<Component> whereGroups() {
        List<Component> tip = new ArrayList<>();
        for (ResourceLocation group : vein.groups()) {
            tip.add(Component.translatable("firmaveins.where.group", groupName(group), ClientVeinData.biomesOf(group).size())
                .withStyle(ChatFormatting.GRAY));
        }
        if (!vein.directBiomes().isEmpty()) {
            tip.add(Component.translatable("firmaveins.where.direct.tooltip", vein.directBiomes().size()).withStyle(ChatFormatting.GRAY));
        }
        return tip;
    }

    /** Every biome by dimension (and any that no dimension generates), a heading per dimension, a few names per row. */
    private List<WhereWidget.Row> biomeRows() {
        List<WhereWidget.Row> rows = new ArrayList<>();
        Set<ResourceLocation> biomes = allBiomes();
        if (!FirmaVeinsConfig.SHOW_BIOME_LIST.get() || biomes.isEmpty()) return rows;
        Map<ResourceLocation, List<ResourceLocation>> byDimension = ClientVeinData.byDimension(biomes);
        Set<ResourceLocation> nowhere = new LinkedHashSet<>(biomes);
        byDimension.values().forEach(nowhere::removeAll);
        byDimension.forEach((dimension, list) -> {
            rows.add(new WhereWidget.Row(Component.translatable("firmaveins.where.dimension", dimensionName(dimension), list.size())
                .withStyle(ChatFormatting.GOLD), 0));
            addBiomeRows(rows, list);
        });
        if (!nowhere.isEmpty()) {
            rows.add(new WhereWidget.Row(Component.translatable("firmaveins.where.nowhere", nowhere.size()).withStyle(ChatFormatting.GOLD), 0));
            addBiomeRows(rows, nowhere);
        }
        return rows;
    }

    /** Biome names, a few per row, rows short enough that a tooltip beside the recipe page needn't wrap them. */
    private static void addBiomeRows(List<WhereWidget.Row> rows, java.util.Collection<ResourceLocation> biomes) {
        Font font = Minecraft.getInstance().font;
        StringBuilder row = new StringBuilder();
        int count = 0;
        for (ResourceLocation biome : biomes) {
            String name = biomeName(biome).getString();
            if (row.length() > 0 && font.width(row + ", " + name) > 150) {
                rows.add(new WhereWidget.Row(Component.literal(row.toString()).withStyle(ChatFormatting.DARK_GRAY), count));
                row.setLength(0);
                count = 0;
            }
            if (row.length() > 0) row.append(", ");
            row.append(name);
            count++;
        }
        if (row.length() > 0) rows.add(new WhereWidget.Row(Component.literal(row.toString()).withStyle(ChatFormatting.DARK_GRAY), count));
    }

    /** How many rows to show at once: as many as it takes to name the first {@code maxBiomes} biomes. */
    static int windowFor(List<WhereWidget.Row> rows, int maxBiomes) {
        int named = 0;
        for (int i = 0; i < rows.size(); i++) {
            named += rows.get(i).biomes();
            if (named >= maxBiomes) return i + 1;
        }
        return rows.size();
    }

    static Component biomeName(ResourceLocation biome) {
        return Component.translatableWithFallback("biome." + biome.getNamespace() + "." + biome.getPath(), pretty(biome.getPath()));
    }

    /** {@code firmaveins.dimension.<namespace>.<path>} if translated, else the path in title case. */
    static Component dimensionName(ResourceLocation dimension) {
        String path = dimension.getPath();
        return Component.translatableWithFallback("firmaveins.dimension." + dimension.getNamespace() + "." + path.replace('/', '.'),
            pretty(path.substring(path.lastIndexOf('/') + 1)));
    }

    // ---- names and helpers ----

    /** {@code firmaveins.vein.<namespace>.<path with dots>} if translated, else the last path part in title case. */
    static Component veinName(ResourceLocation id) {
        String key = "firmaveins.vein." + id.getNamespace() + "." + id.getPath().replace('/', '.');
        String path = id.getPath();
        return Component.translatableWithFallback(key, pretty(path.substring(path.lastIndexOf('/') + 1)));
    }

    /** {@code firmaveins.group.<namespace>.<path with dots>} if translated, else the last path part in title case. */
    static Component groupName(ResourceLocation group) {
        String key = "firmaveins.group." + group.getNamespace() + "." + group.getPath().replace('/', '.');
        String path = group.getPath();
        return Component.translatableWithFallback(key, pretty(path.substring(path.lastIndexOf('/') + 1)));
    }

    static String pretty(String path) {
        StringBuilder sb = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    /**
     * The block id without a trailing rock name, so all rock variants of one ore share a key. Any host rock of the
     * vein counts, not only the one it replaced: in the ruby marble belt, marble ruby ore replaces rhyolite.
     */
    static String gradeKey(ResourceLocation block, Set<String> rockNames) {
        String path = block.getPath();
        int slash = path.lastIndexOf('/');
        if (slash > 0 && rockNames.contains(path.substring(slash + 1))) return block.getNamespace() + ":" + path.substring(0, slash);
        return block.toString();
    }

    static String lastPart(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static String percent(float f) {
        float p = f * 100f;
        if (Math.abs(p - Math.round(p)) < 0.05f) return Integer.toString(Math.round(p));
        return String.format(Locale.ROOT, "%.1f", p);
    }

    private static String signed(int i) {
        return i > 0 ? "+" + i : Integer.toString(i);
    }

    private static List<EmiStack> stacksOfBlocks(List<ResourceLocation> ids) {
        List<EmiStack> out = new ArrayList<>();
        for (ResourceLocation id : ids) addBlock(out, id);
        return out;
    }

    private static void addBlock(List<EmiStack> out, ResourceLocation id) {
        if (!BuiltInRegistries.BLOCK.containsKey(id)) return;
        Item item = BuiltInRegistries.BLOCK.get(id).asItem();
        if (item == Items.AIR) return;
        if (out.stream().noneMatch(s -> s.getKeyOfType(Item.class) == item)) out.add(EmiStack.of(item));
    }

    private static void addItem(List<EmiStack> out, ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) return;
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) return;
        if (out.stream().noneMatch(s -> s.getKeyOfType(Item.class) == item)) out.add(EmiStack.of(item));
    }

    private void addOutput(EmiStack stack, Set<Item> seen) {
        Item item = stack.getKeyOfType(Item.class);
        if (item != null && seen.add(item)) outputs.add(stack);
    }
}
