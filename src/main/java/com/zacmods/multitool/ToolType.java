package com.zacmods.multitool;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;

/**
 * The kinds of tool a multitool can hold. Only one of each kind is allowed.
 * Detection uses item tags, so modded tools that are tagged correctly work too.
 */
public enum ToolType {
	PICKAXE,
	AXE,
	SHOVEL,
	HOE,
	SHEARS,
	SWORD;

	private static final ToolType[] VALUES = values();

	public boolean matches(ItemStack stack) {
		return switch (this) {
			case PICKAXE -> stack.is(ItemTags.PICKAXES);
			case AXE -> stack.is(ItemTags.AXES);
			case SHOVEL -> stack.is(ItemTags.SHOVELS);
			case HOE -> stack.is(ItemTags.HOES);
			case SHEARS -> stack.is(Items.SHEARS) || stack.is(ConventionalItemTags.SHEAR_TOOLS);
			case SWORD -> stack.is(ItemTags.SWORDS);
		};
	}

	/** Returns the tool type of a plain stack, or null if it isn't a supported tool. */
	public static ToolType of(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}

		for (ToolType type : VALUES) {
			if (type.matches(stack)) {
				return type;
			}
		}

		return null;
	}

	public static ToolType byId(int id) {
		return id >= 0 && id < VALUES.length ? VALUES[id] : null;
	}

	public String translationKey() {
		return "tooltip.zacs_multitool.type." + name().toLowerCase(java.util.Locale.ROOT);
	}
}
