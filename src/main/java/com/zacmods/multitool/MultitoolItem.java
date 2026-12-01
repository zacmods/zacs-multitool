package com.zacmods.multitool;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * The folded multitool. Loads like a bundle:
 * <ul>
 *   <li>Holding a tool on the cursor, left-click the multitool: the tool goes in (and an
 *   existing tool of the same type comes out onto the cursor).</li>
 *   <li>Empty cursor, right-click the multitool: the last tool comes out.</li>
 *   <li>Holding the multitool on the cursor, right-click a tool: the tool goes in.
 *   Right-click an empty slot: the last tool comes out into it.</li>
 * </ul>
 */
public class MultitoolItem extends Item {
	public MultitoolItem(Properties properties) {
		super(properties);
	}

	/** The multitool is on the cursor and was clicked onto {@code slot}. */
	@Override
	public boolean overrideStackedOnOther(ItemStack self, Slot slot, ClickAction clickAction, Player player) {
		if (self.getCount() != 1 || clickAction != ClickAction.SECONDARY || !slot.allowModification(player)) {
			return false;
		}

		ItemStack target = slot.getItem();

		if (target.isEmpty()) {
			ItemStack removed = MultitoolLogic.removeLast(self);

			if (removed.isEmpty()) {
				return false;
			}

			ItemStack leftover = slot.safeInsert(removed);

			if (!leftover.isEmpty()) {
				MultitoolLogic.insert(self, leftover);
			}

			playRemoveSound(player);
			return true;
		}

		if (MultitoolLogic.loadableType(target) == null) {
			return false;
		}

		ItemStack replaced = MultitoolLogic.insert(self, target);
		slot.set(replaced);
		playInsertSound(player);
		return true;
	}

	/** Something on the cursor ({@code other}) was clicked onto the multitool sitting in {@code slot}. */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction clickAction, Player player, SlotAccess carriedItem) {
		if (self.getCount() != 1 || !slot.allowModification(player)) {
			return false;
		}

		if (clickAction == ClickAction.PRIMARY && MultitoolLogic.loadableType(other) != null) {
			ItemStack replaced = MultitoolLogic.insert(self, other);
			carriedItem.set(replaced);
			playInsertSound(player);
			return true;
		}

		if (clickAction == ClickAction.SECONDARY && other.isEmpty()) {
			ItemStack removed = MultitoolLogic.removeLast(self);

			if (removed.isEmpty()) {
				return false;
			}

			carriedItem.set(removed);
			playRemoveSound(player);
			return true;
		}

		return false;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		List<ItemStack> tools = MultitoolLogic.allTools(stack);
		MultitoolTooltip.addToolLines(tools, null, builder);

		builder.accept(Component.translatable("tooltip.zacs_multitool.hint.add").withStyle(ChatFormatting.DARK_GRAY));
		builder.accept(Component.translatable("tooltip.zacs_multitool.hint.remove").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static void playInsertSound(Player player) {
		player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
	}

	private static void playRemoveSound(Player player) {
		player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
	}
}
