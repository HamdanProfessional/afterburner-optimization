package com.afterburner.labs.gui;

import com.afterburner.labs.shaderpack.PackErrors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

import java.util.List;

public final class PackErrorsScreen extends OptionsSubScreen {
	private static final int WIDTH = 300;
	private final List<PackErrors.Error> errors = PackErrors.list();

	public PackErrorsScreen(Screen lastScreen, Options options) {
		super(lastScreen, options, Component.translatable("afterburner.shaders.errors.title"));
	}

	@Override
	protected void addOptions() {
		if (errors.isEmpty()) {
			list.addHeader(Component.translatable("afterburner.shaders.errors.none").withStyle(ChatFormatting.GRAY));
			return;
		}
		for (PackErrors.Error e : errors) {
			StringBuilder where = new StringBuilder();
			if (e.program() != null) where.append(e.program());
			if (e.file() != null) {
				if (where.length() > 0) where.append("  ");
				where.append(e.file());
				if (e.line() > 0) where.append(':').append(e.line());
			}
			if (where.length() > 0) add(where.toString(), ChatFormatting.YELLOW);
			for (FormattedText line : font.getSplitter().splitLines(e.message(), WIDTH, Style.EMPTY)) add(line.getString(), ChatFormatting.WHITE);
			list.addHeader(Component.empty());
		}
	}

	private void add(String text, ChatFormatting colour) {
		list.addBig(new StringWidget(310, 12, Component.literal(text).withStyle(colour), font));
	}

	@Override
	protected void addFooter() {
		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(6));
		Button copy = footer.addChild(Button.builder(Component.translatable("afterburner.shaders.errors.copy"), b -> {
			StringBuilder all = new StringBuilder();
			for (PackErrors.Error e : errors) all.append(e).append('\n');
			minecraft.keyboardHandler.setClipboard(all.toString());
		}).width(100).build());
		copy.active = !errors.isEmpty();
		footer.addChild(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).width(100).build());
	}
}
