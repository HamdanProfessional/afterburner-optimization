package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.ClientAsset;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

public final class LegacyClient {
    private static final Map<GuiGraphicsExtractor, PoseStack> POSES = new WeakHashMap<>();
    private static final Map<String, KeyMapping.Category> CATEGORIES = new ConcurrentHashMap<>();

    private LegacyClient() {
    }

    public static net.minecraft.world.entity.Entity cameraEntity(final net.minecraft.client.Minecraft minecraft) {
        return minecraft.getCameraEntity();
    }

    public static Screen screen(final Minecraft minecraft) {
        return minecraft.gui.screen();
    }

    public static void setScreen(final Minecraft minecraft, final Screen screen) {
        minecraft.gui.setScreen(screen);
    }

    public static boolean hasShiftDown() {
        return Minecraft.getInstance().hasShiftDown();
    }

    public static boolean hasControlDown() {
        return Minecraft.getInstance().hasControlDown();
    }

    public static boolean hasAltDown() {
        return Minecraft.getInstance().hasAltDown();
    }

    public static boolean onOsx() {
        return net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.OSX;
    }

    public static net.minecraft.core.HolderLookup.Provider registryAccess() {
        final net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        return level != null ? level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
    }

    public static net.minecraft.world.level.Level level() {
        return Minecraft.getInstance().level;
    }

    public static boolean i18nExists(final String key) {
        return Language.getInstance().has(key);
    }

