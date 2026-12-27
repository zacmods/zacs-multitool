package com.zacmods.multitool.selftest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.zacmods.multitool.MultitoolLogic;
import com.zacmods.multitool.ToolType;

/**
 * Uses the multitool like a player would, in a real game window, and checks what the server saw.
 *
 * <p>The leaves are the important part. They break in one hit, and only drop as a block if the
 * server already had the shears out when that hit arrived, in the same tick as a hotbar change.
 */
final class ClientCheck {
	private static final Logger LOGGER = LoggerFactory.getLogger("clientcheck");
	private static final int SLOT = 3;

	private enum Step { WAIT, READY_TO_MINE, MINED, READY_TO_USE, USED, READY_TO_OPEN, OPENED, DONE }

	private volatile Step step = Step.WAIT;
	private volatile ServerPlayer player;
	private volatile BlockPos leaves;
	private volatile BlockPos log;
	private int serverTicks;
	private int clientTicks;
	private volatile int failures;

	ClientCheck() {
		new WorldOpener();
		MinecraftForge.EVENT_BUS.addListener(this::onJoin);
		MinecraftForge.EVENT_BUS.addListener(this::onServerTick);
		MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
	}

	private void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer joined) {
			player = joined;
		}
	}

	private void next(Step next) {
		serverTicks = 0;
		clientTicks = 0;
		step = next;
	}

	private void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END || player == null || ++serverTicks < (step == Step.WAIT ? 100 : 40)) {
			return;
		}

		ItemStack held = player.getMainHandItem();

		switch (step) {
			case WAIT -> {
				log = player.blockPosition().below();
				leaves = player.blockPosition().above().relative(player.getDirection(), 2);
				// Grass or leaf litter at the player's feet would catch the right-click instead.
				LOGGER.info("Clearing {} from the player's feet", player.level().getBlockState(player.blockPosition()));
				player.level().setBlockAndUpdate(player.blockPosition(), MultitoolSelfTest.block("air"));
				player.level().setBlockAndUpdate(log, MultitoolSelfTest.block("oak_log"));
				player.level().setBlockAndUpdate(leaves, MultitoolSelfTest.block("oak_leaves").setValue(LeavesBlock.PERSISTENT, true));
				player.getInventory().setItem(SLOT, MultitoolSelfTest.full());
				next(Step.READY_TO_MINE);
			}
			case MINED -> {
				Item leavesItem = MultitoolSelfTest.block("oak_leaves").getBlock().asItem();
				boolean dropped = player.getInventory().contains(new ItemStack(leavesItem))
						|| !player.level().getEntitiesOfClass(ItemEntity.class, new AABB(leaves).inflate(6),
								e -> e.getItem().is(leavesItem)).isEmpty();
				check("server broke the leaves", player.level().getBlockState(leaves).isAir());
				check("server had the shears out in time (leaves dropped)", dropped);
				check("server holds the shears", MultitoolLogic.activeType(held) == ToolType.SHEARS);
				check("no tool was lost", MultitoolLogic.allTools(held).size() == 6);
				next(Step.READY_TO_USE);
			}
			case USED -> {
				check("right-click stripped the log", player.level().getBlockState(log).is(MultitoolSelfTest.block("stripped_oak_log").getBlock()));
				check("server holds the axe", MultitoolLogic.activeType(held) == ToolType.AXE);
				check("no tool was lost", MultitoolLogic.allTools(held).size() == 6);
				next(Step.READY_TO_OPEN);
			}
			case OPENED -> {
				check("opening the inventory folds it", MultitoolLogic.isFolded(held) && MultitoolLogic.allTools(held).size() == 6);
				next(Step.DONE);
				LOGGER.info(failures == 0 ? "CLIENT CHECK OK" : "CLIENT CHECK FAILED");
			}
			default -> {
				if (step != Step.DONE && serverTicks > 600) {
					check("stuck at " + step, false);
					next(Step.DONE);
					LOGGER.info("CLIENT CHECK FAILED");
				}
			}
		}
	}

	private void onClientTick(TickEvent.ClientTickEvent event) {
		Minecraft client = Minecraft.getInstance();

		if (event.phase != TickEvent.Phase.END || client.player == null || client.level == null || ++clientTicks < 40) {
			return;
		}

		switch (step) {
			case READY_TO_MINE -> {
				if (MultitoolLogic.isFolded(client.player.getInventory().getItem(SLOT)) && !client.level.getBlockState(leaves).isAir()) {
					client.player.getInventory().selected = SLOT;
					client.gameMode.startDestroyBlock(leaves, Direction.UP);
					check("client switched to the shears", MultitoolLogic.activeType(client.player.getMainHandItem()) == ToolType.SHEARS);
					client.player.setXRot(90.0F);
					next(Step.MINED);
				}
			}
			case READY_TO_USE -> {
				client.player.setXRot(90.0F);
				check("looking at the log", client.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(log));
				KeyMapping.click(client.options.keyUse.getKey());
				next(Step.USED);
			}
			case READY_TO_OPEN -> {
				KeyMapping.click(client.options.keyInventory.getKey());
				next(Step.OPENED);
			}
			default -> {
			}
		}
	}

	private void check(String what, boolean ok) {
		if (ok) {
			LOGGER.info("CLIENT CHECK step ok: {}", what);
		} else {
			failures++;
			LOGGER.error("CLIENT CHECK step wrong: {}", what);
		}
	}
}
