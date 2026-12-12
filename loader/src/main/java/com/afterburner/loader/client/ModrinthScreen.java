package com.afterburner.loader.client;

import com.afterburner.loader.Config;
import com.afterburner.loader.modrinth.ModrinthApi;
import com.afterburner.loader.modrinth.ModrinthApi.Filters;
import com.afterburner.loader.modrinth.ModrinthApi.SearchHit;
import com.afterburner.loader.modrinth.ModrinthService;
import com.afterburner.loader.modrinth.ModrinthService.InstalledMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.layouts.SpacerElement;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.LoadingDotsText;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class ModrinthScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final String PREFIX = "afterburner_loader.modrinth.";
    private static final int RESULTS = 40;
    private static final int LOG_SIZE = 30;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int DARK_GRAY = 0xFF707070;
    private static final List<Component> LOG = new ArrayList<>();
    private static Tab lastTab = Tab.BROWSE;
    private static Filters filters = Filters.DEFAULT;
    private static ModrinthApi.Type installedType = ModrinthApi.Type.ALL;
    private static final String ANY_CATEGORY = "";
    private static final int MOD_COLOR = 0xFF7FB8FF;
    private static final int DATAPACK_COLOR = 0xFF7FD87F;
    private static final int BOTH_COLOR = 0xFFE0C060;

    private enum Tab { BROWSE, INSTALLED }

    private static final ModrinthService.Feedback FEEDBACK = new ModrinthService.Feedback() {
        @Override
        public void info(final Component message) {
            LOGGER.info("[Modrinth] {}", message.getString());
            Minecraft.getInstance().execute(() -> log(message));
        }

        @Override
        public void error(final Component message) {
            LOGGER.warn("[Modrinth] {}", message.getString());
            Minecraft.getInstance().execute(() -> log(message.copy().withStyle(ChatFormatting.RED)));
        }

        @Override
        public void restartDue(final Component message) {
            LOGGER.info("[Modrinth] {}", message.getString());
        }
    };

    private final Screen parent;
    private final ModrinthService service = ModrinthService.get();
    private HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private Tab tab = lastTab;
    private @Nullable EditBox searchBox;
    private @Nullable Rows list;
    private @Nullable SpacerElement statusArea;
    private @Nullable Button installedTab;
    private @Nullable Button primary;
    private @Nullable Button secondary;
    private @Nullable Button tertiary;
    private String browseQuery = "";
    private String filterQuery = "";
    private long searchAt;
    private int searchRequest;
    private @Nullable List<SearchHit> hits;
    private int totalHits;
    private boolean loadingMore;
    private @Nullable Component searchMessage;
    private @Nullable List<InstalledMod> installed;
    private @Nullable Component installedMessage;
    private Set<String> installedProjects = Set.of();
    private final Set<String> queued = new HashSet<>();

    public ModrinthScreen(final Screen parent) {
        super(Component.translatable(PREFIX + "title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        layout = new HeaderAndFooterLayout(this, 8 + 9 + 4 + 20 + 4 + 20 + 4 + 20 + 4, 6 + 22 + 20 + 6);
        final LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font));
        final LinearLayout tabs = header.addChild(LinearLayout.horizontal().spacing(4));
        final Button browseTab = tabs.addChild(Button.builder(Component.translatable(PREFIX + "browse"),
                button -> switchTab(Tab.BROWSE)).width(100).build());
        installedTab = tabs.addChild(Button.builder(installedLabel(), button -> switchTab(Tab.INSTALLED)).width(100).build());
        browseTab.active = tab != Tab.BROWSE;
        installedTab.active = tab != Tab.INSTALLED;

        final Component hint = Component.translatable(PREFIX + (tab == Tab.BROWSE ? "search" : "filter"));
        searchBox = header.addChild(new EditBox(font, 0, 0, Math.min(width - 40, 300), 20, hint));
        searchBox.setMaxLength(100);
        searchBox.setValue(tab == Tab.BROWSE ? browseQuery : filterQuery);
        searchBox.setHint(hint.copy().setStyle(EditBox.SEARCH_HINT_STYLE));
        searchBox.setResponder(this::onQueryChanged);
        addFilters(header.addChild(LinearLayout.horizontal().spacing(4)));

        list = layout.addToContents(new Rows(minecraft, width, layout.getContentHeight(), layout.getHeaderHeight()));

        final LinearLayout footer = layout.addToFooter(LinearLayout.vertical());
        footer.defaultCellSetting().alignHorizontallyCenter();
        statusArea = footer.addChild(SpacerElement.height(22));
        final LinearLayout buttons = footer.addChild(LinearLayout.horizontal().spacing(4));
        if (tab == Tab.BROWSE) {
            primary = buttons.addChild(Button.builder(Component.translatable(PREFIX + "install"), button -> installSelected())
                    .width(98).build());
            secondary = buttons.addChild(Button.builder(Component.translatable(PREFIX + "page"), button -> openSelectedPage())
                    .width(98).build());
            tertiary = null;
            buttons.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(98).build());
        } else {
            primary = buttons.addChild(Button.builder(Component.translatable(PREFIX + "update"), button -> updateSelected())
                    .width(74).build());
            secondary = buttons.addChild(Button.builder(Component.translatable(PREFIX + "remove"), button -> removeSelected())
                    .width(74).build());
            tertiary = buttons.addChild(Button.builder(Component.translatable(PREFIX + "update_all"), button -> updateAll())
                    .width(74).build());
            buttons.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(74).build());
        }

        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
        if (installed == null) {
            loadInstalled();
        }
        if (tab == Tab.BROWSE && hits == null) {
            search();
        }
        fillList();
    }

    private void addFilters(final LinearLayout row) {
        final int available = Math.min(width - 40, 4 * 92 + 12);
        if (tab == Tab.INSTALLED) {
            row.addChild(typeButton(installedType, Math.min(available, 140), value -> {
                installedType = value;
                fillList();
            }));
            return;
        }
        final int each = Math.max(50, (available - 12) / 4);
        row.addChild(typeButton(filters.type(), each, value -> setFilters(filters.withType(value))));
        final List<String> categories = new ArrayList<>();
        categories.add(ANY_CATEGORY);
        categories.addAll(ModrinthApi.CATEGORIES);
        row.addChild(CycleButton.builder(ModrinthScreen::categoryLabel, filters.category() == null ? ANY_CATEGORY : filters.category())
                .withValues(categories).displayOnlyValue()
                .withTooltip(value -> Tooltip.create(Component.translatable(PREFIX + "filter.category.tooltip")))
                .create(0, 0, each, 20, Component.translatable(PREFIX + "filter.category"),
                        (button, value) -> setFilters(filters.withCategory(value.isEmpty() ? null : value))));
        row.addChild(CycleButton.builder((ModrinthApi.Sort value) -> Component.translatable(PREFIX + "sort." + key(value)),
                        filters.sort())
                .withValues(ModrinthApi.Sort.values()).displayOnlyValue()
                .withTooltip(value -> Tooltip.create(Component.translatable(PREFIX + "filter.sort.tooltip")))
                .create(0, 0, each, 20, Component.translatable(PREFIX + "filter.sort"),
                        (button, value) -> setFilters(filters.withSort(value))));
        row.addChild(CycleButton.builder((ModrinthApi.Side value) -> Component.translatable(PREFIX + "side." + key(value)),
                        filters.side())
                .withValues(ModrinthApi.Side.values()).displayOnlyValue()
                .withTooltip(value -> Tooltip.create(Component.translatable(PREFIX + "filter.side.tooltip")))
                .create(0, 0, each, 20, Component.translatable(PREFIX + "filter.side"),
                        (button, value) -> setFilters(filters.withSide(value))));
    }

    private CycleButton<ModrinthApi.Type> typeButton(final ModrinthApi.Type initial, final int buttonWidth,
                                                     final java.util.function.Consumer<ModrinthApi.Type> changed) {
        return CycleButton.builder((ModrinthApi.Type value) -> Component.translatable(PREFIX + "type." + key(value)), initial)
                .withValues(ModrinthApi.Type.values()).displayOnlyValue()
                .withTooltip(value -> Tooltip.create(Component.translatable(PREFIX + "filter.type.tooltip")))
                .create(0, 0, buttonWidth, 20, Component.translatable(PREFIX + "filter.type"),
                        (button, value) -> changed.accept(value));
    }

    private void setFilters(final Filters next) {
        if (!next.equals(filters)) {
            filters = next;
            searchAt = 0;
            search();
        }
    }

    private static String key(final Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static Component categoryLabel(final String category) {
        return category.isEmpty() ? Component.translatable(PREFIX + "category.any") : Component.literal(categoryName(category));
    }

    private static String categoryName(final String slug) {
        final StringBuilder name = new StringBuilder();
        for (final String word : slug.split("-")) {
            if (!word.isEmpty()) {
                if (!name.isEmpty()) {
                    name.append(' ');
                }
                name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return name.toString();
    }

    @Override
    protected void repositionElements() {
        if (list != null) {
            list.updateSize(width, layout);
        }
        layout.arrangeElements();
    }

    @Override
    protected void setInitialFocus() {
        if (searchBox != null) {
            setInitialFocus(searchBox);
        }
    }

    private void switchTab(final Tab next) {
        if (tab != next) {
            tab = next;
            lastTab = next;
            rebuildWidgets();
        }
    }

    private Component installedLabel() {
        return installed == null ? Component.translatable(PREFIX + "installed")
                : Component.translatable(PREFIX + "installed_count", installed.size());
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private void onQueryChanged(final String value) {
        if (tab == Tab.BROWSE) {
            if (!value.equals(browseQuery)) {
                browseQuery = value;
                searchAt = Util.getMillis() + 450;
            }
        } else {
            filterQuery = value;
            fillList();
        }
    }

    @Override
    public void tick() {
        if (searchAt != 0 && Util.getMillis() >= searchAt) {
            searchAt = 0;
            search();
        }
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        if (tab == Tab.BROWSE && searchBox != null && searchBox.isFocused() && event.isConfirmation()) {
            searchAt = 0;
            search();
            return true;
        }
        return super.keyPressed(event);
    }

    private void search() {
        final int request = ++searchRequest;
        hits = null;
        totalHits = 0;
        loadingMore = false;
        searchMessage = Component.translatable(PREFIX + "searching");
        fillList();
        if (list != null) {
            list.setScrollAmount(0);
        }
        service.find(browseQuery, filters, 0, RESULTS).whenComplete((page, error) -> minecraft.execute(() -> {
            if (request != searchRequest) {
                return;
            }
            if (error != null) {
                hits = List.of();
                searchMessage = Component.translatable(PREFIX + "failed", reason(error)).withStyle(ChatFormatting.RED);
            } else {
                hits = new ArrayList<>(page.hits());
                totalHits = Math.max(page.totalHits(), hits.size());
                searchMessage = hits.isEmpty()
                        ? Component.translatable(PREFIX + "no_results", ModrinthService.gameVersion()) : null;
            }
            if (tab == Tab.BROWSE) {
                fillList();
            }
        }));
    }

    private void loadMore() {
        if (hits == null || loadingMore || hits.size() >= totalHits) {
            return;
        }
        loadingMore = true;
        final int request = searchRequest;
        fillList();
        service.find(browseQuery, filters, hits.size(), RESULTS).whenComplete((page, error) -> minecraft.execute(() -> {
            if (request != searchRequest || hits == null) {
                return;
            }
            loadingMore = false;
            if (error != null) {
                log(Component.translatable(PREFIX + "failed", reason(error)).withStyle(ChatFormatting.RED));
            } else {
                final Set<String> shown = new HashSet<>();
                hits.forEach(hit -> shown.add(hit.projectId()));
                page.hits().stream().filter(hit -> shown.add(hit.projectId())).forEach(hits::add);
                totalHits = page.hits().isEmpty() ? hits.size() : Math.max(page.totalHits(), hits.size());
            }
            if (tab == Tab.BROWSE) {
                fillList();
            }
        }));
    }

    private void loadInstalled() {
        installedMessage = Component.translatable(PREFIX + "loading");
        service.installedMods(true).whenComplete((result, error) -> minecraft.execute(() -> {
            if (error != null) {
                installedMessage = Component.translatable(PREFIX + "failed", reason(error)).withStyle(ChatFormatting.RED);
                if (installed == null) {
                    installed = List.of();
                }
            } else {
                installed = result;
                installedMessage = null;
                final Set<String> ids = new HashSet<>();
                for (final InstalledMod mod : result) {
                    if (mod.projectId() != null) {
                        ids.add(mod.projectId());
                    }
                }
                installedProjects = ids;
            }
            if (installedTab != null) {
                installedTab.setMessage(installedLabel());
            }
            fillList();
        }));
    }

    private void fillList() {
        if (list == null) {
            return;
        }
        final Row selected = list.getSelected();
        final String keep = selected == null ? null : selected.key();
        final List<Row> rows = new ArrayList<>();
        if (tab == Tab.BROWSE) {
            if (hits != null) {
                hits.forEach(hit -> rows.add(new HitRow(hit)));
                if (hits.size() < totalHits) {
                    rows.add(new MoreRow());
                }
            }
        } else if (installed != null) {
            final String filter = filterQuery.trim().toLowerCase(Locale.ROOT);
            for (final InstalledMod mod : installed) {
                final boolean datapack = "datapacks".equals(mod.folder());
                if (installedType == ModrinthApi.Type.MODS && datapack || installedType == ModrinthApi.Type.DATAPACKS && !datapack) {
                    continue;
                }
                if (filter.isEmpty() || mod.title().toLowerCase(Locale.ROOT).contains(filter)
                        || mod.fileName().toLowerCase(Locale.ROOT).contains(filter)) {
                    rows.add(new InstalledRow(mod));
                }
            }
        }
        list.set(rows);
        for (final Row row : rows) {
            if (row.key().equals(keep)) {
                list.setSelected(row);
            }
        }
        updateButtons();
    }

    private @Nullable Component listMessage() {
        if (list != null && !list.children().isEmpty()) {
            return null;
        }
        if (tab == Tab.BROWSE) {
            return searchMessage;
        }
        if (installedMessage != null) {
            return installedMessage;
        }
        return filterQuery.isBlank() && installedType == ModrinthApi.Type.ALL ? null : Component.translatable(PREFIX + "no_match");
    }

    private void updateButtons() {
        if (primary == null || secondary == null || list == null) {
            return;
        }
        final Row selected = list.getSelected();
        final boolean enabled = Config.modrinthDownloads;
        if (tab == Tab.BROWSE) {
            final SearchHit hit = selected instanceof HitRow row ? row.hit : null;
            final boolean present = hit != null && installedProjects.contains(hit.projectId());
            final boolean waiting = hit != null && queued.contains(hit.projectId());
            primary.active = enabled && hit != null && !present && !waiting;
            primary.setMessage(Component.translatable(PREFIX + (present ? "is_installed" : waiting ? "queued" : "install")));
            secondary.active = hit != null;
        } else {
            final InstalledMod mod = selected instanceof InstalledRow row ? row.mod : null;
            primary.active = enabled && mod != null && mod.update() != null;
            secondary.active = enabled && mod != null;
            if (tertiary != null) {
                final long updates = installed == null ? 0 : installed.stream().filter(m -> m.update() != null).count();
                tertiary.active = enabled && updates > 0;
                tertiary.setMessage(updates > 0 ? Component.translatable(PREFIX + "update_all_count", updates)
                        : Component.translatable(PREFIX + "update_all"));
            }
        }
    }

    private void installSelected() {
        if (list != null && list.getSelected() instanceof HitRow row) {
            queued.add(row.hit.projectId());
            log(Component.translatable(PREFIX + "installing", row.hit.title()).withStyle(ChatFormatting.GRAY));
            afterJob(service.install(row.hit.slug(), null, FEEDBACK), row.hit.projectId());
            updateButtons();
        }
    }

    private void openSelectedPage() {
        if (list != null && list.getSelected() instanceof HitRow row) {
            final String type = row.hit.isDatapack() && !row.hit.isMod() ? "datapack/" : "mod/";
            ConfirmLinkScreen.confirmLinkNow(this, URI.create("https://modrinth.com/" + type + row.hit.slug()));
        }
    }

    private void updateSelected() {
        if (list != null && list.getSelected() instanceof InstalledRow row && row.mod.update() != null) {
            log(Component.translatable(PREFIX + "updating", row.mod.title()).withStyle(ChatFormatting.GRAY));
            afterJob(service.update(row.mod.slug() != null ? row.mod.slug() : row.mod.projectId(), true, FEEDBACK), null);
        }
    }

    private void updateAll() {
        log(Component.translatable(PREFIX + "updating_all").withStyle(ChatFormatting.GRAY));
        afterJob(service.update(null, true, FEEDBACK), null);
    }

    private void removeSelected() {
        if (list == null || !(list.getSelected() instanceof InstalledRow row)) {
            return;
        }
        final InstalledMod mod = row.mod;
        minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                final String target = mod.slug() != null ? mod.slug() : mod.projectId() != null ? mod.projectId() : mod.fileName();
                afterJob(service.remove(target, FEEDBACK), null);
            }
            minecraft.gui.setScreen(this);
        }, Component.translatable(PREFIX + "remove_title", mod.title()),
                Component.translatable(PREFIX + "remove_message", mod.folder() + "/" + mod.fileName())));
    }

    private void afterJob(final CompletableFuture<Void> job, final @Nullable String projectId) {
        job.whenComplete((ignored, error) -> minecraft.execute(() -> {
            if (projectId != null) {
                queued.remove(projectId);
            }
            loadInstalled();
        }));
    }

    private static void log(final Component message) {
        LOG.add(message);
        while (LOG.size() > LOG_SIZE) {
            LOG.removeFirst();
        }
    }

    private static String reason(final Throwable error) {
        final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        final Component message = listMessage();
        if (message != null && list != null) {
            graphics.centeredText(font, message, width / 2, list.getY() + list.getHeight() / 2 - 4, -1);
        }
        if (statusArea == null) {
            return;
        }
        final int maxWidth = width - 20;
        final Component latest = LOG.isEmpty()
                ? Component.translatable(PREFIX + "hint", ModrinthService.gameVersion()).withStyle(ChatFormatting.GRAY)
                : LOG.getLast();
        final Component state = service.busy()
                ? Component.translatable(PREFIX + "working", LoadingDotsText.get(Util.getMillis())).withStyle(ChatFormatting.GRAY)
                : service.restartNeeded() ? Component.translatable(PREFIX + "restart").withStyle(ChatFormatting.GOLD) : null;
        final List<FormattedCharSequence> lines = new ArrayList<>(font.split(latest, maxWidth));
        while (lines.size() > (state == null ? 2 : 1)) {
            lines.removeLast();
        }
        if (state != null) {
            lines.add(font.split(state, maxWidth).getFirst());
        }
        int y = statusArea.getY() + 1;
        for (final FormattedCharSequence line : lines) {
            graphics.centeredText(font, line, width / 2, y, -1);
            y += 10;
        }
        if (!LOG.isEmpty() && mouseY >= statusArea.getY() && mouseY < statusArea.getY() + 20
                && mouseX >= 10 && mouseX < width - 10) {
            final List<FormattedCharSequence> tooltip = new ArrayList<>();
            for (final Component line : LOG.subList(Math.max(0, LOG.size() - 12), LOG.size())) {
                tooltip.addAll(font.split(line, Math.min(320, maxWidth)));
            }
            graphics.setTooltipForNextFrame(tooltip, mouseX, mouseY);
        }
    }

    private String fit(final String text, final int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("..."))) + "...";
    }

    private static String count(final long downloads) {
        if (downloads >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", downloads / 1_000_000.0);
        }
        if (downloads >= 1_000) {
            return String.format(Locale.ROOT, "%.0fk", downloads / 1_000.0);
        }
        return Long.toString(downloads);
    }

    private final class Rows extends ObjectSelectionList<Row> {
        Rows(final Minecraft minecraft, final int width, final int height, final int y) {
            super(minecraft, width, height, y, 36);
        }

        void set(final List<Row> rows) {
            clearEntries();
            for (final Row row : rows) {
                addEntry(row, row.rowHeight());
            }
            setScrollAmount(scrollAmount());
        }

        @Override
        public void setSelected(final @Nullable Row selected) {
            super.setSelected(selected);
            updateButtons();
        }

        @Override
        public int getRowWidth() {
            return Math.min(ModrinthScreen.this.width - 24, 360);
        }
    }

    private abstract class Row extends ObjectSelectionList.Entry<Row> {
        abstract String key();

        abstract int rowHeight();

        abstract void activate();

        @Override
        public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
            if (list != null) {
                list.setSelected(this);
            }
            if (doubleClick) {
                activate();
            }
            return true;
        }

        @Override
        public boolean keyPressed(final KeyEvent event) {
            if (event.isConfirmation()) {
                activate();
                return true;
            }
            return super.keyPressed(event);
        }
    }

    private final class HitRow extends Row {
        final SearchHit hit;

        HitRow(final SearchHit hit) {
            this.hit = hit;
        }

        @Override
        String key() {
            return hit.projectId();
        }

        @Override
        int rowHeight() {
            return 36;
        }

        @Override
        void activate() {
            installSelected();
        }

        @Override
        public void extractContent(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY,
                                   final boolean hovered, final float a) {
            final int x = getContentX();
            final int y = getContentY();
            final int w = getContentWidth();
            final boolean present = installedProjects.contains(hit.projectId());
            final String right = present ? Component.translatable(PREFIX + "is_installed").getString()
                    : queued.contains(hit.projectId()) ? Component.translatable(PREFIX + "queued").getString()
                    : Component.translatable(PREFIX + "downloads", count(hit.downloads())).getString();
            final int rightWidth = font.width(right);
            graphics.text(font, right, x + w - rightWidth, y, present ? 0xFF55FF55 : GRAY, false);
            final String name = fit(hit.title(), w - rightWidth - 8);
            graphics.text(font, name, x, y, -1, false);
            if (hit.author() != null) {
                final int after = x + font.width(name) + 4;
                final String author = fit(Component.translatable(PREFIX + "by", hit.author()).getString(),
                        x + w - rightWidth - 8 - after);
                graphics.text(font, author, after, y, DARK_GRAY, false);
            }
            graphics.text(font, fit(hit.description() == null ? "" : hit.description(), w), x, y + 11, GRAY, false);
            final boolean both = hit.isMod() && hit.isDatapack();
            final String kind = Component.translatable(PREFIX + (both ? "kind.both" : hit.isDatapack() ? "kind.datapack" : "kind.mod"))
                    .getString();
            graphics.text(font, kind, x, y + 22, both ? BOTH_COLOR : hit.isDatapack() ? DATAPACK_COLOR : MOD_COLOR, false);
            final List<String> topics = hit.topics().stream().limit(3).map(ModrinthScreen::categoryName).toList();
            final String sides = Component.translatable(PREFIX + "sides", side(hit.clientSide()), side(hit.serverSide())).getString();
            final String details = topics.isEmpty() ? sides : String.join(", ", topics) + "  " + sides;
            final int after = x + font.width(kind) + 6;
            graphics.text(font, fit(details, x + w - after), after, y + 22, DARK_GRAY, false);
        }

        private static String side(final @Nullable String value) {
            return value == null ? "?" : value;
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", hit.title());
        }
    }

    private final class MoreRow extends Row {
        @Override
        String key() {
            return "more";
        }

        @Override
        int rowHeight() {
            return 20;
        }

        @Override
        void activate() {
            loadMore();
        }

        @Override
        public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
            loadMore();
            return true;
        }

        @Override
        public void extractContent(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY,
                                   final boolean hovered, final float a) {
            final Component text = loadingMore
                    ? Component.translatable(PREFIX + "loading_more", LoadingDotsText.get(Util.getMillis()))
                    : Component.translatable(PREFIX + "more", hits == null ? 0 : hits.size(), count(totalHits));
            graphics.centeredText(font, text, getContentX() + getContentWidth() / 2, getContentY() + 4,
                    hovered && !loadingMore ? -1 : GRAY);
        }

        @Override
        public Component getNarration() {
            return Component.translatable(PREFIX + "more", hits == null ? 0 : hits.size(), count(totalHits));
        }
    }

    private final class InstalledRow extends Row {
        final InstalledMod mod;

        InstalledRow(final InstalledMod mod) {
            this.mod = mod;
        }

        @Override
        String key() {
            return mod.folder() + "/" + mod.fileName();
        }

        @Override
        int rowHeight() {
            return 25;
        }

        @Override
        void activate() {
            updateSelected();
        }

        @Override
        public void extractContent(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY,
                                   final boolean hovered, final float a) {
            final int x = getContentX();
            final int y = getContentY();
            final int w = getContentWidth();
            final String right;
            final int color;
            if (mod.update() != null) {
                right = Component.translatable(PREFIX + "update_available", mod.update()).getString();
                color = 0xFFFFFF55;
            } else if (!mod.active()) {
                right = Component.translatable(PREFIX + ("mods".equals(mod.folder()) ? "after_restart" : "not_loaded")).getString();
                color = 0xFFFFAA00;
            } else if (!mod.fromModrinth()) {
                right = Component.translatable(PREFIX + "not_from_modrinth").getString();
                color = DARK_GRAY;
            } else {
                right = "";
                color = GRAY;
            }
            final int rightWidth = font.width(right);
            graphics.text(font, right, x + w - rightWidth, y, color, false);
            final String name = fit(mod.title(), w - rightWidth - 8);
            graphics.text(font, name, x, y, mod.fromModrinth() ? -1 : GRAY, false);
            if (mod.version() != null) {
                final int after = x + font.width(name) + 4;
                graphics.text(font, fit(mod.version(), x + w - rightWidth - 8 - after), after, y, GRAY, false);
            }
            graphics.text(font, fit(mod.folder() + "/" + mod.fileName(), w), x, y + 11, DARK_GRAY, false);
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", mod.title());
        }
    }
}
