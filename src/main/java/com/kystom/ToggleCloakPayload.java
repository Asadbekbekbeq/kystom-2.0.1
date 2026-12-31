package com.kystom;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record ToggleCloakPayload() implements CustomPayload {
    public static final Id<ToggleCloakPayload> ID = new Id<>(Identifier.of(Kystom.MOD_ID, "toggle_cloak"));
    public static final PacketCodec<RegistryByteBuf, ToggleCloakPayload> CODEC = PacketCodec.unit(new ToggleCloakPayload());
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
