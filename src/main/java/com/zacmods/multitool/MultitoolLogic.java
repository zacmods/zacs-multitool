package com.zacmods.multitool;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Everything the multitool does to item stacks, with no side effects. Client and server both
 * call these, so they always agree on the result.
 *
 * <p>Two forms:
 * <ul>
 *   <li><b>Folded</b>: the multitool item holding every tool in its {@link MultitoolContents}.</li>
 *   <li><b>Unfolded</b>: the real tool in use (say, a diamond pickaxe) with the other tools in its
 *   {@link MultitoolContents}. Vanilla handles mining, enchantments and durability for it.</li>
 * </ul>
 */
public final class MultitoolLogic {
	private MultitoolLogic() {
	}

	// ---------------------------------------------------------------- forms

	public static boolean isFolded(ItemStack stack) {
		return stack.is(MultitoolMod.MULTITOOL.get());
	}

	public static boolean isUnfolded(ItemStack stack) {
		return !stack.isEmpty() && !stack.is(MultitoolMod.MULTITOOL.get()) && stack.has(MultitoolMod.CONTENTS.get());
	}

	public static boolean isMultitool(ItemStack stack) {
		return isFolded(stack) || isUnfolded(stack);
	}

	/** The tool type of a loose tool that could be put in a multitool, or null. */
	public static ToolType loadableType(ItemStack stack) {
		if (stack.isEmpty() || stack.getCount() != 1 || stack.has(MultitoolMod.CONTENTS.get()) || stack.is(MultitoolMod.MULTITOOL.get())) {
			return null;
		}

		return ToolType.of(stack);
	}

	/** The type of tool currently in hand, or null when folded. */
	public static ToolType activeType(ItemStack held) {
		return isUnfolded(held) ? ToolType.of(held) : null;
	}

	private static MultitoolContents contents(ItemStack stack) {
		MultitoolContents contents = stack.get(MultitoolMod.CONTENTS.get());
		return contents != null ? contents : MultitoolContents.EMPTY;
	}

	private static int activeIndex(ItemStack held) {
		if (!isUnfolded(held)) {
			return -1;
		}

		MultitoolContents contents = contents(held);
		return Math.max(0, Math.min(contents.activeIndex(), contents.tools().size()));
	}

	/** Every stored tool in order, including the one in hand (as a clean copy). */
	public static List<ItemStack> allTools(ItemStack held) {
		List<ItemStack> tools = contents(held).createStacks();

		if (isUnfolded(held)) {
			ItemStack active = held.copy();
			active.remove(MultitoolMod.CONTENTS.get());
			tools.add(activeIndex(held), active);
		}

		return tools;
	}

	/** Builds the stack for this tool list with tool {@code active} in hand, or folded if -1. */
	public static ItemStack build(List<ItemStack> tools, int active) {
		if (active < 0 || active >= tools.size()) {
			ItemStack folded = new ItemStack(MultitoolMod.MULTITOOL.get());
			folded.set(MultitoolMod.CONTENTS.get(), MultitoolContents.of(tools, -1));
			return folded;
		}

		List<ItemStack> others = new ArrayList<>(tools);
		ItemStack inHand = others.remove(active).copy();
		inHand.set(MultitoolMod.CONTENTS.get(), MultitoolContents.of(others, active));
		return inHand;
	}

	/** Returns the folded multitool. Returns {@code held} itself if it is already folded or not a multitool. */
	public static ItemStack fold(ItemStack held) {
		return isUnfolded(held) ? build(allTools(held), -1) : held;
	}

	/** The folded multitool holding every tool except the one in hand (used when that tool breaks). */
	public static ItemStack foldWithoutActive(ItemStack held) {
		return build(contents(held).createStacks(), -1);
	}

	/**
	 * Returns the stack with the tool of {@code type} in hand. Returns {@code held} itself if that
	 * tool is already in hand, or the multitool doesn't hold a usable one.
	 */
	public static ItemStack unfold(ItemStack held, ToolType type) {
		if (!isMultitool(held) || type == null) {
			return held;
		}

		List<ItemStack> tools = allTools(held);
		int index = indexOf(tools, type);

		if (index < 0 || index == activeIndex(held)) {
			return held;
		}

		return build(tools, index);
	}

	private static int indexOf(List<ItemStack> tools, ToolType type) {
		boolean protect = MultitoolConfig.get().protectToolsFromBreaking;

		for (int i = 0; i < tools.size(); i++) {
			ItemStack tool = tools.get(i);

			if (type.matches(tool) && !(protect && isWornOut(tool))) {
				return i;
			}
		}

		return -1;
	}

	public static boolean has(ItemStack held, ToolType type) {
		return indexOf(allTools(held), type) >= 0;
	}

	/** True when one more use would break the tool. */
	public static boolean isWornOut(ItemStack tool) {
		return tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() <= 1;
	}

	// ---------------------------------------------------------------- loading (folded form only)

