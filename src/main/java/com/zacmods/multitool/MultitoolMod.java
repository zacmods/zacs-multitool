package com.zacmods.multitool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

import com.zacmods.multitool.client.MultitoolClient;

@Mod(MultitoolMod.MOD_ID)
public class MultitoolMod {
	public static final String MOD_ID = "zacs_multitool";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

	public static final RegistryObject<MultitoolItem> MULTITOOL = ITEMS.register("multitool",
			() -> new MultitoolItem(new Item.Properties().stacksTo(1)));

	public MultitoolMod() {
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		MultitoolConfig.load();

		ITEMS.register(modBus);
		MorphPayload.register();

		modBus.addListener(MultitoolMod::addToCreativeTab);
		MinecraftForge.EVENT_BUS.addListener(MultitoolMod::onServerTick);

		if (FMLEnvironment.dist.isClient()) {
			MultitoolClient.init();
		}

		LOGGER.info("Multitool loaded");
	}

	public static ResourceLocation id(String path) {
		return new ResourceLocation(MOD_ID, path);
	}

	private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			event.accept(MULTITOOL.get());
		}
	}

	private static void onServerTick(TickEvent.ServerTickEvent event) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();

		if (event.phase == TickEvent.Phase.END && server != null) {
			foldIdleMultitools(server);
		}
	}

	/** The client asks to switch tools. The server only checks the multitool really holds that tool. */
	static void handleMorph(ServerPlayer player, int toolId) {
		if (player == null) {
			return;
		}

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
