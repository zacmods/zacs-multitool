package com.zacmods.multitool.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;

import com.zacmods.multitool.MorphPayload;
import com.zacmods.multitool.MultitoolConfig;
import com.zacmods.multitool.MultitoolLogic;
import com.zacmods.multitool.MultitoolTooltip;
import com.zacmods.multitool.ToolType;

/**
 * The client decides which tool fits, switches it in its own hand straight away (so mining
 * speed is right from the first tick), and tells the server. That message goes out before the
 * vanilla mining/attack/use packet, so the server switches first too.
 */
public class MultitoolClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Left-click a block: pick the best tool for mining it.
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
				request(player, MultitoolLogic.bestForBlock(player.getMainHandItem(), level.getBlockState(pos)));
			}

			return InteractionResult.PASS;
		});

		// Right-click a block: hoe for tilling, axe for stripping, and so on.
		UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
				request(player, MultitoolLogic.bestForUse(
						player.getMainHandItem(), level.getBlockState(hitResult.getBlockPos()), player.isSecondaryUseActive()));
			}

			return InteractionResult.PASS;
		});

		// Hit a mob: sword (or axe).
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (level.isClientSide() && MultitoolConfig.get().switchToWeaponForMobs) {
				request(player, MultitoolLogic.bestForAttack(player.getMainHandItem(), entity));
			}

			return InteractionResult.PASS;
		});

		// Right-click a sheep and similar: shears.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND) {
				request(player, MultitoolLogic.bestForEntityUse(player.getMainHandItem(), entity));
			}

			return InteractionResult.PASS;
		});

		// Looking at a mob: get the sword out before the first swing, so its damage and attack
		// speed are already in effect when you hit.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			LocalPlayer player = client.player;

			if (player == null || client.gui.screen() != null || !MultitoolConfig.get().switchToWeaponForMobs) {
				return;
			}

			if (client.hitResult instanceof EntityHitResult entityHit) {
				request(player, MultitoolLogic.bestForAttack(player.getMainHandItem(), entityHit.getEntity()));
			}
		});

		// Opening any inventory screen folds the multitool, so it can be loaded and unloaded.
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof AbstractContainerScreen<?> && client.player != null) {
				ItemStack held = client.player.getMainHandItem();

				if (MultitoolLogic.isUnfolded(held)) {
					switchTo(client.player, MultitoolLogic.fold(held), MorphPayload.FOLD);
				}
			}
		});

		// An unfolded multitool looks like the plain tool, so its tooltip lists what's inside.
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!MultitoolLogic.isUnfolded(stack)) {
				return;
			}

			List<Component> extra = new ArrayList<>();
			extra.add(Component.translatable("tooltip.zacs_multitool.unfolded").withStyle(ChatFormatting.GOLD));
			MultitoolTooltip.addToolLines(MultitoolLogic.allTools(stack), MultitoolLogic.activeType(stack), extra::add);
			lines.addAll(Math.min(1, lines.size()), extra);
		});
	}

	/** Switch to {@code type} locally and ask the server to do the same. Does nothing for null. */
	private static void request(Player player, ToolType type) {
		if (type == null || !(player instanceof LocalPlayer local) || local != Minecraft.getInstance().player) {
			return;
		}

		ItemStack held = local.getMainHandItem();
		ItemStack result = MultitoolLogic.unfold(held, type);

		if (result != held) {
			switchTo(local, result, type.ordinal());
		}
	}

	private static void switchTo(LocalPlayer player, ItemStack result, int toolId) {
		player.setItemInHand(InteractionHand.MAIN_HAND, result);
		// Vanilla only reports a hotbar change on the next tick. Report it now, or a switch made
		// in the same tick would reach the server while it still thinks another slot is selected.
		player.connection.send(new ServerboundSetCarriedItemPacket(player.getInventory().getSelectedSlot()));
		ClientPlayNetworking.send(new MorphPayload(toolId));
	}
}
