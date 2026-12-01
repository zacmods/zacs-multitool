package com.zacmods.multitool;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: "switch the multitool in my main hand to this tool type".
 * A tool id of -1 means "fold back into the multitool item".
 *
 * <p>The client sends this just before the vanilla mining/attack/use packet, and the server
 * handles packets in order, so the server has already switched tools when the action arrives.
 */
public record MorphPayload(int toolId) implements CustomPacketPayload {
	public static final int FOLD = -1;

	public static final CustomPacketPayload.Type<MorphPayload> TYPE = new CustomPacketPayload.Type<>(MultitoolMod.id("morph"));
	public static final StreamCodec<ByteBuf, MorphPayload> CODEC = ByteBufCodecs.VAR_INT.map(MorphPayload::new, MorphPayload::toolId);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
