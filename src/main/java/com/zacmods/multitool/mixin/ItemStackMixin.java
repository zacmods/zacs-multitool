package com.zacmods.multitool.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.zacmods.multitool.MultitoolConfig;
import com.zacmods.multitool.MultitoolLogic;

/**
 * Keeps the other stored tools safe when the tool in hand is about to break.
 *
 * <p>Vanilla would delete the broken stack, and with it the tools stored on it. Instead:
 * <ul>
 *   <li>Protection on (default): the tool stops at 1 durability and the multitool folds up.
 *   That tool is skipped until it's repaired.</li>
 *   <li>Protection off: the tool breaks as normal, and a folded multitool with the other
 *   tools takes its place in your hand.</li>
 * </ul>
 *
 * <p>In 1.21.1 the hook point is the {@code shrink(1)} call in {@code hurtAndBreak}, which only
 * runs once Unbreaking has been applied and the new damage has reached the maximum.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(
			method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"),
			cancellable = true
	)
	private void zacs_multitool$beforeBreak(int amount, ServerLevel level, ServerPlayer player, Consumer<Item> onBreak, CallbackInfo ci) {
		ItemStack self = (ItemStack) (Object) this;

		if (player == null || !MultitoolLogic.isUnfolded(self)) {
			return;
		}

		InteractionHand hand;

		if (player.getMainHandItem() == self) {
			hand = InteractionHand.MAIN_HAND;
		} else if (player.getOffhandItem() == self) {
			hand = InteractionHand.OFF_HAND;
		} else {
			return;
		}

		if (MultitoolConfig.get().protectToolsFromBreaking) {
			self.setDamageValue(self.getMaxDamage() - 1);
			player.setItemInHand(hand, MultitoolLogic.fold(self));
			player.displayClientMessage(Component.translatable("message.zacs_multitool.protected", self.getHoverName()), true);
			ci.cancel();
			return;
		}

		// Swap in a folded multitool holding the other tools. Vanilla then "breaks" the old
		// stack, which is no longer in the inventory, so only the worn-out tool is lost.
		player.setItemInHand(hand, MultitoolLogic.foldWithoutActive(self));
	}
}
