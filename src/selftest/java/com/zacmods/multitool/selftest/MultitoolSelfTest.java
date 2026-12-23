package com.zacmods.multitool.selftest;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

import com.zacmods.multitool.MultitoolConfig;
import com.zacmods.multitool.MultitoolContents;
import com.zacmods.multitool.MultitoolLogic;
import com.zacmods.multitool.MultitoolMod;
import com.zacmods.multitool.ToolType;

/** Runs the mod's rules inside a real server. The boot test looks for the SELFTEST lines in the log. */
@Mod("multitool_selftest")
public class MultitoolSelfTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("selftest");
	private int failures;

	public MultitoolSelfTest() {
		if (FMLEnvironment.dist.isClient()) {
			new ClientCheck();
		} else {
			ServerStartedEvent.BUS.addListener(this::run);
		}
	}

	private void run(ServerStartedEvent event) {
		try {
			ServerLevel level = event.getServer().overworld();
			loading();
			choosing(level);
			saving(level);
			check("recipe loaded", event.getServer().getRecipeManager()
					.byKey(ResourceKey.create(Registries.RECIPE, MultitoolMod.id("multitool"))).isPresent());
			breaking(new TestPlayer(level));
		} catch (Throwable t) {
			failures++;
			LOGGER.error("SELFTEST FAIL: crashed", t);
		}

		LOGGER.info(failures == 0 ? "SELFTEST PASSED" : "SELFTEST FAILED");
	}

	private void loading() {
		ItemStack full = full();
		check("holds six tools", MultitoolLogic.allTools(full).size() == 6);
		ItemStack old = MultitoolLogic.insert(full, new ItemStack(Items.DIAMOND_PICKAXE));
		check("same type swaps", old.is(Items.IRON_PICKAXE) && MultitoolLogic.allTools(full).size() == 6);
		check("refuses other items", MultitoolLogic.insert(full, new ItemStack(Items.STICK)).is(Items.STICK));
		check("takes the last tool out", MultitoolLogic.removeLast(full).is(Items.IRON_SWORD)
				&& MultitoolLogic.allTools(full).size() == 5);
	}

	private void choosing(ServerLevel level) {
		ItemStack full = full();
		mines(full, "stone", ToolType.PICKAXE);
		mines(full, "oak_log", ToolType.AXE);
		mines(full, "dirt", ToolType.SHOVEL);
		mines(full, "cobweb", ToolType.SHEARS);
		uses(full, "grass_block", false, ToolType.HOE);
		uses(full, "grass_block", true, ToolType.SHOVEL);
		uses(full, "oak_log", false, ToolType.AXE);
		uses(full, "exposed_copper", false, ToolType.AXE);
		uses(full, "waxed_copper_block", false, ToolType.AXE);
		uses(full, "copper_block", false, null);
		uses(full, "pumpkin", false, ToolType.SHEARS);

		Entity sheep = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("sheep"))
				.create(level, EntitySpawnReason.COMMAND);
		check("shears for sheep", MultitoolLogic.bestForEntityUse(full, sheep) == ToolType.SHEARS);
		check("sword for mobs", MultitoolLogic.bestForAttack(full, sheep) == ToolType.SWORD);
	}

	private void saving(ServerLevel level) {
		ItemStack held = MultitoolLogic.unfold(full(), ToolType.AXE);
		check("turns into the real tool", held.is(Items.IRON_AXE) && MultitoolLogic.isUnfolded(held));
		check("folds back in the same order", ItemStack.matches(MultitoolLogic.fold(held), full()));

		var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var saved = ItemStack.CODEC.encodeStart(ops, held).getOrThrow();
		check("survives saving", ItemStack.matches(ItemStack.CODEC.parse(ops, saved).getOrThrow(), held));
	}

	/** The important one: other stored tools must never vanish with the tool that breaks. */
	private void breaking(ServerPlayer player) {
		MultitoolConfig config = MultitoolConfig.get();
		boolean before = config.protectToolsFromBreaking;

		try {
			config.protectToolsFromBreaking = true;
			ItemStack result = wearOut(player);
			List<ItemStack> tools = MultitoolLogic.allTools(result);
			check("protected: folds with all six tools", MultitoolLogic.isFolded(result) && tools.size() == 6);
			check("protected: pickaxe stops at 1 durability", tools.get(0).is(Items.IRON_PICKAXE)
					&& tools.get(0).getMaxDamage() - tools.get(0).getDamageValue() == 1);
			check("protected: worn-out pickaxe is skipped", MultitoolLogic.unfold(result, ToolType.PICKAXE) == result);

			config.protectToolsFromBreaking = false;
			result = wearOut(player);
			check("unprotected: the other five tools survive", MultitoolLogic.isFolded(result)
					&& MultitoolLogic.allTools(result).size() == 5 && !MultitoolLogic.has(result, ToolType.PICKAXE));
		} finally {
			config.protectToolsFromBreaking = before;
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		}
	}

	private static ItemStack wearOut(ServerPlayer player) {
		ItemStack held = MultitoolLogic.unfold(full(), ToolType.PICKAXE);
		held.setDamageValue(held.getMaxDamage() - 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		held.hurtAndBreak(5, player, EquipmentSlot.MAINHAND);
		return player.getMainHandItem();
	}

	static ItemStack full() {
		ItemStack multitool = new ItemStack(MultitoolMod.MULTITOOL.get());
		multitool.set(MultitoolMod.CONTENTS.get(), MultitoolContents.of(List.of(
				new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.IRON_SHOVEL),
				new ItemStack(Items.IRON_HOE), new ItemStack(Items.SHEARS), new ItemStack(Items.IRON_SWORD)), -1));
		return multitool;
	}

	static BlockState block(String name) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name)).defaultBlockState();
	}

	private void mines(ItemStack held, String block, ToolType expected) {
		ToolType actual = MultitoolLogic.bestForBlock(held, block(block));
		check("mining " + block + " picks " + expected + " (got " + actual + ")", actual == expected);
	}

	private void uses(ItemStack held, String block, boolean sneaking, ToolType expected) {
		ToolType actual = MultitoolLogic.bestForUse(held, block(block), sneaking);
		check("right-clicking " + block + (sneaking ? " sneaking" : "") + " picks " + expected + " (got " + actual + ")", actual == expected);
	}

	private void check(String what, boolean ok) {
		if (ok) {
			LOGGER.info("SELFTEST ok: {}", what);
		} else {
			failures++;
			LOGGER.error("SELFTEST FAIL: {}", what);
		}
	}

	/** A player with no connection, so messages to it go nowhere. */
	private static class TestPlayer extends ServerPlayer {
		TestPlayer(ServerLevel level) {
			super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "selftest"), ClientInformation.createDefault());
		}

		@Override
		public void sendOverlayMessage(Component message) {
		}
	}
}
