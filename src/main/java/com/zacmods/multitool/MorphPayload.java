package com.zacmods.multitool;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * Client to server: "switch the multitool in my main hand to this tool type".
 * A tool id of -1 means "fold back into the multitool item".
 *
 * <p>The client sends this just before the vanilla mining/attack/use packet, and the server
 * handles packets in order, so the server has already switched tools when the action arrives.
 */
public record MorphPayload(int toolId) {
	public static final int FOLD = -1;

	/** Bump this when the message changes, so mismatched clients get a clear error. */
	private static final int NETWORK_VERSION = 1;

	private static final StreamCodec<RegistryFriendlyByteBuf, MorphPayload> CODEC = StreamCodec.of(
			(buf, payload) -> buf.writeVarInt(payload.toolId()),
			buf -> new MorphPayload(buf.readVarInt()));

	/**
	 * addMain matters: it keeps this message in line with vanilla's own packets. Forge's older
	 * consumerMainThread and enqueueWork run it after them, which is too late to mine with the right tool.
	 */
	private static final SimpleChannel CHANNEL = ChannelBuilder.named(MultitoolMod.id("morph"))
			.networkProtocolVersion(NETWORK_VERSION)
			.simpleChannel()
			.play()
				.serverbound()
					.addMain(MorphPayload.class, CODEC, (payload, context) -> MultitoolMod.handleMorph(context.getSender(), payload.toolId()))
			.build();

	/** Makes sure the channel exists before anyone connects. */
	static void register() {
	}

	public void sendToServer() {
		CHANNEL.send(this, PacketDistributor.SERVER.noArg());
	}
}
