package com.zacmods.multitool.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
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
 * <p>NeoForge has two applyDamage methods. All damage goes through the LivingEntity one; the
 * ServerPlayer one is an unused leftover, so the full method signature below matters.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "applyDamage(ILnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V", at = @At("HEAD"), cancellable = true)
	private void zacs_multitool$beforeBreak(int newDamage, LivingEntity owner, Consumer<?> onBreak, CallbackInfo ci) {
		ItemStack self = (ItemStack) (Object) this;

		if (!(owner instanceof ServerPlayer player) || !MultitoolLogic.isUnfolded(self) || newDamage < self.getMaxDamage()) {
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
			player.sendOverlayMessage(Component.translatable("message.zacs_multitool.protected", self.getHoverName()));
			ci.cancel();
			return;
		}

		// Swap in a folded multitool holding the other tools. Vanilla then "breaks" the old
		// stack, which is no longer in the inventory, so only the worn-out tool is lost.
		player.setItemInHand(hand, MultitoolLogic.foldWithoutActive(self));
	}
}
