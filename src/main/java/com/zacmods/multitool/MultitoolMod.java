package com.zacmods.multitool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(MultitoolMod.MOD_ID)
public class MultitoolMod {
	public static final String MOD_ID = "zacs_multitool";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Bump this when {@link MorphPayload} changes, so mismatched clients get a clear error. */
	private static final String NETWORK_VERSION = "1";

	private static final DeferredRegister.DataComponents COMPONENTS =
			DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MOD_ID);
	private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<MultitoolContents>> CONTENTS =
			COMPONENTS.registerComponentType("contents", builder -> builder
					.persistent(MultitoolContents.CODEC)
					.networkSynchronized(MultitoolContents.STREAM_CODEC));

	public static final DeferredItem<MultitoolItem> MULTITOOL = ITEMS.registerItem("multitool",
			properties -> new MultitoolItem(properties
					.stacksTo(1)
					.component(CONTENTS.get(), MultitoolContents.EMPTY)));

	public MultitoolMod(IEventBus modEventBus) {
		MultitoolConfig.load();

		COMPONENTS.register(modEventBus);
		ITEMS.register(modEventBus);

		modEventBus.addListener(MultitoolMod::addToCreativeTab);
		modEventBus.addListener(MultitoolMod::registerPayloads);
		NeoForge.EVENT_BUS.addListener(MultitoolMod::onServerTick);

		LOGGER.info("Multitool loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			event.accept(MULTITOOL.get());
		}
	}

	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		event.registrar(NETWORK_VERSION).playToServer(MorphPayload.TYPE, MorphPayload.CODEC, (payload, context) -> {
			if (context.player() instanceof ServerPlayer player) {
				handleMorph(player, payload.toolId());
			}
		});
	}

	private static void onServerTick(ServerTickEvent.Post event) {
		foldIdleMultitools(event.getServer());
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
			int selected = inventory.getSelectedSlot();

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
