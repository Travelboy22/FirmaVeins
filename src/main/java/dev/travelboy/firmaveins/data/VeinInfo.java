package dev.travelboy.firmaveins.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * Everything one EMI vein page shows, in plain values so it can travel from server to client.
 *
 * <p>Built on the server by {@link VeinScanner} from TFC's parsed vein config, never from raw JSON, so whatever a
 * datapack or KubeJS changed is what this holds. Block and item ids stay as ids: the client turns them into stacks
 * itself and skips any it does not know.
 *
 * @param id          placed feature id, such as {@code tfc:vein/montane_hematite}
 * @param shape       {@code cluster}, {@code disc}, {@code pipe}, {@code kaolin} or {@code other}
 * @param rarity      one vein per this many chunks, on average
 * @param density     share of the vein's volume that becomes ore, 0 to 1
 * @param minY        lowest y (or offset from the surface when {@code projected})
 * @param maxY        highest y (or offset from the surface when {@code projected})
 * @param projected   true when TFC places the vein relative to the surface instead of at a fixed height
 * @param nearLava    true when the vein only generates next to lava
 * @param size        cluster and disc: size (radius); 0 for pipes
 * @param height      disc and pipe height; 0 for clusters
 * @param radius      pipe radius; 0 otherwise
 * @param skew        pipe skew range {@code [min, max]}; empty otherwise
 * @param slant       pipe slant range {@code [min, max]}; empty otherwise
 * @param hosts       which rock each ore replaces, with its weighted ore blocks
 * @param indicator   surface hint, or null when the vein has none
 * @param groups      the placed-feature tags that biomes use to place this vein
 * @param directBiomes biomes that list the vein itself rather than through a tag
 * @param drops       for each ore and indicator block, the items its loot table can give (other than itself)
 */
public record VeinInfo(
    ResourceLocation id,
    String shape,
    int rarity,
    float density,
    int minY,
    int maxY,
    boolean projected,
    boolean nearLava,
    int size,
    int height,
    int radius,
    int[] skew,
    int[] slant,
    List<Host> hosts,
    Indicator indicator,
    List<ResourceLocation> groups,
    List<ResourceLocation> directBiomes,
    Map<ResourceLocation, List<ResourceLocation>> drops
) {
    /** Weight used for ores whose block is chosen by position, not by chance (kaolin clay colours by depth). */
    public static final float BY_DEPTH = -1f;

    /** One rock the vein replaces, and the ore blocks that take its place with their relative weights. */
    public record Host(ResourceLocation rock, List<WeightedBlock> ores) {}

    /** A block and its relative weight (not normalised; {@link #BY_DEPTH} when not chosen by weight). */
    public record WeightedBlock(ResourceLocation block, float weight) {}

    /**
     * TFC's surface indicator: while placing each ore block, one in {@code rarity} also drops a small piece of ore
     * on the ground within 15 blocks, if the surface there is less than {@code depth} blocks above the ore.
     * {@code undergroundCount} pieces may also be placed in caves (one in {@code undergroundRarity}).
     */
    public record Indicator(int rarity, int depth, int undergroundRarity, int undergroundCount, List<WeightedBlock> blocks) {}

    public void write(FriendlyByteBuf buf) {
        buf.writeResourceLocation(id);
        buf.writeUtf(shape);
        buf.writeVarInt(rarity);
        buf.writeFloat(density);
        buf.writeInt(minY);
        buf.writeInt(maxY);
        buf.writeBoolean(projected);
        buf.writeBoolean(nearLava);
        buf.writeVarInt(size);
        buf.writeVarInt(height);
        buf.writeVarInt(radius);
        buf.writeVarIntArray(skew);
        buf.writeVarIntArray(slant);
        buf.writeCollection(hosts, (b, h) -> {
            b.writeResourceLocation(h.rock());
            writeWeighted(b, h.ores());
        });
        buf.writeBoolean(indicator != null);
        if (indicator != null) {
            buf.writeVarInt(indicator.rarity());
            buf.writeVarInt(indicator.depth());
            buf.writeVarInt(indicator.undergroundRarity());
            buf.writeVarInt(indicator.undergroundCount());
            writeWeighted(buf, indicator.blocks());
        }
        buf.writeCollection(groups, FriendlyByteBuf::writeResourceLocation);
        buf.writeCollection(directBiomes, FriendlyByteBuf::writeResourceLocation);
        buf.writeMap(drops, FriendlyByteBuf::writeResourceLocation,
            (b, items) -> b.writeCollection(items, FriendlyByteBuf::writeResourceLocation));
    }

    public static VeinInfo read(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        String shape = buf.readUtf();
        int rarity = buf.readVarInt();
        float density = buf.readFloat();
        int minY = buf.readInt();
        int maxY = buf.readInt();
        boolean projected = buf.readBoolean();
        boolean nearLava = buf.readBoolean();
        int size = buf.readVarInt();
        int height = buf.readVarInt();
        int radius = buf.readVarInt();
        int[] skew = buf.readVarIntArray();
        int[] slant = buf.readVarIntArray();
        List<Host> hosts = buf.readList(b -> new Host(b.readResourceLocation(), readWeighted(b)));
        Indicator indicator = null;
        if (buf.readBoolean()) {
            indicator = new Indicator(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), readWeighted(buf));
        }
        List<ResourceLocation> groups = buf.readList(FriendlyByteBuf::readResourceLocation);
        List<ResourceLocation> directBiomes = buf.readList(FriendlyByteBuf::readResourceLocation);
        Map<ResourceLocation, List<ResourceLocation>> drops = buf.readMap(LinkedHashMap::new,
            FriendlyByteBuf::readResourceLocation, b -> b.readList(FriendlyByteBuf::readResourceLocation));
        return new VeinInfo(id, shape, rarity, density, minY, maxY, projected, nearLava, size, height, radius, skew,
            slant, hosts, indicator, groups, directBiomes, drops);
    }

    private static void writeWeighted(FriendlyByteBuf buf, List<WeightedBlock> list) {
        buf.writeCollection(list, (b, w) -> {
            b.writeResourceLocation(w.block());
            b.writeFloat(w.weight());
        });
    }

    private static List<WeightedBlock> readWeighted(FriendlyByteBuf buf) {
        return new ArrayList<>(buf.readList(b -> new WeightedBlock(b.readResourceLocation(), b.readFloat())));
    }
}
