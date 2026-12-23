package com.zacmods.multitool.selftest;

import java.lang.reflect.Method;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;

/** Presses Singleplayer and Create New World, so a check can run in a real world by itself. */
final class WorldOpener {
	private static final Logger LOGGER = LoggerFactory.getLogger("clientcheck");

	private AbstractWidget toPress;
	private int pressDelay;

	WorldOpener() {
		ScreenEvent.Init.Post.BUS.addListener(this::onScreenOpened);
		TickEvent.ClientTickEvent.Post.BUS.addListener(this::onClientTick);
	}

	private void onScreenOpened(ScreenEvent.Init.Post event) {
		Screen screen = event.getScreen();
		LOGGER.info("Screen opened: {}", screen.getClass().getSimpleName());

		for (var listener : event.getListenersList()) {
			if (listener instanceof AbstractWidget widget) {
				String text = widget.getMessage().getString();

				if (text.equals("Singleplayer") || text.equals("Create New World") || text.equals("Continue")) {
					toPress = widget;
					pressDelay = 20;
				}
			}
		}
	}

	private void onClientTick(TickEvent.ClientTickEvent.Post event) {
		if (toPress == null || --pressDelay > 0) {
			return;
		}

		AbstractWidget widget = toPress;
		toPress = null;
		LOGGER.info("Pressing \"{}\"", widget.getMessage().getString());

		try {
			for (Method method : widget.getClass().getMethods()) {
				if (method.getName().equals("onPress") && method.getParameterCount() == 1) {
					method.setAccessible(true);
					method.invoke(widget, new Object[] {null});
					return;
				}
			}

			LOGGER.error("This button can't be pressed");
		} catch (ReflectiveOperationException e) {
			LOGGER.error("Pressing failed", e);
		}
	}
}
