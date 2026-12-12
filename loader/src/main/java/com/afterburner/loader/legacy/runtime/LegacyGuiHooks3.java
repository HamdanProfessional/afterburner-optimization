package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

public final class LegacyGuiHooks3 {
    private static final ConcurrentHashMap<Member, Optional<MethodHandle>> HANDLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Member, Optional<Field>> FIELDS = new ConcurrentHashMap<>();

    private static final Class<?> ENTRY_CLASS = entryClass();
    private static final MethodHandle INSERT_TEXT = handle(Screen.class, "insertText", MethodType.methodType(void.class,
            String.class, boolean.class));
    private static final MethodHandle CLICK_EVENT = handleStatic(Screen.class, "defaultHandleGameClickEvent",
            MethodType.methodType(void.class, net.minecraft.network.chat.ClickEvent.class, Minecraft.class, Screen.class));
    private static final MethodHandle ADD_RENDERABLE_WIDGET = handle(Screen.class, "addRenderableWidget",
            MethodType.methodType(net.minecraft.client.gui.components.events.GuiEventListener.class,
                    net.minecraft.client.gui.components.events.GuiEventListener.class));
    private static final MethodHandle ADD_WIDGET = handle(Screen.class, "addWidget", MethodType.methodType(
            net.minecraft.client.gui.components.events.GuiEventListener.class,
            net.minecraft.client.gui.components.events.GuiEventListener.class));
    private static final MethodHandle ADD_RENDERABLE_ONLY = handle(Screen.class, "addRenderableOnly", MethodType.methodType(
            net.minecraft.client.gui.components.Renderable.class, net.minecraft.client.gui.components.Renderable.class));
    private static final MethodHandle SET_INITIAL_FOCUS = handle(Screen.class, "setInitialFocus", MethodType.methodType(
            void.class, net.minecraft.client.gui.components.events.GuiEventListener.class));

    private LegacyGuiHooks3() {
    }

    public static boolean isPaste(final int key) {
        return shortcut(key, 86);
    }

    public static boolean isCut(final int key) {
        return shortcut(key, 88);
    }

    public static boolean isCopy(final int key) {
        return shortcut(key, 67);
    }

    public static boolean isSelectAll(final int key) {
        return shortcut(key, 65);
    }

    private static boolean shortcut(final int key, final int wanted) {
        final Minecraft minecraft = Minecraft.getInstance();
        return key == wanted && minecraft.hasControlDown() && !minecraft.hasShiftDown() && !minecraft.hasAltDown();
    }

    public static boolean handleComponentClicked(final Screen screen, final Style style) {
        if (style == null) {
            return false;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.hasShiftDown() && style.getInsertion() != null) {
            try {
                if (INSERT_TEXT != null) {
                    INSERT_TEXT.invoke(screen, style.getInsertion(), false);
                }
            } catch (final Throwable ignored) {
            }
            return true;
        }
        final net.minecraft.network.chat.ClickEvent event = style.getClickEvent();
        if (event == null) {
            return false;
        }
        try {
            if (CLICK_EVENT != null) {
                CLICK_EVENT.invoke(event, minecraft, screen);
            }
        } catch (final Throwable ignored) {
        }
        return true;
    }

    public static boolean isValidCharacterForName(final Screen screen, final String text, final char codePoint,
            final int cursor) {
        final MethodHandle handle = handle(Screen.class, "isValidCharacterForName", MethodType.methodType(boolean.class,
                String.class, int.class, int.class));
        return invokeBoolean(handle, screen, text, (int) codePoint, cursor);
    }

    public static net.minecraft.client.gui.components.events.GuiEventListener addRenderableWidget(final Screen screen,
            final net.minecraft.client.gui.components.events.GuiEventListener widget) {
        return (net.minecraft.client.gui.components.events.GuiEventListener) invoke(ADD_RENDERABLE_WIDGET, screen, widget);
    }

    public static net.minecraft.client.gui.components.events.GuiEventListener addWidget(final Screen screen,
            final net.minecraft.client.gui.components.events.GuiEventListener widget) {
        return (net.minecraft.client.gui.components.events.GuiEventListener) invoke(ADD_WIDGET, screen, widget);
    }

    public static net.minecraft.client.gui.components.Renderable addRenderableOnly(final Screen screen,
            final net.minecraft.client.gui.components.Renderable widget) {
        return (net.minecraft.client.gui.components.Renderable) invoke(ADD_RENDERABLE_ONLY, screen, widget);
    }

    public static void setInitialFocus(final Screen screen,
            final net.minecraft.client.gui.components.events.GuiEventListener widget) {
        invoke(SET_INITIAL_FOCUS, screen, widget);
    }

    public static void setTooltip(final Screen screen, final List<?> tooltip) {
    }

    public static void setTooltip(final Screen screen, final List<?> tooltip,
            final net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
            final boolean deferred) {
    }

    public static void setTooltip(final Screen screen, final Component tooltip) {
    }

    public static void setTooltip(final Screen screen, final net.minecraft.client.gui.components.Tooltip tooltip,
            final net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
            final boolean deferred) {
    }

    public static void clearTooltip(final Screen screen) {
    }

    public static void renderBlurredBackground(final Screen screen, final float partialTick) {
    }

    public static void setOverlayMessage(final Gui gui, final Component message, final boolean animate) {
        hud(gui).setOverlayMessage(message, animate);
    }

    public static void setTitle(final Gui gui, final Component title) {
        hud(gui).setTitle(title);
    }

    public static void setSubtitle(final Gui gui, final Component subtitle) {
        hud(gui).setSubtitle(subtitle);
    }

