package dev.travelboy.firmaveins.network;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.travelboy.firmaveins.FirmaVeins;
import dev.travelboy.firmaveins.data.VeinInfo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the full vein list, which biomes use each placed-feature tag, and which dimension each of
 * those biomes generates in.
 *
 * <p>Biomes are sent once per tag ({@code groupBiomes}) instead of once per vein, since most veins share the same
 * tag and it lists over a hundred biomes. {@code dimensionBiomes} maps each dimension of the running world to the
 * vein biomes its biome source can produce; a biome in no dimension (say TFC's biomes in a flat test world) is
 * placed by no level and so never actually generates. Sent on login and after every {@code /reload}; each copy
 * replaces the previous one on the client.
 */
public record VeinSyncPayload(List<VeinInfo> veins, Map<ResourceLocation, List<ResourceLocation>> groupBiomes,
                              Map<ResourceLocation, List<ResourceLocation>> dimensionBiomes)
    implements CustomPacketPayload {

    /** The empty payload a client holds before it joins a world with the mod. */
    public static final VeinSyncPayload EMPTY = new VeinSyncPayload(List.of(), Map.of(), Map.of());

    public static final Type<VeinSyncPayload> TYPE = new Type<>(FirmaVeins.id("veins"));

    public static final StreamCodec<FriendlyByteBuf, VeinSyncPayload> STREAM_CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeCollection(p.veins(), (b, v) -> v.write(b));
            buf.writeMap(p.groupBiomes(), FriendlyByteBuf::writeResourceLocation,
                (b, list) -> b.writeCollection(list, FriendlyByteBuf::writeResourceLocation));
            buf.writeMap(p.dimensionBiomes(), FriendlyByteBuf::writeResourceLocation,
                (b, list) -> b.writeCollection(list, FriendlyByteBuf::writeResourceLocation));
        },
        buf -> new VeinSyncPayload(
            buf.readList(VeinInfo::read),
            buf.readMap(LinkedHashMap::new, FriendlyByteBuf::readResourceLocation,
                b -> b.readList(FriendlyByteBuf::readResourceLocation)),
            buf.readMap(LinkedHashMap::new, FriendlyByteBuf::readResourceLocation,
                b -> b.readList(FriendlyByteBuf::readResourceLocation))));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
