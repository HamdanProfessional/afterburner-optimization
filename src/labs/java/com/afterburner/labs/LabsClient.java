package com.afterburner.labs;

import com.afterburner.labs.gui.PacksScreen;
import com.afterburner.labs.lod.Lod;
import com.afterburner.labs.shaderpack.PackErrors;
import com.afterburner.labs.shaderpack.PackKeyLogic;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

public class LabsClient implements ClientModInitializer {
	private static final boolean PACK_KEYS = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.packKeys"));

	@Override
	public void onInitializeClient() {
		Lod.init();
		if (PACK_KEYS && LabsFeatures.SHADERS) registerPackKeys();
	}

	private static void registerPackKeys() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("afterburner", "shaders"));
		KeyMapping toggle = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.afterburner.shaders.toggle", InputConstants.KEY_K, category));
		KeyMapping reload = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.afterburner.shaders.reload", InputConstants.KEY_R, category));
		KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.afterburner.shaders.open", InputConstants.KEY_J, category));

		PackKeyLogic logic = new PackKeyLogic(new PackKeyLogic.Host() {
			@Override
			public String selected() {
				return Shaderpacks.selected();
			}

			@Override
			public void select(String pack) {
				Shaderpacks.select(pack);
			}

			@Override
			public void reload() {
				Shaderpacks.reload();
			}

			@Override
			public List<String> available() {
				return Shaderpacks.available();
			}

			@Override
			public void say(String key, Object... args) {
				try {
					Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(
							Component.literal("[Afterburner] ").append(Component.translatable(key, args)));
				} catch (RuntimeException e) {
				}
			}

			@Override
			public void openScreen() {
				Minecraft mc = Minecraft.getInstance();
				mc.gui.setScreen(new PacksScreen(mc.gui.screen(), mc.options));
			}

			@Override
			public List<PackErrors.Error> errors() {
				return PackErrors.list();
			}

			@Override
			public String openKeyName() {
				return open.getTranslatedKeyMessage().getString();
			}
		});

		int[] ticks = {0};
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (toggle.consumeClick()) if (mc.gui.screen() == null) logic.toggle();
			while (reload.consumeClick()) if (mc.gui.screen() == null) logic.reload();
			while (open.consumeClick()) if (mc.gui.screen() == null) logic.open();
			if (mc.level != null && ++ticks[0] >= 20) {
				ticks[0] = 0;
				logic.checkErrors();
			}
		});
	}
}