    public static void setNowPlaying(final Gui gui, final Component nowPlaying) {
        hud(gui).setNowPlaying(nowPlaying);
    }

    public static void resetTitleTimes(final Gui gui) {
        hud(gui).resetTitleTimes();
    }

    public static void clearTitles(final Gui gui) {
        hud(gui).clearTitles();
    }

    public static Font getFont(final Gui gui) {
        return hud(gui).getFont();
    }

    public static net.minecraft.client.gui.components.DebugScreenOverlay getDebugOverlay(final Gui gui) {
        return hud(gui).getDebugOverlay();
    }

    public static net.minecraft.client.gui.components.BossHealthOverlay getBossOverlay(final Gui gui) {
        return hud(gui).getBossOverlay();
    }

    public static net.minecraft.client.gui.components.PlayerTabOverlay getTabList(final Gui gui) {
        return hud(gui).getTabList();
    }

    public static net.minecraft.client.gui.components.spectator.SpectatorGui getSpectatorGui(final Gui gui) {
        return hud(gui).getSpectatorGui();
    }

    private static Hud hud(final Gui gui) {
        return gui.hud;
    }

    public static boolean isSingleplayer(final Minecraft minecraft) {
        final net.minecraft.client.server.IntegratedServer server = minecraft.getSingleplayerServer();
        return server != null && !server.isPublished();
    }

    public static net.minecraft.util.profiling.ProfilerFiller getProfiler(final Object minecraft) {
        return net.minecraft.util.profiling.Profiler.get();
    }

    public static boolean useAmbientOcclusion(final Minecraft minecraft) {
        return Boolean.TRUE.equals(minecraft.options.ambientOcclusion().get());
    }

    public static boolean renderNames(final Minecraft minecraft) {
        return !minecraft.gui.hud.isHidden();
    }

    public static boolean useShaderTransparency(final Minecraft minecraft) {
        return minecraft.options.graphicsPreset().get() == net.minecraft.client.GraphicsPreset.FABULOUS;
    }

    public static LegacyGuiSpriteManager getGuiSprites(final Minecraft minecraft) {
        return LegacyGuiSpriteManager.get();
    }

    static net.minecraft.server.players.ProfileResolver clientProfileResolver() {
        return Minecraft.getInstance().services().profileResolver();
    }

    static java.util.concurrent.Executor clientExecutor() {
        return Minecraft.getInstance();
    }

    public static com.mojang.authlib.minecraft.SessionService getMinecraftSessionService(final Minecraft minecraft) {
        return minecraft.services().sessionService();
    }

    public static net.minecraft.client.resources.SplashManager getSplashManager(final Minecraft minecraft) {
        return minecraft.gui.splashManager();
    }

    public static net.minecraft.client.multiplayer.chat.ChatListener getChatListener(final Minecraft minecraft) {
        return minecraft.gui.chatListener();
    }

    public static void disconnect(final Minecraft minecraft) {
        minecraft.disconnectWithSavingScreen();
    }

    public static void disconnect(final Minecraft minecraft, final Screen screen) {
        minecraft.disconnect(screen, false);
    }

    public static void setOverlay(final Minecraft minecraft, final net.minecraft.client.gui.screens.Overlay overlay) {
        minecraft.gui.setOverlay(overlay);
    }

    public static void setGuiScale(final Window window, final double scale) {
        window.setGuiScale((int) scale);
    }

    public static void toggleFullScreen(final Window window) {
        window.setFullscreen(!isFullscreen(window));
    }

    public static boolean isFullscreen(final Window window) {
        return invokeBoolean(handle(Window.class, "isWindowFullscreen", MethodType.methodType(boolean.class)), window);
    }

    public static void updateVsync(final Window window, final boolean vsync) {
    }

    public static void setFramerateLimit(final Window window, final int limit) {
    }

    public static MouseButtonInfo mouseButtonInfo(final int button) {
        return new MouseButtonInfo(LegacyInput.buttonToGame(button), 0);
    }

    public static int button(final MouseButtonInfo info) {
        return LegacyInput.buttonToLegacy(info.button());
    }

    public static KeyEvent keyEvent(final int key) {
        final int game = LegacyInput.toGame(key);
        return new KeyEvent(game, game, 0);
    }

    public static int key(final KeyEvent event) {
        return LegacyInput.toLegacy(event.key());
    }

    public static CharacterEvent charEvent(final char character) {
        return new CharacterEvent(character);
    }

    public static int codePoint(final char character) {
        return character;
    }

    public static char character(final int codePoint) {
        return codePoint >= 0 && codePoint <= Character.MAX_VALUE ? (char) codePoint : '?';
    }

    public static net.minecraft.world.level.block.entity.SignTextSlot signSlot(final boolean front) {
        return front ? net.minecraft.world.level.block.entity.SignTextSlot.FRONT
                : net.minecraft.world.level.block.entity.SignTextSlot.BACK;
    }

    public static boolean isFront(final net.minecraft.world.level.block.entity.SignTextSlot slot) {
        return slot == net.minecraft.world.level.block.entity.SignTextSlot.FRONT;
    }

    public static Component disconnectMessage() {
        return Component.translatable("multiplayer.status.quitting");
    }

    public static net.minecraft.world.inventory.RecipeBookMenu nullMenu() {
        return null;
    }

    public static List<?> emptyTabs() {
        return List.of();
    }