	/**
	 * Puts a tool into a folded multitool, changing {@code folded} in place. Returns the tool of
	 * the same type it replaced, or EMPTY. Returns {@code tool} unchanged if it can't go in.
	 */
	public static ItemStack insert(ItemStack folded, ItemStack tool) {
		ToolType type = loadableType(tool);

		if (!isFolded(folded) || type == null) {
			return tool;
		}

		List<ItemStack> tools = allTools(folded);
		ItemStack replaced = ItemStack.EMPTY;
		boolean placed = false;

		for (int i = 0; i < tools.size(); i++) {
			if (type.matches(tools.get(i))) {
				replaced = tools.set(i, tool.copy());
				placed = true;
				break;
			}
		}

		if (!placed) {
			tools.add(tool.copy());
		}

		folded.set(MultitoolMod.CONTENTS.get(), MultitoolContents.of(tools, -1));
		return replaced;
	}

	/** Takes the last tool out of a folded multitool, changing it in place. Returns EMPTY if there was none. */
	public static ItemStack removeLast(ItemStack folded) {
		if (!isFolded(folded)) {
			return ItemStack.EMPTY;
		}

		List<ItemStack> tools = allTools(folded);

		if (tools.isEmpty()) {
			return ItemStack.EMPTY;
		}

		ItemStack removed = tools.remove(tools.size() - 1);
		folded.set(MultitoolMod.CONTENTS.get(), MultitoolContents.of(tools, -1));
		return removed;
	}

	// ---------------------------------------------------------------- choosing a tool

	/**
	 * Picks the tool to mine {@code state} with, or null to keep what's in hand.
	 * Rules: shears win on {@link ModTags#PREFER_SHEARS} blocks; if the block needs the right
	 * tool to drop anything, only right tools count; otherwise the fastest tool wins. Ties go
	 * to the tool already in hand, so it doesn't swap for no reason.
	 */
	public static ToolType bestForBlock(ItemStack held, BlockState state) {
		if (!isMultitool(held)) {
			return null;
		}

		if (state.is(ModTags.PREFER_SHEARS) && has(held, ToolType.SHEARS)) {
			return pick(held, ToolType.SHEARS);
		}

		boolean protect = MultitoolConfig.get().protectToolsFromBreaking;
		boolean needsRightTool = state.requiresCorrectToolForDrops();
		ItemStack best = null;
		float bestSpeed = 1.0F;

		for (ItemStack tool : allTools(held)) {
			if (protect && isWornOut(tool)) {
				continue;
			}

			boolean correct = tool.isCorrectToolForDrops(state);

			if (needsRightTool && !correct) {
				continue;
			}

			float speed = tool.getDestroySpeed(state);

			if (speed > bestSpeed || (best == null && needsRightTool && correct)) {
				best = tool;
				bestSpeed = speed;
			}
		}

		if (best == null) {
			return null;
		}

		if (isUnfolded(held)) {
			boolean currentOk = !needsRightTool || held.isCorrectToolForDrops(state);

			if (currentOk && held.getDestroySpeed(state) >= bestSpeed) {
				return null;
			}
		}

		return pick(held, ToolType.of(best));
	}

	/** Picks the tool for right-clicking a block, or null. Sneaking swaps hoe (till) for shovel (path). */
	public static ToolType bestForUse(ItemStack held, BlockState state, boolean sneaking) {
		if (!isMultitool(held)) {
			return null;
		}

		if (state.is(ModTags.RIGHT_CLICK_HOE)) {
			return sneaking
					? firstAvailable(held, ToolType.SHOVEL, ToolType.HOE)
					: firstAvailable(held, ToolType.HOE, ToolType.SHOVEL);
		}

		if (state.is(ModTags.RIGHT_CLICK_SHOVEL)) {
			return firstAvailable(held, ToolType.SHOVEL);
		}

		if (state.is(ModTags.RIGHT_CLICK_SHEARS)) {
			return firstAvailable(held, ToolType.SHEARS);
		}

		if (state.is(ModTags.RIGHT_CLICK_AXE) || isScrapableCopper(state.getBlock())) {
			return firstAvailable(held, ToolType.AXE);
		}

		return null;
	}

	/** Picks a weapon for hitting a mob: sword first, then axe. */
	public static ToolType bestForAttack(ItemStack held, Entity target) {
		if (!isMultitool(held) || !(target instanceof LivingEntity)) {
			return null;
		}

		return firstAvailable(held, ToolType.SWORD, ToolType.AXE);
	}

	/** Picks shears for right-clicking a sheep, mooshroom, snow golem and the like. */
	public static ToolType bestForEntityUse(ItemStack held, Entity target) {
		if (isMultitool(held) && target instanceof Shearable shearable && shearable.readyForShearing()) {
			return firstAvailable(held, ToolType.SHEARS);
		}

		return null;
	}

	private static boolean isScrapableCopper(Block block) {
		return WeatheringCopper.PREVIOUS_BY_BLOCK.get().containsKey(block)
				|| HoneycombItem.WAX_OFF_BY_BLOCK.get().containsKey(block);
	}

	/** First listed type the multitool has; null if none, or if that one is already in hand. */
	private static ToolType firstAvailable(ItemStack held, ToolType... types) {
		for (ToolType type : types) {
			if (has(held, type)) {
				return pick(held, type);
			}
		}

		return null;
	}

	private static ToolType pick(ItemStack held, ToolType type) {
		return type == activeType(held) ? null : type;
	}
}
