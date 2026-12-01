package com.zacmods.multitool;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Block tags that steer tool choice. Data packs can add to or replace them. */
public final class ModTags {
	/** Blocks where shears win whenever the multitool holds a pair (leaves, cobwebs, grass, vines...). */
	public static final TagKey<Block> PREFER_SHEARS = block("prefer_shears");

	/** Right-click picks the hoe (till). Sneak + right-click picks the shovel (path) instead. */
	public static final TagKey<Block> RIGHT_CLICK_HOE = block("right_click/hoe");
	/** Right-click picks the shovel (paths, putting out campfires). */
	public static final TagKey<Block> RIGHT_CLICK_SHOVEL = block("right_click/shovel");
	/** Right-click picks the axe (strip logs). Copper scraping/unwaxing is detected automatically. */
	public static final TagKey<Block> RIGHT_CLICK_AXE = block("right_click/axe");
	/** Right-click picks the shears (carve pumpkins, collect honeycomb). */
	public static final TagKey<Block> RIGHT_CLICK_SHEARS = block("right_click/shears");

	private ModTags() {
	}

	private static TagKey<Block> block(String path) {
		return TagKey.create(Registries.BLOCK, MultitoolMod.id(path));
	}
}
