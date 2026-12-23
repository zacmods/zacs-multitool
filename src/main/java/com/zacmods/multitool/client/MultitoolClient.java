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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.zacmods.multitool.MorphPayload;
import com.zacmods.multitool.MultitoolConfig;
import com.zacmods.multitool.MultitoolLogic;
import com.zacmods.multitool.MultitoolMod;
import com.zacmods.multitool.MultitoolTooltip;
import com.zacmods.multitool.ToolType;

/**
 * The client decides which tool fits, switches it in its own hand straight away (so mining
 * speed is right from the first tick), and tells the server. That message goes out before the
 * vanilla mining/attack/use packet, so the server switches first too.
 */
public final class MultitoolClient {
	private MultitoolClient() {
	}

	public static void init() {
		PlayerInteractEvent.LeftClickBlock.BUS.addListener(MultitoolClient::onStartMining);
		InputEvent.InteractionKeyMappingTriggered.Attack.BUS.addListener(MultitoolClient::onAttackKey);
		InputEvent.InteractionKeyMappingTriggered.UseItem.BUS.addListener(MultitoolClient::onUseKey);
		TickEvent.ClientTickEvent.Post.BUS.addListener(MultitoolClient::onClientTick);
		ScreenEvent.Init.Post.BUS.addListener(MultitoolClient::onScreenOpened);
		ItemTooltipEvent.BUS.addListener(MultitoolClient::onTooltip);
	}

	/** Left-click a block: pick the best tool for mining it. */
	private static void onStartMining(PlayerInteractEvent.LeftClickBlock event) {
		if (event.getLevel().isClientSide() && event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
			Player player = event.getEntity();
			request(player, MultitoolLogic.bestForBlock(player.getMainHandItem(), event.getLevel().getBlockState(event.getPos())));
		}
	}

	/**
	 * Right-clicks, and hitting mobs. Forge's own attack and use events come too late: the
	 * attack packet has already been sent, or the held item has already been looked up.
	 */
	private static void onAttackKey(InputEvent.InteractionKeyMappingTriggered.Attack event) {
		onClick(event, true);
	}

	private static void onUseKey(InputEvent.InteractionKeyMappingTriggered.UseItem event) {
		onClick(event, false);
	}

	private static void onClick(InputEvent.InteractionKeyMappingTriggered event, boolean attack) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		HitResult hit = client.hitResult;

		if (player == null || client.level == null || hit == null || event.getHand() != InteractionHand.MAIN_HAND) {
			return;
		}

		ItemStack held = player.getMainHandItem();

		if (attack) {
			// Hit a mob: sword (or axe).
			if (hit instanceof EntityHitResult entityHit && MultitoolConfig.get().switchToWeaponForMobs) {
				request(player, MultitoolLogic.bestForAttack(held, entityHit.getEntity()));
			}
		} else {
			if (hit instanceof EntityHitResult entityHit) {
				// Right-click a sheep and similar: shears.
				request(player, MultitoolLogic.bestForEntityUse(held, entityHit.getEntity()));
			} else if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
				// Right-click a block: hoe for tilling, axe for stripping, and so on.
				request(player, MultitoolLogic.bestForUse(
						held, client.level.getBlockState(blockHit.getBlockPos()), player.isSecondaryUseActive()));
			}
		}
	}

	/**
	 * Looking at a mob: get the sword out before the first swing, so its damage and attack
	 * speed are already in effect when you hit.
	 */
	private static void onClientTick(TickEvent.ClientTickEvent.Post event) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;

		if (player == null || client.gui.screen() != null || !MultitoolConfig.get().switchToWeaponForMobs) {
			return;
		}

		if (client.hitResult instanceof EntityHitResult entityHit) {
			request(player, MultitoolLogic.bestForAttack(player.getMainHandItem(), entityHit.getEntity()));
		}
	}

	/** Opening any inventory screen folds the multitool, so it can be loaded and unloaded. */
	private static void onScreenOpened(ScreenEvent.Init.Post event) {
		LocalPlayer player = Minecraft.getInstance().player;

		if (event.getScreen() instanceof AbstractContainerScreen<?> && player != null) {
			ItemStack held = player.getMainHandItem();

			if (MultitoolLogic.isUnfolded(held)) {
				switchTo(player, MultitoolLogic.fold(held), MorphPayload.FOLD);
			}
		}
	}

	/** An unfolded multitool looks like the plain tool, so its tooltip lists what's inside. */
	private static void onTooltip(ItemTooltipEvent event) {
		ItemStack stack = event.getItemStack();

		if (!MultitoolLogic.isUnfolded(stack)) {
			return;
		}

		List<Component> lines = event.getToolTip();
		List<Component> extra = new ArrayList<>();
		extra.add(Component.translatable("tooltip.zacs_multitool.unfolded").withStyle(ChatFormatting.GOLD));
		MultitoolTooltip.addToolLines(MultitoolLogic.allTools(stack), MultitoolLogic.activeType(stack), extra::add);
		lines.addAll(Math.min(1, lines.size()), extra);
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
		new MorphPayload(toolId).sendToServer();
	}
}
