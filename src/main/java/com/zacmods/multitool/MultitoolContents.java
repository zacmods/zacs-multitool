package com.zacmods.multitool;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * The tools stored in a multitool, kept in the stack's NBT under {@link #TAG}.
 *
 * <p>On the multitool item itself ("folded" form), {@code tools} is every stored tool and
 * {@code activeIndex} is -1.
 *
 * <p>While the multitool is in use it has turned into one of its real tools (say, a diamond
 * pickaxe). That stack carries this data too: {@code tools} holds the <em>other</em> tools
 * and {@code activeIndex} is where the tool in hand slots back into the list, so the order
 * never changes.
 *
 * <p>Minecraft 1.20.1 compares stacks by their NBT, so a multitool syncs and compares like
 * any other item. Every tool passes through save-and-load once on the way in, so a tool
 * reads back exactly as it was written and repeated folding never changes the NBT.
 */
public record MultitoolContents(List<ItemStack> tools, int activeIndex) {
	public static final String TAG = "zacs_multitool:contents";
	private static final String TOOLS = "Tools";
	private static final String ACTIVE_INDEX = "ActiveIndex";

	public static final MultitoolContents EMPTY = new MultitoolContents(List.of(), -1);

	public MultitoolContents {
		List<ItemStack> copies = new ArrayList<>(tools.size());

		for (ItemStack stack : tools) {
			if (!stack.isEmpty()) {
				copies.add(normalized(stack));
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

	/** True if {@code stack} carries multitool data. */
	public static boolean isOn(ItemStack stack) {
		CompoundTag tag = stack.getTag();
		return tag != null && tag.contains(TAG, Tag.TAG_COMPOUND);
	}

	/** The multitool data on {@code stack}, or null if it has none. */
	public static MultitoolContents get(ItemStack stack) {
		if (!isOn(stack)) {
			return null;
		}

		CompoundTag data = stack.getTag().getCompound(TAG);
		ListTag list = data.getList(TOOLS, Tag.TAG_COMPOUND);
		List<ItemStack> tools = new ArrayList<>(list.size());

		for (int i = 0; i < list.size(); i++) {
			tools.add(ItemStack.of(list.getCompound(i)));
		}

		int active = data.contains(ACTIVE_INDEX, Tag.TAG_INT) ? data.getInt(ACTIVE_INDEX) : -1;
		return new MultitoolContents(tools, active);
	}

	/** Writes this data onto {@code stack}, replacing any that was there. */
	public void writeTo(ItemStack stack) {
		ListTag list = new ListTag();

		for (ItemStack tool : tools) {
			list.add(tool.save(new CompoundTag()));
		}

		CompoundTag data = new CompoundTag();
		data.put(TOOLS, list);
		data.putInt(ACTIVE_INDEX, activeIndex);
		stack.getOrCreateTag().put(TAG, data);
	}

	/** Removes the multitool data from {@code stack}, leaving no empty tag behind. */
	public static void removeFrom(ItemStack stack) {
		stack.removeTagKey(TAG);
	}

	private static ItemStack normalized(ItemStack stack) {
		return ItemStack.of(stack.save(new CompoundTag()));
	}
}
