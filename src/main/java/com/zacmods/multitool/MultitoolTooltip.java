package com.zacmods.multitool;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/** Tooltip lines listing what's inside a multitool. Used for both forms. */
public final class MultitoolTooltip {
	private MultitoolTooltip() {
	}

	/**
	 * @param tools  every stored tool, in order
	 * @param active the tool currently in hand, or null when folded
	 */
	public static void addToolLines(List<ItemStack> tools, ToolType active, Consumer<Component> out) {
		if (tools.isEmpty()) {
			out.accept(Component.translatable("tooltip.zacs_multitool.empty").withStyle(ChatFormatting.GRAY));
			return;
		}

		out.accept(Component.translatable("tooltip.zacs_multitool.contains").withStyle(ChatFormatting.GRAY));

		for (ItemStack tool : tools) {
			ToolType type = ToolType.of(tool);
			boolean inHand = active != null && type == active;

			MutableComponent line = Component.literal(inHand ? " ▶ " : " • ")
					.append(tool.getHoverName())
					.withStyle(inHand ? ChatFormatting.WHITE : ChatFormatting.GRAY);

			if (tool.isDamageableItem()) {
				int left = tool.getMaxDamage() - tool.getDamageValue();
				ChatFormatting color = MultitoolLogic.isWornOut(tool) ? ChatFormatting.RED : ChatFormatting.DARK_GRAY;
				line.append(Component.literal(" (" + left + "/" + tool.getMaxDamage() + ")").withStyle(color));
			}

			out.accept(line);
		}
	}
}
