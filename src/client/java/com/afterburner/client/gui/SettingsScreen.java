package com.afterburner.client.gui;

import com.afterburner.Features;
import com.afterburner.Settings;
import com.afterburner.client.Addons;
import com.afterburner.client.GcAdvice;
import com.afterburner.client.GpuChoice;
import com.afterburner.client.perf.FpsTarget;
import com.afterburner.client.texture.TextureCap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.OptionsList;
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

	private enum Tab {
		GENERAL(null), RENDER(Features.Group.RENDER), MEMORY(Features.Group.MEMORY), WORLD(Features.Group.WORLD),
		NETWORK(Features.Group.NETWORK), OTHER(Features.Group.OTHER);

		final Features.@Nullable Group group;

		Tab(Features.@Nullable Group group) {
			this.group = group;
		}

		Component label() {
			return Component.translatable("afterburner.tab." + name().toLowerCase(Locale.ROOT));
		}
	}

	private static Tab lastTab = Tab.GENERAL;

	private final Map<Features, OptionInstance<Boolean>> buttons = new EnumMap<>(Features.class);
	private final Map<Tab, Button> tabButtons = new EnumMap<>(Tab.class);
	private final LinearLayout header = LinearLayout.vertical().spacing(4);
	private @Nullable StringWidget restartWarning;
	private @Nullable EditBox search;
	private Tab tab = lastTab;
	private String query = "";

	public SettingsScreen(Screen lastScreen, Options options) {
		super(lastScreen, options, TITLE);
	}

	@Override
	protected void addTitle() {
		header.defaultCellSetting().alignHorizontallyCenter().alignVerticallyMiddle();
		LinearLayout titles = header.addChild(LinearLayout.vertical().spacing(2));
		titles.defaultCellSetting().alignHorizontallyCenter();
		titles.addChild(new StringWidget(title, font));
		restartWarning = titles.addChild(new StringWidget(Component.translatable("afterburner.settings.restart").withColor(RESTART_COLOR), font));
		restartWarning.visible = false;
		restartWarning.setHeight(0);
		LinearLayout tabs = header.addChild(LinearLayout.horizontal().spacing(2));
		for (Tab t : Tab.values()) {
			tabButtons.put(t, tabs.addChild(Button.builder(t.label(), b -> openTab(t)).width(font.width(t.label()) + 12).build()));
		}
		search = header.addChild(new EditBox(font, 200, 20, Component.translatable("afterburner.settings.search")));
		search.setHint(Component.translatable("afterburner.settings.search").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(text -> {
			if (text.equals(query)) return;
			query = text;
			rebuild();
		});
		layout.addToHeader(header);
		styleTabs();
	}

	@Override
	protected void addContents() {
		list = layout.addToContents(new Page(minecraft, width, this));
		addOptions();
	}

	@Override
	protected void setInitialFocus() {
		if (search != null) setInitialFocus(search);
		else super.setInitialFocus();
	}

	@Override
	protected void repositionElements() {
		header.arrangeElements();
		layout.setHeaderHeight(header.getHeight() + 8);
		super.repositionElements();
	}

	@Override
	protected void addOptions() {
		buttons.clear();
		String q = query.trim().toLowerCase(Locale.ROOT);
		boolean searching = !q.isEmpty();
		int shown = 0;
		if (searching || tab == Tab.GENERAL) shown += addGeneral(q);
		Features.Group group = null;
		List<OptionInstance<?>> row = new ArrayList<>();
		for (Features f : Features.values()) {
			if (searching ? !matches(f, q) : tab.group != f.group()) continue;
			if (f.group() != group) {
				addRow(row);
				group = f.group();
				if (searching) list.addHeader(heading(groupTitle(group)));
			}
			Tooltip tooltip = tooltip(f);
			OptionInstance<Boolean> button = OptionInstance.createBoolean("afterburner.option." + f.key(), value -> tooltip,
					locked(f) ? f.enabled() : Settings.get(f), value -> changed(f, value));
			buttons.put(f, button);
			shown++;
			if (tooWide(f)) {
				list.addBig(button);
			} else {
				row.add(button);
				if (row.size() == 2) addRow(row);
			}
			if (f == Features.TEXTURE_CAP) {
				addRow(row);
				list.addBig(textureCapSlider());
			}
		}
		addRow(row);
		if (shown == 0) {
			list.addHeader(Component.translatable("afterburner.settings.noMatch", query.trim()).withStyle(ChatFormatting.GRAY));
		}
		refresh();
	}

	private int addGeneral(String q) {
		boolean searching = !q.isEmpty();
		int[] shown = {0};
		Component fpsTitle = Component.translatable("afterburner.group.fpsTarget");
		if (!searching || contains(q, fpsTitle, Component.translatable("afterburner.option.fpsTarget"),
				Component.translatable("afterburner.option.fpsTarget.tooltip"))) {
			list.addHeader(heading(fpsTitle));
			list.addBig(fpsTargetSlider());
			shown[0]++;
		}
		Addons.addSettings(new Rows() {
			private @Nullable Component pending;
			private boolean headingMatches;

			@Override
			public Screen screen() {
				return SettingsScreen.this;
			}

			@Override
			public void header(String key) {
				Component title = Component.translatable(key);
				headingMatches = !searching || contains(q, title);
				pending = title;
			}

			@Override
			public void add(OptionInstance<?> option) {
				if (!take(Component.literal(option.toString()))) return;
				list.addBig(option);
			}

			@Override
			public void add(AbstractWidget widget) {
				if (!take(widget.getMessage())) return;
				list.addBig(widget);
			}

			private boolean take(Component... texts) {
				if (searching && !headingMatches && !contains(q, texts)) return false;
				if (pending != null) {
					list.addHeader(heading(pending));
					pending = null;
				}
				shown[0]++;
				return true;
			}
		});
		Component gcTitle = Component.translatable("afterburner.group.stutter");
		if (!GcAdvice.usingZgc() && (!searching || contains(q, gcTitle, Component.translatable("afterburner.gc.copy"),
				Component.translatable("afterburner.gc.tooltip")))) {
			list.addHeader(heading(gcTitle));
			shown[0]++;
			list.addBig(Button.builder(Component.translatable("afterburner.gc.copy"), b -> {
				minecraft.keyboardHandler.setClipboard(GcAdvice.FLAG);
				b.setMessage(Component.translatable("afterburner.gc.copied"));
			}).tooltip(Tooltip.create(Component.translatable("afterburner.gc.tooltip"))).build());
		}
		GpuChoice.Advice gpu = Features.GPU_HINT.enabled() ? GpuChoice.advice() : null;
		Component gpuTitle = Component.translatable("afterburner.group.gpu");
		if (gpu != null && (!searching || contains(q, gpuTitle, Component.translatable("afterburner.gpu.use", gpu.faster()),
				Component.translatable("afterburner.gpu.tooltip", gpu.running(), gpu.faster())))) {
			list.addHeader(heading(gpuTitle));
			shown[0]++;
			if (gpu.alreadySet()) {
				list.addHeader(Component.translatable("afterburner.gpu.pending", gpu.faster()));
			} else {
				list.addBig(Button.builder(Component.translatable("afterburner.gpu.use", gpu.faster()), b -> {
					b.active = false;
					b.setMessage(Component.translatable(GpuChoice.preferFast() ? "afterburner.gpu.done" : "afterburner.gpu.failed"));
				}).tooltip(Tooltip.create(Component.translatable("afterburner.gpu.tooltip", gpu.running(), gpu.faster()))).build());
			}
		}
		return shown[0];
	}

	private boolean tooWide(Features f) {
		Component label = CommonComponents.optionNameValue(Component.translatable("afterburner.option." + f.key()), CommonComponents.OPTION_OFF);
		return font.width(label) > 150 - 8;
	}

	private static boolean matches(Features f, String q) {
		return f.key().toLowerCase(Locale.ROOT).contains(q) || contains(q, Component.translatable("afterburner.option." + f.key()),
				Component.translatable("afterburner.option." + f.key() + ".tooltip"), groupTitle(f.group()));
	}

	private static boolean contains(String q, @Nullable Component... texts) {
		for (Component text : texts) {
			if (text != null && text.getString().toLowerCase(Locale.ROOT).contains(q)) return true;
		}
		return false;
	}

	private static Component groupTitle(Features.Group group) {
		return Component.translatable("afterburner.group." + group.name().toLowerCase(Locale.ROOT));
	}

	private void openTab(Tab t) {
		tab = t;
		lastTab = t;
		if (search != null && !search.getValue().isEmpty()) {
			search.setValue("");
		} else {
			rebuild();
		}
		styleTabs();
	}

	private void styleTabs() {
		boolean searching = !query.trim().isEmpty();
		for (Map.Entry<Tab, Button> e : tabButtons.entrySet()) {
			boolean open = !searching && e.getKey() == tab;
			e.getValue().setMessage(open ? e.getKey().label().copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE) : e.getKey().label());
		}
	}

	private void rebuild() {
		if (list instanceof Page page) {
			page.clear();
			addOptions();
		}
		styleTabs();
	}

	private static Component heading(Component title) {
		return title.copy().withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD);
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

	private static OptionInstance<Integer> textureCapSlider() {
		int[] choices = TextureCap.CHOICES;
		int initial = 0;
		for (int i = 0; i < choices.length; i++) if (choices[i] == TextureCap.cap()) initial = i;
		return new OptionInstance<>("afterburner.option.textureCapSize",
				OptionInstance.cachedConstantTooltip(Component.translatable("afterburner.option.textureCapSize.tooltip")),
				(caption, i) -> Options.genericValueLabel(caption, choices[i] == 0 ? Component.translatable("afterburner.textureCap.full")
						: Component.translatable("afterburner.textureCap.px", choices[i])),
				new OptionInstance.IntRange(0, choices.length - 1, false), initial, i -> TextureCap.set(choices[i]));
	}

	public interface Rows {
		Screen screen();

		void header(String key);

		void add(OptionInstance<?> option);

		void add(AbstractWidget widget);
	}

	private static final class Page extends OptionsList {
		Page(Minecraft minecraft, int width, OptionsSubScreen screen) {
			super(minecraft, width, screen);
		}

		void clear() {
			clearEntries();
			setScrollAmount(0);
		}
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
		rebuild();
	}

	private void refresh() {
		if (list == null) return;
		for (Map.Entry<Features, OptionInstance<Boolean>> e : buttons.entrySet()) {
			AbstractWidget widget = list.findOption(e.getValue());
			if (widget != null) widget.active = !locked(e.getKey()) && (e.getKey().needs() == null || atStart(e.getKey().needs()));
		}
		if (restartWarning != null && restartWarning.visible != restartNeeded()) {
			restartWarning.visible = !restartWarning.visible;
			restartWarning.setHeight(restartWarning.visible ? font.lineHeight : 0);
			if (search != null) repositionElements();
		}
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
