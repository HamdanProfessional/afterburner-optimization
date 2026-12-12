package com.afterburner.client.gui;

import com.afterburner.Features;
import com.afterburner.Settings;
import com.afterburner.client.Addons;
import com.afterburner.client.perf.FpsTarget;
import net.minecraft.ChatFormatting;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import com.afterburner.client.GcAdvice;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SettingsScreen extends OptionsSubScreen {
	private static final Component TITLE = Component.translatable("afterburner.settings.title");
	private static final int RESTART_COLOR = -2142128;
	private final Map<Features, OptionInstance<Boolean>> buttons = new EnumMap<>(Features.class);
	private final LinearLayout header = LinearLayout.vertical().spacing(2);
	private @Nullable StringWidget restartWarning;

	public SettingsScreen(Screen lastScreen, Options options) {
		super(lastScreen, options, TITLE);
	}

	@Override
	protected void addTitle() {
		header.defaultCellSetting().alignHorizontallyCenter().alignVerticallyMiddle();
		header.addChild(new StringWidget(title, font));
		restartWarning = header.addChild(new StringWidget(Component.translatable("afterburner.settings.restart").withColor(RESTART_COLOR), font));
		layout.addToHeader(header);
	}

	@Override
	protected void addOptions() {
		buttons.clear();
		list.addHeader(Component.translatable("afterburner.group.fpsTarget").withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD));
		list.addBig(fpsTargetSlider());
		Addons.addSettings(new Rows() {
			@Override
			public Screen screen() {
				return SettingsScreen.this;
			}

			@Override
			public void header(String key) {
				list.addHeader(Component.translatable(key).withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD));
			}

			@Override
			public void add(OptionInstance<?> option) {
				list.addBig(option);
			}

			@Override
			public void add(AbstractWidget widget) {
				list.addSmall(widget, null);
			}
		});
		Features.Group group = null;
		List<OptionInstance<?>> row = new ArrayList<>();
		for (Features f : Features.values()) {
			if (f.group() != group) {
				addRow(row);
				group = f.group();
				list.addHeader(Component.translatable("afterburner.group." + group.name().toLowerCase(Locale.ROOT))
						.withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD));
			}
			Tooltip tooltip = tooltip(f);
			OptionInstance<Boolean> button = OptionInstance.createBoolean("afterburner.option." + f.key(), value -> tooltip,
					locked(f) ? f.enabled() : Settings.get(f), value -> changed(f, value));
			buttons.put(f, button);
			row.add(button);
		}
		addRow(row);
		if (!GcAdvice.usingZgc()) {
			list.addHeader(Component.translatable("afterburner.group.stutter").withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD));
			list.addSmall(java.util.List.of(Button.builder(Component.translatable("afterburner.gc.copy"), b -> {
				minecraft.keyboardHandler.setClipboard(GcAdvice.FLAG);
				b.setMessage(Component.translatable("afterburner.gc.copied"));
			}).tooltip(Tooltip.create(Component.translatable("afterburner.gc.tooltip"))).build()));
		}
		refresh();
	}

	private static OptionInstance<Integer> fpsTargetSlider() {
		int[] choices = FpsTarget.CHOICES;
		int initial = 0;
		for (int i = 0; i < choices.length; i++) if (choices[i] == FpsTarget.target()) initial = i;
		return new OptionInstance<>("afterburner.option.fpsTarget",
				OptionInstance.cachedConstantTooltip(Component.translatable("afterburner.option.fpsTarget.tooltip")),
				(caption, i) -> Options.genericValueLabel(caption, choices[i] == 0 ? CommonComponents.OPTION_OFF
						: Component.translatable("afterburner.fpsTarget.fps", choices[i])),
				new OptionInstance.IntRange(0, choices.length - 1, false), initial, i -> FpsTarget.set(choices[i]));
	}

	public interface Rows {
		Screen screen();

		void header(String key);

		void add(OptionInstance<?> option);

		void add(AbstractWidget widget);
	}

	private void addRow(List<OptionInstance<?>> row) {
		if (!row.isEmpty()) list.addSmall(row.toArray(OptionInstance[]::new));
		row.clear();
	}

	@Override
	protected void addFooter() {
		LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		footer.addChild(Button.builder(Component.translatable("afterburner.settings.defaults"), b -> allOn()).build());
		footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).build());
	}

	private void changed(Features f, boolean on) {
		Settings.set(f.key(), on);
		f.setActive(on);
		refresh();
	}

	private void allOn() {
		for (Features f : Features.values()) {
			if (!locked(f)) changed(f, true);
		}
		minecraft.setScreen(new SettingsScreen(lastScreen, options));
	}

	private void refresh() {
		if (list == null) return;
		for (Map.Entry<Features, OptionInstance<Boolean>> e : buttons.entrySet()) {
			AbstractWidget widget = list.findOption(e.getValue());
			if (widget != null) widget.active = !locked(e.getKey()) && (e.getKey().needs() == null || atStart(e.getKey().needs()));
		}
		if (restartWarning != null) restartWarning.visible = restartNeeded();
	}

	@Override
	public void removed() {
		Settings.save();
		super.removed();
	}

	private static boolean locked(Features f) {
		return f.replacedBy() != null || f.forced();
	}

	private static boolean atStart(Features f) {
		if (locked(f)) return f.enabled();
		return Settings.get(f) && (f.needs() == null || atStart(f.needs()));
	}

	private static boolean restartNeeded() {
		for (Features f : Features.values()) {
			if (locked(f)) continue;
			boolean differs = f.live() ? atStart(f) && !f.enabled() : atStart(f) != f.enabled();
			if (differs) return true;
		}
		return false;
	}

	private static Tooltip tooltip(Features f) {
		MutableComponent text = Component.translatable("afterburner.option." + f.key() + ".tooltip");
		if (f.replacedBy() != null) {
			text.append("\n\n").append(Component.translatable("afterburner.settings.replaced", f.replacedBy()).withStyle(ChatFormatting.YELLOW));
		} else if (f.forced()) {
			text.append("\n\n").append(Component.translatable("afterburner.settings.forced",
					Boolean.getBoolean("afterburner.disable") ? "-Dafterburner.disable=true" : "-Dafterburner." + f.key()).withStyle(ChatFormatting.YELLOW));
		} else {
			if (f.needs() != null) {
				text.append("\n\n").append(Component.translatable("afterburner.settings.needs",
						Component.translatable("afterburner.option." + f.needs().key())).withStyle(ChatFormatting.GRAY));
			}
			if (f.group() == Features.Group.WORLD) {
				text.append("\n\n").append(Component.translatable("afterburner.settings.server").withStyle(ChatFormatting.GRAY));
			}
			text.append("\n\n").append(Component.translatable(f.live() ? "afterburner.settings.live" : "afterburner.settings.restartNote")
					.withStyle(ChatFormatting.GRAY));
		}
		return Tooltip.create(text);
	}
}
