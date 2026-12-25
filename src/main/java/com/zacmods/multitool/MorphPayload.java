package com.zacmods.multitool;

import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;

import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Client to server: "switch the multitool in my main hand to this tool type".
 * A tool id of -1 means "fold back into the multitool item".
 *
 * <p>The client sends this just before the vanilla mining/attack/use packet, and the server
 * handles packets in order, so the server has already switched tools when the action arrives.
 */
public record MorphPayload(int toolId) {
	public static final int FOLD = -1;

	private static final String NETWORK_VERSION = "1";

	private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
			MultitoolMod.id("morph"),
			() -> NETWORK_VERSION,
			NETWORK_VERSION::equals,
			NETWORK_VERSION::equals);

	static void register() {
		CHANNEL.registerMessage(0, MorphPayload.class,
				(payload, buf) -> buf.writeVarInt(payload.toolId()),
				(FriendlyByteBuf buf) -> new MorphPayload(buf.readVarInt()),
				MorphPayload::handle,
				Optional.of(NetworkDirection.PLAY_TO_SERVER));
	}

	// Arrives on the network thread. Running it on the server thread keeps it in order with the
	// vanilla packets that follow it, which are queued there the same way.
	private static void handle(MorphPayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.enqueueWork(() -> MultitoolMod.handleMorph(context.getSender(), payload.toolId()));
		context.setPacketHandled(true);
	}

	public void sendToServer() {
		CHANNEL.sendToServer(this);
	}
}
