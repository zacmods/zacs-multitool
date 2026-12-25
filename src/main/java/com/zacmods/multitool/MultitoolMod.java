package com.zacmods.multitool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class MultitoolMod implements ModInitializer {
	public static final String MOD_ID = "zacs_multitool";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final Item MULTITOOL = Registry.register(
			BuiltInRegistries.ITEM,
			id("multitool"),
			new MultitoolItem(new Item.Properties().stacksTo(1))
	);

	public static ResourceLocation id(String path) {
		return new ResourceLocation(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		MultitoolConfig.load();

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(MULTITOOL));

		// Arrives on the network thread. Running it on the server thread keeps it in order with
		// the vanilla packets that follow it, which are queued there the same way.
		ServerPlayNetworking.registerGlobalReceiver(MorphPayload.ID, (server, player, handler, buf, responseSender) -> {
			int toolId = MorphPayload.read(buf);
			server.execute(() -> handleMorph(player, toolId));
		});

		ServerTickEvents.END_SERVER_TICK.register(MultitoolMod::foldIdleMultitools);

		LOGGER.info("Multitool loaded");
	}

	/** The client asks to switch tools. The server only checks the multitool really holds that tool. */
	private static void handleMorph(ServerPlayer player, int toolId) {
		ItemStack held = player.getMainHandItem();

		if (!MultitoolLogic.isMultitool(held)) {
			return;
		}

		ItemStack result = toolId == MorphPayload.FOLD
				? MultitoolLogic.fold(held)
				: MultitoolLogic.unfold(held, ToolType.byId(toolId));

		if (result != held) {
			player.setItemInHand(InteractionHand.MAIN_HAND, result);
		}
	}

	/**
	 * Only the selected hotbar slot may hold an unfolded multitool, and only while no menu is
	 * open. Anything else is folded back up, so it can be loaded and unloaded like normal.
	 */
	private static void foldIdleMultitools(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Inventory inventory = player.getInventory();
			boolean menuOpen = player.containerMenu != player.inventoryMenu;
			int selected = inventory.selected;

			for (int i = 0; i < inventory.getContainerSize(); i++) {
				if (i == selected && !menuOpen) {
					continue;
				}

				ItemStack stack = inventory.getItem(i);

				if (MultitoolLogic.isUnfolded(stack)) {
					inventory.setItem(i, MultitoolLogic.fold(stack));
				}
			}

			ItemStack carried = player.containerMenu.getCarried();

			if (MultitoolLogic.isUnfolded(carried)) {
				player.containerMenu.setCarried(MultitoolLogic.fold(carried));
			}
		}
	}
}
