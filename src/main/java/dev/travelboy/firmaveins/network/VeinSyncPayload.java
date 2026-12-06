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
 * Server to client: the full vein list, plus which biomes use each placed-feature tag.
 *
 * <p>Biomes are sent once per tag ({@code groupBiomes}) instead of once per vein, since most veins share the same
 * tag and it lists over a hundred biomes. Sent on login and after every {@code /reload}; each copy replaces the
 * previous one on the client.
 */
public record VeinSyncPayload(List<VeinInfo> veins, Map<ResourceLocation, List<ResourceLocation>> groupBiomes)
    implements CustomPacketPayload {

    public static final Type<VeinSyncPayload> TYPE = new Type<>(FirmaVeins.id("veins"));

    public static final StreamCodec<FriendlyByteBuf, VeinSyncPayload> STREAM_CODEC = StreamCodec.of(
        (buf, p) -> {
            buf.writeCollection(p.veins(), (b, v) -> v.write(b));
            buf.writeMap(p.groupBiomes(), FriendlyByteBuf::writeResourceLocation,
                (b, list) -> b.writeCollection(list, FriendlyByteBuf::writeResourceLocation));
        },
        buf -> new VeinSyncPayload(
            buf.readList(VeinInfo::read),
            buf.readMap(LinkedHashMap::new, FriendlyByteBuf::readResourceLocation,
                b -> b.readList(FriendlyByteBuf::readResourceLocation))));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
