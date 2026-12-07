package me.cortex.voxy.client.dh;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

//The whole plugin message body as raw bytes, the dh protocol does its own framing
public record DhPayload(byte[] data) implements CustomPayload {
    public static final Id<DhPayload> TYPE = new Id<>(Identifier.of("distant_horizons:msg"));
    public static final PacketCodec<RegistryByteBuf, DhPayload> CODEC = PacketCodec.ofStatic(
            (buf, payload) -> buf.writeBytes(payload.data),
            buf -> {
                byte[] data = new byte[buf.readableBytes()];
                buf.readBytes(data);
                return new DhPayload(data);
            });

    @Override
    public Id<? extends CustomPayload> getId() {
        return TYPE;
    }
}
