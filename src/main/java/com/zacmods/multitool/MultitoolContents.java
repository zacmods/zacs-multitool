package com.zacmods.multitool;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Data component holding the tools stored in a multitool.
 *
 * <p>On the multitool item itself ("folded" form), {@code tools} is every stored tool and
 * {@code activeIndex} is -1.
 *
 * <p>While the multitool is in use it has turned into one of its real tools (say, a diamond
 * pickaxe). That stack carries this component too: {@code tools} holds the <em>other</em> tools
 * and {@code activeIndex} is where the tool in hand slots back into the list, so the order
 * never changes.
 *
 * <p>Item stacks are mutable and have no {@code equals}, so this record keeps its own copies,
 * hands out copies, and compares stacks by content. Minecraft compares components with
 * {@code equals} to decide whether a stack changed, so this matters for syncing.
 */
public record MultitoolContents(List<ItemStack> tools, int activeIndex) {
	public static final MultitoolContents EMPTY = new MultitoolContents(List.of(), -1);

	public static final Codec<MultitoolContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ItemStack.CODEC.listOf().optionalFieldOf("tools", List.of()).forGetter(MultitoolContents::tools),
			Codec.INT.optionalFieldOf("active_index", -1).forGetter(MultitoolContents::activeIndex)
	).apply(instance, MultitoolContents::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, MultitoolContents> STREAM_CODEC = StreamCodec.composite(
			ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), MultitoolContents::tools,
			ByteBufCodecs.VAR_INT, MultitoolContents::activeIndex,
			MultitoolContents::new
	);

	public MultitoolContents {
		List<ItemStack> copies = new ArrayList<>(tools.size());

		for (ItemStack stack : tools) {
			if (!stack.isEmpty()) {
				copies.add(stack.copy());
			}
		}

		tools = List.copyOf(copies);
	}

	public static MultitoolContents of(List<ItemStack> stacks, int activeIndex) {
		return new MultitoolContents(stacks, activeIndex);
	}

	public List<ItemStack> createStacks() {
		List<ItemStack> stacks = new ArrayList<>(tools.size() + 1);

		for (ItemStack stack : tools) {
			stacks.add(stack.copy());
		}

		return stacks;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}

		if (!(other instanceof MultitoolContents that) || activeIndex != that.activeIndex || tools.size() != that.tools.size()) {
			return false;
		}

		for (int i = 0; i < tools.size(); i++) {
			if (!ItemStack.matches(tools.get(i), that.tools.get(i))) {
				return false;
			}
		}

		return true;
	}

	@Override
	public int hashCode() {
		int hash = activeIndex;

		for (ItemStack stack : tools) {
			hash = 31 * hash + stack.getItem().hashCode();
			hash = 31 * hash + stack.getCount();
		}

		return hash;
	}
}
