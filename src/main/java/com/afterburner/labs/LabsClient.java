package com.afterburner.labs;

import com.afterburner.labs.gui.PacksScreen;
import com.afterburner.labs.lod.Lod;
import com.afterburner.labs.shaderpack.PackErrors;
import com.afterburner.labs.shaderpack.PackKeyLogic;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

public final class LabsClient {
	private static final boolean PACK_KEYS = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.packKeys"));

	private LabsClient() {
	}

	public static void init(IEventBus modBus) {
		Lod.init();
		if (PACK_KEYS && LabsFeatures.SHADERS) modBus.addListener(LabsClient::registerPackKeys);
	}

	private static void registerPackKeys(RegisterKeyMappingsEvent event) {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("afterburner", "shaders"));
		KeyMapping toggle = new KeyMapping("key.afterburner.shaders.toggle", InputConstants.KEY_K, category);
		KeyMapping reload = new KeyMapping("key.afterburner.shaders.reload", InputConstants.KEY_R, category);
		KeyMapping open = new KeyMapping("key.afterburner.shaders.open", InputConstants.KEY_J, category);
		event.register(toggle);
		event.register(reload);
		event.register(open);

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
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tick) -> {
			Minecraft mc = Minecraft.getInstance();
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
