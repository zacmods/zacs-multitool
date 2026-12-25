package com.zacmods.multitool;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

/**
 * Client to server: "switch the multitool in my main hand to this tool type".
 * A tool id of -1 means "fold back into the multitool item".
 *
 * <p>The client sends this just before the vanilla mining/attack/use packet, and the server
 * handles packets in order, so the server has already switched tools when the action arrives.
 */
public final class MorphPayload {
	public static final int FOLD = -1;

	public static final ResourceLocation ID = MultitoolMod.id("morph");

	private MorphPayload() {
	}

	public static FriendlyByteBuf write(int toolId) {
		FriendlyByteBuf buf = PacketByteBufs.create();
		buf.writeVarInt(toolId);
		return buf;
	}

	public static int read(FriendlyByteBuf buf) {
		return buf.readVarInt();
	}
}
