package com.zacmods.multitool;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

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
 */
public record MultitoolContents(List<ItemStackTemplate> tools, int activeIndex) {
	public static final MultitoolContents EMPTY = new MultitoolContents(List.of(), -1);

	public static final Codec<MultitoolContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ItemStackTemplate.CODEC.listOf().optionalFieldOf("tools", List.of()).forGetter(MultitoolContents::tools),
			Codec.INT.optionalFieldOf("active_index", -1).forGetter(MultitoolContents::activeIndex)
	).apply(instance, MultitoolContents::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, MultitoolContents> STREAM_CODEC = StreamCodec.composite(
			ItemStackTemplate.STREAM_CODEC.apply(ByteBufCodecs.list()), MultitoolContents::tools,
			ByteBufCodecs.VAR_INT, MultitoolContents::activeIndex,
			MultitoolContents::new
	);

	public MultitoolContents {
		tools = List.copyOf(tools);
	}

	public static MultitoolContents of(List<ItemStack> stacks, int activeIndex) {
		List<ItemStackTemplate> templates = new ArrayList<>(stacks.size());

		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				templates.add(ItemStackTemplate.fromNonEmptyStack(stack));
			}
		}

		return new MultitoolContents(templates, activeIndex);
	}

	public List<ItemStack> createStacks() {
		List<ItemStack> stacks = new ArrayList<>(tools.size() + 1);

		for (ItemStackTemplate template : tools) {
			stacks.add(template.create());
		}

		return stacks;
	}
}