    public static void blitSprite(final GuiGraphicsExtractor graphics, final int x, final int y, final int blitOffset,
            final int width, final int height, final TextureAtlasSprite sprite) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
    }

    public static void blitSprite(final GuiGraphicsExtractor graphics, final int x, final int y, final int blitOffset,
            final int width, final int height, final TextureAtlasSprite sprite, final float red, final float green,
            final float blue, final float alpha) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height, argb(red, green, blue, alpha));
    }

    public static void blitSprite(final GuiGraphicsExtractor graphics, final Identifier sprite, final int x, final int y,
            final int blitOffset, final int width, final int height) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
    }

    public static void blitSprite(final GuiGraphicsExtractor graphics, final Identifier sprite, final int textureWidth,
            final int textureHeight, final int u, final int v, final int x, final int y, final int uWidth,
            final int vHeight) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, textureWidth, textureHeight, u, v, x, y, uWidth, vHeight);
    }

    public static void blitSprite(final GuiGraphicsExtractor graphics, final Identifier sprite, final int textureWidth,
            final int textureHeight, final int u, final int v, final int x, final int y, final int blitOffset,
            final int uWidth, final int vHeight) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, textureWidth, textureHeight, u, v, x, y, uWidth, vHeight);
    }

    private static int argb(final float red, final float green, final float blue, final float alpha) {
        return channel(alpha) << 24 | channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    private static int channel(final float value) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, value)) * 255.0F);
    }

    public static void fill(final GuiGraphicsExtractor graphics, final int minX, final int minY, final int maxX,
            final int maxY, final int z, final int color) {
        graphics.fill(minX, minY, maxX, maxY, color);
    }

    public static void fillGradient(final GuiGraphicsExtractor graphics, final int minX, final int minY,
            final int maxX, final int maxY, final int z, final int colorFrom, final int colorTo) {
        graphics.fillGradient(minX, minY, maxX, maxY, colorFrom, colorTo);
    }

    public static void drawManaged(final GuiGraphicsExtractor graphics, final Runnable work) {
        work.run();
    }

    public static void flushIfUnmanaged(final GuiGraphicsExtractor graphics) {
    }

    public static void translate(final GuiGraphicsExtractor graphics, final float x, final float y, final float z) {
        graphics.pose().translate(x, y);
    }

    public static void push(final GuiGraphicsExtractor graphics) {
        graphics.pose().pushMatrix();
    }

    public static void pop(final GuiGraphicsExtractor graphics) {
        graphics.pose().popMatrix();
    }

    public static void renderTooltipInternal(final GuiGraphicsExtractor graphics, final Font font,
            final List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> components,
            final int x, final int y,
            final net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner) {
        graphics.tooltip(font, components, x, y, positioner, null, false);
    }

    public static void setTooltip(final GuiGraphicsExtractor graphics, final Font font,
            final List<net.minecraft.util.FormattedCharSequence> lines,
            final net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
            final int x, final int y) {
        graphics.setTooltipForNextFrame(font, lines, positioner, x, y, false);
    }

    public static void renderTooltipBackground(final GuiGraphicsExtractor graphics, final int x, final int y,
            final int width, final int height, final int z) {
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, height, null);
    }

    public static void renderTooltipBackground(final GuiGraphicsExtractor graphics, final int x, final int y,
            final int width, final int height, final int z, final int background, final int borderStart,
            final int borderEnd) {
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, height, null);
    }

    public static void renderTooltipBackground(final GuiGraphicsExtractor graphics, final int x, final int y,
            final int width, final int height, final int z, final int background, final int borderStart,
            final int borderEnd, final int extra) {
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, width, height, null);
    }

    public static void refreshTooltip(final WidgetTooltipHolder holder, final boolean hovered,
            final boolean keyboard, final net.minecraft.client.gui.navigation.ScreenRectangle rectangle) {
    }

    public static void tooltipText(final net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent component,
            final Font font, final int x, final int y, final org.joml.Matrix4f matrix,
            final LegacyMultiBufferSource.BufferSource buffers) {
    }

    public static void renderSlotHighlight(final GuiGraphicsExtractor graphics, final int x, final int y,
            final int z) {
        graphics.fillGradient(x, y, x + 16, y + 16, 0x80FFFFFF, 0x80FFFFFF);
    }

    public static void setRenderHeader(final AbstractSelectionList<?> list, final boolean render, final int height) {
    }

    public static int headerHeight(final AbstractSelectionList<?> list) {
        return 0;
    }

    public static int getMaxPosition(final AbstractSelectionList<?> list) {
        int height = 0;
        for (final Object entry : list.children()) {
            if (entry instanceof net.minecraft.client.gui.layouts.LayoutElement element) {
                height += element.getHeight();
            }
        }
        return height;
    }

    public static boolean removeEntry(final AbstractSelectionList<?> list, final Object entry) {
        final MethodHandle old = handle(list.getClass(), "removeEntry", MethodType.methodType(boolean.class,
                ENTRY_CLASS));
        if (old != null) {
            return invokeBoolean(old, list, entry);
        }
        final MethodHandle remove = handle(AbstractSelectionList.class, "removeEntry", MethodType.methodType(void.class,
                ENTRY_CLASS));
        invoke(remove, list, entry);
        return true;
    }

    public static void removeEntryBridge(final AbstractSelectionList<?> list, final Object entry,
            final MethodHandle old) throws Throwable {
        old.invoke(list, entry);
    }

    public static void renderHeader(final AbstractSelectionList<?> list, final GuiGraphicsExtractor graphics,
            final int mouseX, final int mouseY) {
    }

    public static void renderDecorations(final AbstractSelectionList<?> list, final GuiGraphicsExtractor graphics,
            final int mouseX, final int mouseY) {
    }

    public static void entryRender(final Object entry, final GuiGraphicsExtractor graphics, final int index,
            final int top, final int left, final int width, final int height, final int mouseX, final int mouseY,
            final boolean hovering, final float partialTick) {
        final MethodHandle old = handle(entry.getClass(), "render", MethodType.methodType(void.class,
                GuiGraphicsExtractor.class, int.class, int.class, int.class, int.class, int.class, int.class,
                int.class, boolean.class, float.class));
        invoke(old, entry, graphics, index, top, left, width, height, mouseX, mouseY, hovering, partialTick);
    }

    public static void listItem(final AbstractSelectionList<?> list, final GuiGraphicsExtractor graphics,
            final int mouseX, final int mouseY, final float partialTick, final Object entry,
            final MethodHandle old) throws Throwable {
        final net.minecraft.client.gui.layouts.LayoutElement item =
                (net.minecraft.client.gui.layouts.LayoutElement) entry;
        old.invoke(list, graphics, mouseX, mouseY, partialTick, list.children().indexOf(item), item.getX(),
                item.getY(), item.getWidth(), item.getHeight());
    }

    public static void renderItem(final Object list, final GuiGraphicsExtractor graphics, final int mouseX,
            final int mouseY, final float partialTick, final int index, final int x, final int y, final int width,
            final int height) {
        final MethodHandle old = handle(list.getClass(), "renderItem", MethodType.methodType(void.class,
                GuiGraphicsExtractor.class, int.class, int.class, float.class, int.class, int.class, int.class,
                int.class, int.class));
        invoke(old, list, graphics, mouseX, mouseY, partialTick, index, x, y, width, height);
    }

    public static boolean isValidClickButton(final AbstractWidget widget, final int button) {
        final MethodHandle handle = handle(AbstractWidget.class, "isValidClickButton", MethodType.methodType(
                boolean.class, MouseButtonInfo.class));
        return invokeBoolean(handle, widget, new MouseButtonInfo(LegacyInput.buttonToGame(button), 0));
    }

    public static net.minecraft.client.gui.components.Tooltip getTooltip(final AbstractWidget widget) {
        final WidgetTooltipHolder holder = (WidgetTooltipHolder) field(widget, "tooltip");
        return holder == null ? null : holder.get();
    }

    public static WidgetTooltipHolder tooltip(final AbstractWidget widget) {
        return (WidgetTooltipHolder) field(widget, "tooltip");
    }

    public static int x(final AbstractWidget widget) {
        return widget.getX();
    }

    public static int y(final AbstractWidget widget) {
        return widget.getY();
    }

    public static Identifier menuListBackground() {
        return (Identifier) staticField(AbstractSelectionList.class, "MENU_LIST_BACKGROUND");
    }

    public static void onPress(final AbstractButton button) {
        button.onPress(new KeyEvent(0, 0, 0));
    }

    public static void renderString(final AbstractButton button, final GuiGraphicsExtractor graphics, final Font font,
            final int color) {
        graphics.centeredText(font, button.getMessage(), button.getX() + button.getWidth() / 2,
                button.getY() + (button.getHeight() - 8) / 2, color);
    }

    public static void renderScrollingString(final GuiGraphicsExtractor graphics, final Font font,
            final Component message, final int minX, final int y, final int maxX, final int height, final int color) {
        graphics.text(font, message, Math.max(minX, Math.min(minX, maxX)), y + (height - 8) / 2, color);
    }

    public static void renderScrollingString(final GuiGraphicsExtractor graphics, final Font font,
            final Component message, final int centerX, final int minX, final int y, final int maxX, final int height,
            final int color) {
        graphics.text(font, message, minX, y + (height - 8) / 2, color);
    }

    public static void renderScrollingString(final AbstractWidget widget, final GuiGraphicsExtractor graphics,
            final Font font, final int y, final int color) {
        graphics.text(font, widget.getMessage(), widget.getX(), y, color);
    }

    public static void setFormatter(final EditBox box,
            final java.util.function.BiFunction<String, Integer, net.minecraft.util.FormattedCharSequence> formatter) {
        box.addFormatter(formatter::apply);
    }

    public static boolean canLoseFocus(final EditBox box) {
        return Boolean.TRUE.equals(field(box, "canLoseFocus"));
    }

    public static int textColor(final EditBox box) {
        return intField(box, "textColor");
    }

    public static int highlightPos(final EditBox box) {
        return intField(box, "highlightPos");
    }

    public static boolean isEditable(final EditBox box) {
        final MethodHandle handle = handle(EditBox.class, "isEditable", MethodType.methodType(boolean.class));
        return invokeBoolean(handle, box);
    }

    public static int getMaxLength(final EditBox box) {
        final MethodHandle handle = handle(EditBox.class, "getMaxLength", MethodType.methodType(int.class));
        return (int) invoke(handle, box);
    }

    public static WidgetSprites editBoxSprites() {
        return (WidgetSprites) staticField(EditBox.class, "SPRITES");
    }

    public static Component tooltipMessage(final net.minecraft.client.gui.components.Tooltip tooltip) {
        return (Component) field(tooltip, "message");
    }

    @SuppressWarnings("unchecked")
    public static List<net.minecraft.util.FormattedCharSequence> tooltipCache(
            final net.minecraft.client.gui.components.Tooltip tooltip) {
        return (List<net.minecraft.util.FormattedCharSequence>) field(tooltip, "cachedTooltip");
    }

    public static net.minecraft.client.gui.components.Tooltip newTooltip(final Component message,
            final Component narration) {
        return net.minecraft.client.gui.components.Tooltip.create(message, narration);
    }

    public static net.minecraft.client.gui.components.Button.OnPress buttonOnPress(
            final net.minecraft.client.gui.components.Button button) {
        return (net.minecraft.client.gui.components.Button.OnPress) field(button, "onPress");
    }

    public static net.minecraft.client.gui.components.CycleButton.Builder<Boolean> booleanBuilder(
            final Component on, final Component off) {
        return net.minecraft.client.gui.components.CycleButton.booleanBuilder(on, off, false);
    }

    public static net.minecraft.client.gui.components.StringWidget setColor(
            final net.minecraft.client.gui.components.StringWidget widget, final int color) {
        widget.setMessage(widget.getMessage().copy().withStyle(style -> style.withColor(color)));
        return widget;
    }

    public static net.minecraft.client.gui.components.StringWidget alignLeft(
            final net.minecraft.client.gui.components.StringWidget widget) {
        return widget;
    }

    public static net.minecraft.client.gui.components.StringWidget alignCenter(
            final net.minecraft.client.gui.components.StringWidget widget) {
        return widget;
    }

    public static net.minecraft.client.gui.components.StringWidget alignRight(
            final net.minecraft.client.gui.components.StringWidget widget) {
        return widget;
    }

    public static void renderCentered(final net.minecraft.client.gui.components.MultiLineLabel label,
            final GuiGraphicsExtractor graphics, final int centerX, final int y) {
        label.visitLines(net.minecraft.client.gui.TextAlignment.CENTER, centerX, y, lineHeight(),
                graphics.textRenderer());
    }

    public static void renderCentered(final net.minecraft.client.gui.components.MultiLineLabel label,
            final GuiGraphicsExtractor graphics, final int centerX, final int y, final int width, final int height) {
        label.visitLines(net.minecraft.client.gui.TextAlignment.CENTER, centerX, y, lineHeight(),
                graphics.textRenderer());
    }

    public static int visitLines(final net.minecraft.client.gui.components.MultiLineLabel label,
            final net.minecraft.client.gui.TextAlignment alignment, final int x, final int y, final int lineHeight,
            final net.minecraft.client.gui.ActiveTextCollector collector) {
        return 0;
    }

    public static void renderLeftAligned(final net.minecraft.client.gui.components.MultiLineLabel label,
            final GuiGraphicsExtractor graphics, final int x, final int y, final int width, final int height) {
        label.visitLines(net.minecraft.client.gui.TextAlignment.LEFT, x, y, lineHeight(), graphics.textRenderer());
    }

    public static net.minecraft.client.gui.narration.NarrationTrigger narrationTrigger(
            final net.minecraft.client.gui.narration.NarrationElementOutput output) {
        return net.minecraft.client.gui.narration.NarrationTrigger.SYSTEM;
    }

    public static net.minecraft.client.gui.components.events.GuiEventListener leafComponent(
            final net.minecraft.client.gui.ComponentPath path) {
        return path.component();
    }

    private static int lineHeight() {
        return Minecraft.getInstance().font.lineHeight;
    }

    @SuppressWarnings("unchecked")
    public static Object cycleOnValueChange(final net.minecraft.client.gui.components.CycleButton<?> button) {
        return field(button, "onValueChange");
    }

    public static void registerMenuScreen(final net.minecraft.world.inventory.MenuType<?> type,
            final net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<?, ?> constructor) {
        final MethodHandle handle = handleStatic(net.minecraft.client.gui.screens.MenuScreens.class, "register",
                MethodType.methodType(void.class, net.minecraft.world.inventory.MenuType.class,
                        net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor.class));
        invoke(handle, type, constructor);
    }

    public static net.minecraft.client.gui.components.toasts.SystemToast multiline(final Minecraft minecraft,
            final net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId id, final Component title,
            final Component description) {
        return new net.minecraft.client.gui.components.toasts.SystemToast(id, title, description);
    }

    public static void pause(final net.minecraft.client.sounds.SoundManager manager) {
        manager.pauseAllExcept();
    }

    public static net.minecraft.client.sounds.SoundEngine soundEngine(
            final net.minecraft.client.sounds.SoundManager manager) {
        return (net.minecraft.client.sounds.SoundEngine) field(manager, "soundEngine");
    }

    public static net.minecraft.client.sounds.WeighedSoundEvents getSoundEvent(
            final net.minecraft.client.resources.sounds.SoundInstance instance) {
        return instance.getOrResolve(Minecraft.getInstance().getSoundManager());
    }

    public static float getTimeOfDay(final net.minecraft.client.multiplayer.ClientLevel level, final float partialTick) {
        final double day = level.getOverworldClockTime() / 24000.0 - 0.25;
        final double fraction = day - Math.floor(day);
        final double eased = 0.5 - Math.cos(fraction * Math.PI) / 2.0;
        return (float) ((fraction * 2.0 + eased) / 3.0);
    }

    public static float getShade(final net.minecraft.client.multiplayer.ClientLevel level, final Direction direction,
            final boolean shade) {
        return shade ? level.cardinalLighting().byFace(direction) : 1.0F;
    }

    public static java.util.UUID playerId(final net.minecraft.client.multiplayer.ClientPacketListener listener) {
        return listener.getLocalGameProfile().id();
    }

    public static boolean sendUnsignedCommand(final net.minecraft.client.multiplayer.ClientPacketListener listener,
            final String command) {
        listener.sendUnattendedCommand(command, null);
        return true;
    }

    public static com.mojang.blaze3d.font.GlyphInfo getGlyphInfo(final net.minecraft.client.gui.font.FontSet set,
            final int codePoint, final boolean filterFishy) {
        final net.minecraft.client.gui.font.glyphs.BakedGlyph glyph = set.source(filterFishy).getGlyph(codePoint);
        return glyph == null ? null : glyph.info();
    }

    public static net.minecraft.client.gui.font.glyphs.BakedGlyph getGlyph(
            final net.minecraft.client.gui.font.FontSet set, final int codePoint) {
        return set.source(true).getGlyph(codePoint);
    }

    public static Font newFont(
            final Function<Identifier, net.minecraft.client.gui.font.FontSet> fonts, final boolean filterFishy) {
        return new Font(fontProvider(fonts, filterFishy));
    }

    public static Font.Provider fontProvider(final Function<Identifier, net.minecraft.client.gui.font.FontSet> fonts,
            final boolean filterFishy) {
        return new Font.Provider() {
            @Override
            public net.minecraft.client.gui.GlyphSource glyphs(final net.minecraft.network.chat.FontDescription description) {
                final Identifier id = description instanceof net.minecraft.network.chat.FontDescription.Resource resource
                        ? resource.id() : Identifier.withDefaultNamespace("default");
                final net.minecraft.client.gui.font.FontSet set = fonts.apply(id);
                return set == null ? null : set.source(filterFishy);
            }

            @Override
            public net.minecraft.client.gui.font.glyphs.EffectGlyph effect() {
                final net.minecraft.client.gui.font.FontSet set =
                        fonts.apply(Identifier.withDefaultNamespace("default"));
                return set == null ? null : set.whiteGlyph();
            }
        };
    }

    public static Function<Identifier, net.minecraft.client.gui.font.FontSet> fontFunction(
            final Font.Provider provider) {
        return id -> null;
    }

    public static boolean fontFilter(final Font.Provider provider) {
        return false;
    }

    public static int getSlotColor(final int slot) {
        return 0x80FFFFFF;
    }

    public static net.minecraft.world.item.crafting.RecipeManager getRecipeManager(
            final net.minecraft.client.multiplayer.ClientPacketListener listener) {
        final net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : server.getRecipeManager();
    }

    public static Identifier uniformFont() {
        return Minecraft.DEFAULT_FONT;
    }

    public static LegacyPlayerInput playerInput(final net.minecraft.client.player.LocalPlayer player) {
        final net.minecraft.client.player.ClientInput input = player.input;
        final LegacyPlayerInput legacy = new LegacyPlayerInput();
        if (input == null) {
            return legacy;
        }
        final net.minecraft.world.phys.Vec2 move = input.getMoveVector();
        if (move != null) {
            legacy.leftImpulse = move.x;
            legacy.forwardImpulse = move.y;
        }
        final net.minecraft.world.entity.player.Input keys = input.keyPresses;
        if (keys != null) {
            legacy.up = keys.forward();
            legacy.down = keys.backward();
            legacy.left = keys.left();
            legacy.right = keys.right();
            legacy.jumping = keys.jump();
            legacy.shiftKeyDown = keys.shift();
        }
        return legacy;
    }

    public static Gui newGui(final Minecraft minecraft) {
        return new Gui(minecraft, new Hud(minecraft), new GuiRenderState());
    }

    public static Hud newHud() {
        return new Hud(Minecraft.getInstance());
    }

    public static Minecraft hudOwner(final Hud hud) {
        return Minecraft.getInstance();
    }

    public static void splashRender(final net.minecraft.client.gui.components.SplashRenderer renderer,
            final GuiGraphicsExtractor graphics, final int x, final Font font, final int color) {
    }

    public static GuiRenderState newGuiRenderState() {
        return new GuiRenderState();
    }

    public static int floatToInt(final float value) {
        return (int) value;
    }

    public static float intToFloat(final int value) {
        return value;
    }

    public static int screenWidth() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    public static int screenHeight() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    public static net.minecraft.client.gui.components.SplashRenderer newSplashRenderer(final String splash) {
        return new net.minecraft.client.gui.components.SplashRenderer(Component.literal(splash));
    }

    public static void renderBack(final Object entry, final GuiGraphicsExtractor graphics, final int index,
            final int top, final int left, final int width, final int height, final int mouseX, final int mouseY,
            final boolean hovering, final float partialTick) {
    }

    public static net.minecraft.client.OptionInstance.ValueUpdateListener<Object> valueListener(
            final java.util.function.Consumer<Object> consumer) {
        return consumer == null ? value -> { } : consumer::accept;
    }

    public static java.util.function.Consumer<Object> valueConsumer(
            final net.minecraft.client.OptionInstance.ValueUpdateListener<Object> listener) {
        return listener == null ? value -> { } : listener::valueChanged;
    }

    public static net.minecraft.world.inventory.Slot getHoveredSlot(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, final double x,
            final double y) {
        final MethodHandle handle = handle(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class,
                "getHoveredSlot", MethodType.methodType(net.minecraft.world.inventory.Slot.class, double.class,
                        double.class));
        return (net.minecraft.world.inventory.Slot) invoke(handle, screen, x, y);
    }

    public static void recalculateQuickCraftRemaining(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        final MethodHandle handle = handle(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class,
                "recalculateQuickCraftRemaining", MethodType.methodType(void.class));
        invoke(handle, screen);
    }

    public static boolean isHovering(final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen,
            final net.minecraft.world.inventory.Slot slot, final double x, final double y) {
        final MethodHandle handle = handle(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class,
                "isHovering", MethodType.methodType(boolean.class, net.minecraft.world.inventory.Slot.class,
                        double.class, double.class));
        return invokeBoolean(handle, screen, slot, x, y);
    }

    public static boolean hasClickedOutside(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, final double x,
            final double y, final int guiLeft, final int guiTop, final int button) {
        return hasClickedOutside4(screen, x, y, guiLeft, guiTop);
    }

    public static boolean hasClickedOutside4(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, final double x,
            final double y, final int slotX, final int slotY) {
        final MethodHandle handle = handle(screen.getClass(), "hasClickedOutside", MethodType.methodType(boolean.class,
                double.class, double.class, int.class, int.class));
        return invokeBoolean(handle, screen, x, y, slotX, slotY);
    }

    public static boolean hasClickedOutsideBridge(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, final double x,
            final double y, final int guiLeft, final int guiTop, final MethodHandle old) throws Throwable {
        return (boolean) old.invoke(screen, x, y, guiLeft, guiTop, 0);
    }

    public static void renderSlot(final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen,
            final GuiGraphicsExtractor graphics, final net.minecraft.world.inventory.Slot slot) {
        final MethodHandle handle = handle(screen.getClass(), "extractSlot", MethodType.methodType(void.class,
                GuiGraphicsExtractor.class, net.minecraft.world.inventory.Slot.class, int.class, int.class));
        invoke(handle, screen, graphics, slot, 0, 0);
    }

    public static void extractSlotBridge(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen,
            final GuiGraphicsExtractor graphics, final net.minecraft.world.inventory.Slot slot, final int x,
            final int y, final MethodHandle old) throws Throwable {
        old.invoke(screen, graphics, slot);
    }

    public static int quickCraftingType(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return intField(screen, "quickCraftingType");
    }

    public static boolean doubleclick(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return Boolean.TRUE.equals(field(screen, "doubleclick"));
    }

    public static ItemStack draggingItem(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return screen.getMenu().getCarried();
    }

    public static boolean isSplittingStack(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return Boolean.TRUE.equals(field(screen, "isQuickCrafting")) && intField(screen, "quickCraftingType") == 1;
    }

    public static ItemStack lastQuickMoved(
            final net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        return (ItemStack) field(screen, "lastQuickMoved");
    }

    public static Layout tabLayout(final net.minecraft.client.gui.components.tabs.Tab tab) {
        final FrameLayout layout = new FrameLayout();
        tab.visitChildren(child -> layout.addChild(child));
        return layout;
    }

    public static Component tabExtraNarration(final net.minecraft.client.gui.components.tabs.Tab tab) {
        return Component.empty();
    }

    public static void removeChildren(final Layout layout) {
    }

    public static void renderableState(final net.minecraft.client.gui.components.Renderable renderable,
            final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick) {
        final MethodHandle old = handle(renderable.getClass(), "render", MethodType.methodType(void.class,
                GuiGraphicsExtractor.class, int.class, int.class, float.class));
        invoke(old, renderable, graphics, mouseX, mouseY, partialTick);
    }

    public static void widgetState(final AbstractWidget widget, final GuiGraphicsExtractor graphics, final int mouseX,
            final int mouseY, final float partialTick) {
        final MethodHandle old = handle(widget.getClass(), "renderWidget", MethodType.methodType(void.class,
                GuiGraphicsExtractor.class, int.class, int.class, float.class));
        invoke(old, widget, graphics, mouseX, mouseY, partialTick);
    }

    public static void setRecipeBookMenu(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final net.minecraft.world.inventory.RecipeBookMenu menu) {
        if (menu == null) {
            return;
        }
        try {
            final Field field = net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class
                    .getDeclaredField("menu");
            field.setAccessible(true);
            field.set(book, menu);
        } catch (final ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    public static void recipeBookInit(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final int width, final int height, final Minecraft minecraft, final boolean narrow,
            final net.minecraft.world.inventory.RecipeBookMenu menu) {
        setRecipeBookMenu(book, menu);
        book.init(width, height, minecraft, narrow);
    }

    public static void recipeBookInitBridge(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book, final int width,
            final int height, final Minecraft minecraft, final boolean narrow, final MethodHandle old)
            throws Throwable {
        old.invoke(book, width, height, minecraft, narrow, field(book, "menu"));
    }

    public static void initVisuals(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book) {
        final MethodHandle handle = handle(net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class,
                "initVisuals", MethodType.methodType(void.class));
        invoke(handle, book);
    }

    public static void renderGhostRecipe(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final GuiGraphicsExtractor graphics, final int x, final int y, final boolean filtering,
            final float partialTick) {
        book.extractGhostRecipe(graphics, filtering);
    }

    public static void recipeBookTooltip(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final GuiGraphicsExtractor graphics, final int x, final int y, final int mouseX, final int mouseY) {
    }

    public static EditBox searchBox(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book) {
        return (EditBox) field(book, "searchBox");
    }

    public static net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> newRecipeBookComponent() {
        return new LegacyRecipeBookComponent();
    }

    public static boolean recipeBookClickedOutside(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final double x, final double y, final int left, final int top, final int width, final int height,
            final int button) {
        return book.hasClickedOutside(x, y, left, top, width, height);
    }

    public static boolean recipeBookClickedOutsideBridge(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book, final double x,
            final double y, final int left, final int top, final int width, final int height, final MethodHandle old)
            throws Throwable {
        return (boolean) old.invoke(book, x, y, left, top, width, height, 0);
    }

    public static WidgetSprites filterButtonTextures(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book) {
        return new WidgetSprites(Identifier.withDefaultNamespace("recipe_book/filter_enabled"),
                Identifier.withDefaultNamespace("recipe_book/filter_disabled"),
                Identifier.withDefaultNamespace("recipe_book/filter_enabled_highlighted"),
                Identifier.withDefaultNamespace("recipe_book/filter_disabled_highlighted"));
    }

    public static Component recipeFilterName(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book) {
        return Component.translatable("gui.recipebook.toggleRecipes.craftable");
    }

    public static boolean isCraftingSlot(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final net.minecraft.world.inventory.Slot slot) {
        return true;
    }

    public static void selectMatchingRecipes(
            final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final net.minecraft.client.gui.screens.recipebook.RecipeCollection collection,
            final net.minecraft.world.entity.player.StackedItemContents contents) {
    }

    public static void fillGhostRecipe(final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book,
            final net.minecraft.client.gui.screens.recipebook.GhostSlots slots,
            final net.minecraft.world.item.crafting.display.RecipeDisplay display,
            final net.minecraft.util.context.ContextMap context) {
    }

    public static net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> getRecipeBookComponent(
            final net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener listener) {
        final MethodHandle handle = handle(listener.getClass(), "getRecipeBookComponent", MethodType.methodType(
                net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.class));
        return (net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?>) invoke(handle, listener);
    }

    public static void fillGhostRecipe(final net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener listener,
            final net.minecraft.world.item.crafting.display.RecipeDisplay display) {
        final net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book = getRecipeBookComponent(listener);
        if (book != null) {
            book.fillGhostRecipe(display);
        }
    }

    public static void extractSignBackground(
            final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen,
            final GuiGraphicsExtractor graphics) {
    }

    public static Vector3fc signTextScale(
            final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen) {
        return new Vector3f(0.9765628F, 0.9765628F, 0.9765628F);
    }

    public static float signYOffset(final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen) {
        return 90.0F;
    }

    public static boolean isFrontText(
            final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen) {
        return field(screen, "slot") == net.minecraft.world.level.block.entity.SignTextSlot.FRONT;
    }

    public static net.minecraft.world.level.block.entity.SignBlockEntity sign(
            final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen) {
        return (net.minecraft.world.level.block.entity.SignBlockEntity) field(screen, "sign");
    }

    public static void signBackground(
            final net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen screen,
            final GuiGraphicsExtractor graphics, final MethodHandle old) throws Throwable {
        final net.minecraft.world.level.block.entity.SignBlockEntity sign =
                (net.minecraft.world.level.block.entity.SignBlockEntity) field(screen, "sign");
        old.invoke(screen, graphics, sign == null ? null : sign.getBlockState());
    }

    private static Class<?> entryClass() {
        try {
            return Class.forName("net.minecraft.client.gui.components.AbstractSelectionList$Entry");
        } catch (final ClassNotFoundException e) {
            return Object.class;
        }
    }

    private record Member(Class<?> owner, String name, Object type, boolean isStatic) {
    }

    public static LegacyBlockEntityWithoutLevelRenderer customRenderer(
            final net.minecraftforge.client.extensions.common.IClientItemExtensions extensions) {
        if (extensions == null) {
            return LegacyBlockEntityWithoutLevelRenderer.get();
        }
        final MethodHandle own = handle(extensions.getClass(), "getCustomRenderer",
                MethodType.methodType(LegacyBlockEntityWithoutLevelRenderer.class));
        return invoke(own, extensions) instanceof final LegacyBlockEntityWithoutLevelRenderer renderer
                ? renderer : LegacyBlockEntityWithoutLevelRenderer.get();
    }

    public static LegacyBlockEntityWithoutLevelRenderer defaultCustomRenderer(
            final net.minecraftforge.client.extensions.common.IClientItemExtensions extensions) {
        return LegacyBlockEntityWithoutLevelRenderer.get();
    }

    private static MethodHandle handle(final Class<?> owner, final String name, final MethodType type) {
        return HANDLES.computeIfAbsent(new Member(owner, name, type, false), key -> {
            try {
                return Optional.of(MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, name, type));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private static MethodHandle handleStatic(final Class<?> owner, final String name, final MethodType type) {
        return HANDLES.computeIfAbsent(new Member(owner, name, type, true), key -> {
            try {
                return Optional.of(MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findStatic(owner, name, type));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private static Field findField(final Class<?> owner, final String name, final boolean isStatic) {
        return FIELDS.computeIfAbsent(new Member(owner, name, null, isStatic), key -> {
            for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
                try {
                    final Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return Optional.of(field);
                } catch (final NoSuchFieldException e) {
                } catch (final RuntimeException e) {
                    return Optional.empty();
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    private static Object invoke(final MethodHandle handle, final Object receiver, final Object... args) {
        if (handle == null) {
            return null;
        }
        try {
            return handle.invokeWithArguments(prepend(receiver, args));
        } catch (final Throwable e) {
            return null;
        }
    }

    private static boolean invokeBoolean(final MethodHandle handle, final Object receiver, final Object... args) {
        return Boolean.TRUE.equals(invoke(handle, receiver, args));
    }

    private static Object[] prepend(final Object receiver, final Object[] args) {
        final Object[] all = new Object[args.length + 1];
        all[0] = receiver;
        System.arraycopy(args, 0, all, 1, args.length);
        return all;
    }

    private static Object field(final Object owner, final String name) {
        final Field field = findField(owner.getClass(), name, false);
        try {
            return field == null ? null : field.get(owner);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static int intField(final Object owner, final String name) {
        final Object value = field(owner, name);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static Object staticField(final Class<?> owner, final String name) {
        final Field field = findField(owner, name, true);
        try {
            return field == null ? null : field.get(null);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