    private static int opaque(final int color) {
        return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final String text, final int x, final int y, final int color) {
        return drawString(g, font, text, x, y, color, true);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final String text, final int x, final int y, final int color,
            final boolean shadow) {
        if (text == null) {
            return x;
        }
        g.text(font, text, x, y, opaque(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final String text, final float x, final float y, final int color,
            final boolean shadow) {
        return drawString(g, font, text, Math.round(x), Math.round(y), color, shadow);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final FormattedCharSequence text, final int x, final int y,
            final int color) {
        return drawString(g, font, text, x, y, color, true);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final FormattedCharSequence text, final int x, final int y,
            final int color, final boolean shadow) {
        g.text(font, text, x, y, opaque(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final FormattedCharSequence text, final float x, final float y,
            final int color, final boolean shadow) {
        return drawString(g, font, text, Math.round(x), Math.round(y), color, shadow);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final Component text, final int x, final int y, final int color) {
        return drawString(g, font, text, x, y, color, true);
    }

    public static int drawString(final GuiGraphicsExtractor g, final Font font, final Component text, final int x, final int y, final int color,
            final boolean shadow) {
        g.text(font, text, x, y, opaque(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static void drawCenteredString(final GuiGraphicsExtractor g, final Font font, final String text, final int x, final int y,
            final int color) {
        g.centeredText(font, text, x, y, opaque(color));
    }

    public static void drawCenteredString(final GuiGraphicsExtractor g, final Font font, final Component text, final int x, final int y,
            final int color) {
        g.centeredText(font, text, x, y, opaque(color));
    }

    public static void drawCenteredString(final GuiGraphicsExtractor g, final Font font, final FormattedCharSequence text, final int x,
            final int y, final int color) {
        g.centeredText(font, text, x, y, opaque(color));
    }

    public static void drawWordWrap(final GuiGraphicsExtractor g, final Font font, final FormattedText text, final int x, final int y,
            final int width, final int color) {
        g.textWithWordWrap(font, text, x, y, width, opaque(color));
    }

    public static int drawStringWithBackdrop(final GuiGraphicsExtractor g, final Font font, final Component text, final int x, final int y,
            final int width, final int color) {
        g.textWithBackdrop(font, text, x, y, width, opaque(color));
        return width;
    }

    public static void blit(final GuiGraphicsExtractor g, final Identifier texture, final int x, final int y, final float u, final float v,
            final int width, final int height, final int textureWidth, final int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public static void blit(final GuiGraphicsExtractor g, final Identifier texture, final int x, final int y, final int u, final int v,
            final int width, final int height) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, 256, 256);
    }

    public static void blit(final GuiGraphicsExtractor g, final Identifier texture, final int x, final int y, final int blitOffset, final float u,
            final float v, final int width, final int height, final int textureWidth, final int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public static void blit(final GuiGraphicsExtractor g, final Identifier texture, final int x, final int y, final int width, final int height,
            final float u, final float v, final int uWidth, final int vHeight, final int textureWidth, final int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, uWidth, vHeight, textureWidth, textureHeight);
    }

    public static void blitSprite(final GuiGraphicsExtractor g, final Identifier sprite, final int x, final int y, final int width,
            final int height) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
    }

    public static void fill(final GuiGraphicsExtractor g, final Object renderType, final int x0, final int y0, final int x1, final int y1,
            final int color) {
        g.fill(x0, y0, x1, y1, color);
    }

    public static void flush(final GuiGraphicsExtractor g) {
    }

    public static PoseStack pose(final GuiGraphicsExtractor g) {
        synchronized (POSES) {
            return POSES.computeIfAbsent(g, k -> new GuiPose(k.pose()));
        }
    }

    public static void mulPose(final PoseStack pose, final Quaternionf rotation) {
        pose.rotate(rotation);
    }

    static final class GuiPose extends PoseStack {
        private final Matrix3x2fStack stack;

        GuiPose(final Matrix3x2fStack stack) {
            this.stack = stack;
        }

        @Override
        public void pushPose() {
            stack.pushMatrix();
        }

        @Override
        public void popPose() {
            stack.popMatrix();
        }

        @Override
        public void translate(final double x, final double y, final double z) {
            stack.translate((float) x, (float) y);
        }

        @Override
        public void translate(final float x, final float y, final float z) {
            stack.translate(x, y);
        }

        @Override
        public void scale(final float x, final float y, final float z) {
            stack.scale(x, y);
        }

        @Override
        public void rotate(final Quaternionfc rotation) {
            final Vector3f euler = rotation.getEulerAnglesXYZ(new Vector3f());
            stack.rotate(euler.z);
        }

        @Override
        public void setIdentity() {
            stack.identity();
        }
    }

    public static void noState() {
    }

    public static void noState(final boolean value) {
    }

    public static void noColor(final float r, final float g, final float b, final float a) {
    }

    public static void noTexture(final int unit, final Identifier texture) {
    }

    public static void noShader(final java.util.function.Supplier<?> shader) {
    }

    public static KeyMapping newKeyMapping(final String name, final int glfwKey, final String category) {
        return new KeyMapping(name, LegacyInput.toGame(glfwKey), category(category));
    }

    public static KeyMapping newKeyMapping(final String name, final InputConstants.Type type, final int code, final String category) {
        return new KeyMapping(name, type, type == InputConstants.Type.MOUSE ? LegacyInput.buttonToGame(code) : LegacyInput.toGame(code),
                category(category));
    }

    public static KeyMapping newKeyMapping(final String name, final net.minecraftforge.client.settings.IKeyConflictContext context,
            final InputConstants.Type type, final int code, final String category) {
        return new KeyMapping(name, context, type, gameCode(type, code), category(category), 0);
    }

    public static KeyMapping newKeyMapping(final String name, final net.minecraftforge.client.settings.IKeyConflictContext context,
            final net.minecraftforge.client.settings.KeyModifier modifier, final InputConstants.Type type, final int code,
            final String category) {
        return new KeyMapping(name, context, modifier, type, gameCode(type, code), category(category), 0);
    }

    public static KeyMapping newKeyMapping(final String name, final net.minecraftforge.client.settings.IKeyConflictContext context,
            final InputConstants.Key key, final String category) {
        return new KeyMapping(name, context, key, category(category), 0);
    }

    public static KeyMapping newKeyMapping(final String name, final net.minecraftforge.client.settings.IKeyConflictContext context,
            final net.minecraftforge.client.settings.KeyModifier modifier, final InputConstants.Key key, final String category) {
        return new KeyMapping(name, context, modifier, key, category(category), 0);
    }

    private static int gameCode(final InputConstants.Type type, final int code) {
        return type == InputConstants.Type.MOUSE ? LegacyInput.buttonToGame(code) : LegacyInput.toGame(code);
    }

    private static final ThreadLocal<InputConstants.Type> SUPER_KEY_TYPE = new ThreadLocal<>();

    public static InputConstants.Type keyType(final InputConstants.Type type) {
        SUPER_KEY_TYPE.set(type);
        return type;
    }

    public static int typedKeyCode(final int code) {
        final InputConstants.Type type = SUPER_KEY_TYPE.get();
        SUPER_KEY_TYPE.remove();
        return gameCode(type, code);
    }

    public static int keyOrder() {
        return 0;
    }

    public static String categoryName(final KeyMapping mapping) {
        return categoryName(mapping.getCategory());
    }

    public static String categoryName(final KeyMapping.Category category) {
        for (final Map.Entry<String, KeyMapping.Category> entry : CATEGORIES.entrySet()) {
            if (entry.getValue().equals(category)) {
                return entry.getKey();
            }
        }
        return category.id().toLanguageKey("key.category");
    }

    public static void setKey(final Options options, final KeyMapping mapping, final InputConstants.Key key) {
        mapping.setKey(key);
        KeyMapping.resetMapping();
        options.save();
    }

    public static KeyMapping.Category category(final String name) {
        return CATEGORIES.computeIfAbsent(name, n -> switch (n) {
            case "key.categories.movement" -> KeyMapping.Category.MOVEMENT;
            case "key.categories.misc" -> KeyMapping.Category.MISC;
            case "key.categories.multiplayer" -> KeyMapping.Category.MULTIPLAYER;
            case "key.categories.gameplay" -> KeyMapping.Category.GAMEPLAY;
            case "key.categories.inventory" -> KeyMapping.Category.INVENTORY;
            case "key.categories.creative" -> KeyMapping.Category.CREATIVE;
            case "key.categories.spectator" -> KeyMapping.Category.SPECTATOR;
            case "key.categories.ui" -> KeyMapping.Category.MISC;
            default -> KeyMapping.Category.register(Identifier.fromNamespaceAndPath("legacy", categoryPath(n)));
        });
    }

    public static String categoryPath(final String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    public static java.util.List<net.minecraft.client.renderer.rendertype.RenderType> chunkBufferLayers() {
        return java.util.List.of(net.minecraft.client.renderer.rendertype.RenderTypes.solidMovingBlock(),
                net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock(),
                net.minecraft.client.renderer.rendertype.RenderTypes.translucentMovingBlock());
    }

    public static void setRenderLayer(final Object blockOrFluid, final Object layer) {
    }

    public static net.minecraft.client.renderer.rendertype.RenderType guiOverlay() {
        return null;
    }

    public static <T> net.minecraft.client.gui.components.CycleButton.Builder<T> cycleBuilder(
            final java.util.function.Function<T, Component> names) {
        final InitialValue<T> initial = new InitialValue<>();
        final net.minecraft.client.gui.components.CycleButton.Builder<T> builder =
                new net.minecraft.client.gui.components.CycleButton.Builder<>(names, initial);
        initial.builder = builder;
        return builder;
    }

    public static <T> net.minecraft.client.gui.components.CycleButton.Builder<T> withInitialValue(
            final net.minecraft.client.gui.components.CycleButton.Builder<T> builder, final T value) {
        try {
            final java.lang.reflect.Field field = net.minecraft.client.gui.components.CycleButton.Builder.class.getDeclaredField("defaultValueSupplier");
            field.setAccessible(true);
            field.set(builder, (java.util.function.Supplier<T>) () -> value);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("CycleButton.Builder.withInitialValue could not be translated", e);
        }
        return builder;
    }

    private static final class InitialValue<T> implements java.util.function.Supplier<T> {
        net.minecraft.client.gui.components.CycleButton.Builder<T> builder;

        @Override
        @SuppressWarnings("unchecked")
        public T get() {
            try {
                final java.lang.reflect.Field field = net.minecraft.client.gui.components.CycleButton.Builder.class.getDeclaredField("values");
                field.setAccessible(true);
                final net.minecraft.client.gui.components.CycleButton.ValueListSupplier<T> values =
                        (net.minecraft.client.gui.components.CycleButton.ValueListSupplier<T>) field.get(builder);
                final java.util.List<T> list = values.getDefaultList();
                return list.isEmpty() ? null : list.get(0);
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    private static final Map<String, Integer> DYNAMIC_TEXTURES = new java.util.HashMap<>();

    public static void play(final SoundManager manager, final SoundInstance sound) {
        manager.play(sound);
    }

    public static boolean hideGui(final Options options) {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft != null && minecraft.gui != null && minecraft.gui.hud.isHidden();
    }

    public static int getPixelRGBA(final NativeImage image, final int x, final int y) {
        return ARGB.toABGR(image.getPixel(x, y));
    }

    public static void setPixelRGBA(final NativeImage image, final int x, final int y, final int argb) {
        image.setPixel(x, y, ARGB.fromABGR(argb));
    }

    public static double guiScale(final Window window) {
        return window.getGuiScale();
    }

    public static Identifier blockAtlas() {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    public static Identifier skinTexture(final PlayerSkin skin) {
        final ClientAsset.Texture body = skin.body();
        return body == null ? null : body.texturePath();
    }

    public static Identifier capeTexture(final PlayerSkin skin) {
        final ClientAsset.Texture cape = skin.cape();
        return cape == null ? null : cape.texturePath();
    }

    public static Identifier elytraTexture(final PlayerSkin skin) {
        final ClientAsset.Texture elytra = skin.elytra();
        return elytra == null ? null : elytra.texturePath();
    }

    public static net.minecraft.world.item.crafting.RecipeManager receivedRecipes(
            final net.minecraftforge.client.event.RecipesUpdatedEvent event) {
        return LegacyGameHooks.recipeManager(Minecraft.getInstance().level);
    }

    public static ChatComponent getChat(final Gui gui) {
        return gui.hud.getChat();
    }

    public static void noTexture(final int unit, final int texture) {
    }

    public static void tell(final Minecraft minecraft, final Runnable task) {
        minecraft.execute(task);
    }

    public static Overlay overlay(final Minecraft minecraft) {
        return minecraft.gui.overlay();
    }

    public static ToastManager toasts(final Minecraft minecraft) {
        return minecraft.gui.toastManager();
    }

    public static java.util.List<?> visibleToasts(final ToastManager manager) {
        try {
            final java.lang.reflect.Field field = ToastManager.class.getDeclaredField("visibleToasts");
            field.setAccessible(true);
            return (java.util.List<?>) field.get(manager);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return java.util.List.of();
        }
    }

    public static void addMessage(final ChatComponent chat, final Component message) {
        chat.addClientSystemMessage(message);
    }

    public static boolean matches(final KeyMapping mapping, final int key, final int scancode) {
        final int gameKey = LegacyInput.toGame(key);
        return gameKey != InputConstants.UNKNOWN.getValue() && mapping.matches(new KeyEvent(gameKey, gameKey, 0));
    }

    public static boolean matchesMouse(final KeyMapping mapping, final int button) {
        return mapping.matchesMouse(new MouseButtonEvent(0.0, 0.0, new MouseButtonInfo(LegacyInput.buttonToGame(button), 0)));
    }

    public static int screenWidth(final Minecraft minecraft, final int width) {
        return width;
    }

    public static Minecraft minecraftFor(final int ignored) {
        return Minecraft.getInstance();
    }

    public static int sameInt(final int value) {
        return value;
    }

    public static Identifier registerDynamicTexture(final TextureManager manager, final String name,
            final LegacyDynamicTexture texture) {
        return registerDynamicTexture(manager, name, (DynamicTexture) texture);
    }

    public static Identifier registerDynamicTexture(final TextureManager manager, final String name, final DynamicTexture texture) {
        final int number;
        synchronized (DYNAMIC_TEXTURES) {
            number = DYNAMIC_TEXTURES.merge(name, 1, Integer::sum);
        }
        final Identifier id = Identifier.withDefaultNamespace(String.format(Locale.ROOT, "dynamic/%s_%d", name, number));
        manager.register(id, texture);
        return id;
    }

    public static int blockColor(final BlockColors colors, final BlockState state, final BlockAndTintGetter level, final BlockPos pos,
            final int tint) {
        final BlockTintSource source = colors.getTintSource(state, tint);
        return source == null ? -1 : source.colorInWorld(state, level, pos);
    }

    public static int eventScanCode(final InputEvent.Key event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyPressed.Pre event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyPressed.Post event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyPressed event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyReleased.Pre event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyReleased.Post event) {
        return event.getInfo().key();
    }

    public static int eventScanCode(final ScreenEvent.KeyReleased event) {
        return event.getInfo().key();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean isEntityUpsideDown(final net.minecraft.world.entity.LivingEntity entity) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.getEntityRenderDispatcher() != null
                && minecraft.getEntityRenderDispatcher().getRenderer(entity) instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer renderer) {
            return renderer.isEntityUpsideDown(entity);
        }
        final net.minecraft.network.chat.Component name = entity.getCustomName();
        return name != null && ("Dinnerbone".equals(name.getString()) || "Grumm".equals(name.getString()));
    }

    public static int tooltipHeight(final ClientTooltipComponent self, final Font font, final MethodHandle old) {
        try {
            return (int) old.invoke(self);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static void tooltipImage(final ClientTooltipComponent self, final Font font, final int x, final int y, final int width,
            final int height, final GuiGraphicsExtractor graphics, final MethodHandle old) {
        try {
            old.invoke(self, font, x, y, graphics);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static int tooltipHeight(final ClientTooltipComponent self) {
        return self.getHeight(Minecraft.getInstance().font);
    }

    public static void tooltipImage(final ClientTooltipComponent self, final Font font, final int x, final int y,
            final GuiGraphicsExtractor graphics) {
        self.extractImage(font, x, y, self.getWidth(font), self.getHeight(font), graphics);
    }

    public static net.minecraft.server.MinecraftServer singleplayerServer() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    public static ClientLevel clientLevel(final LocalPlayer player) {
        return (ClientLevel) player.level();
    }
}
