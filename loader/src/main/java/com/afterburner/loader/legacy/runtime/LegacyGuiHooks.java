package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.level.CardinalLighting;

public final class LegacyGuiHooks {
    private static final Set<Class<?>> BROKEN = ConcurrentHashMap.newKeySet();
    private static final Map<Toast, Toast.Visibility> TOAST_VISIBILITY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Class<?>, MethodHandle> SHADES = new ConcurrentHashMap<>();

    private LegacyGuiHooks() {
    }

    public static void entryContent(final Object entry, final GuiGraphicsExtractor graphics,
            final int mouseX, final int mouseY, final boolean hovering, final float partialTick, final MethodHandle old)
            throws Throwable {
        if (BROKEN.contains(entry.getClass())) {
            return;
        }
        final LayoutElement layout = (LayoutElement) entry;
        try {
            old.invoke(entry, graphics, entryIndex(entry), layout.getY(), layout.getX(), layout.getWidth(), layout.getHeight(),
                    mouseX, mouseY, hovering, partialTick);
        } catch (final Throwable error) {
            failed(entry, error);
        }
    }

    private static final Map<Class<?>, Optional<Field>> LIST_FIELDS = new ConcurrentHashMap<>();

    private static int entryIndex(final Object entry) {
        final Field field = listField(entry.getClass());
        if (field == null) {
            return 0;
        }
        try {
            final AbstractSelectionList<?> list = (AbstractSelectionList<?>) field.get(entry);
            return list == null ? 0 : Math.max(0, list.children().indexOf(entry));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private static Field listField(final Class<?> type) {
        return LIST_FIELDS.computeIfAbsent(type, key -> {
            for (Class<?> current = key; current != null; current = current.getSuperclass()) {
                try {
                    final Field field = current.getDeclaredField("list");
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

    public static void toastRender(final Toast toast, final GuiGraphicsExtractor graphics, final Font font,
            final long time, final MethodHandle old) throws Throwable {
        if (BROKEN.contains(toast.getClass())) {
            return;
        }
        try {
            TOAST_VISIBILITY.put(toast, (Toast.Visibility) old.invoke(toast, graphics,
                    Minecraft.getInstance().gui.toastManager(), time));
        } catch (final Throwable error) {
            failed(toast, error);
        }
    }

    public static void toastUpdate(final Toast toast, final ToastManager manager, final long time, final MethodHandle old)
            throws Throwable {
        if (BROKEN.contains(toast.getClass())) {
            return;
        }
        try {
            TOAST_VISIBILITY.put(toast, (Toast.Visibility) old.invoke(toast, scratch(), manager, time));
        } catch (final Throwable error) {
            failed(toast, error);
        }
    }

    public static Toast.Visibility toastVisibility(final Toast toast, final MethodHandle old) {
        if (BROKEN.contains(toast.getClass())) {
            return Toast.Visibility.HIDE;
        }
        final Toast.Visibility known = TOAST_VISIBILITY.get(toast);
        return known == null ? Toast.Visibility.SHOW : known;
    }

    private static GuiGraphicsExtractor scratch() {
        final Minecraft minecraft = Minecraft.getInstance();
        return new GuiGraphicsExtractor(minecraft, new GuiRenderState(), minecraft.getWindow().getGuiScaledWidth(),
                minecraft.getWindow().getGuiScaledHeight());
    }

    public static void buttonPress(final AbstractButton button, final InputWithModifiers input, final MethodHandle old)
            throws Throwable {
        try {
            old.invoke(button);
        } catch (final Throwable error) {
            failed(button, error);
        }
    }

    public static VertexConsumer vertexColor(final VertexConsumer consumer, final int color) {
        return consumer.setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), ARGB.alpha(color));
    }

    public static VertexConsumer vertexLineWidth(final VertexConsumer consumer, final float width) {
        return consumer;
    }

    public static VertexConsumer vertexUv3(final VertexConsumer consumer, final float u, final float v) {
        return consumer;
    }

    public static VertexConsumer vertexWhiteAlpha(final VertexConsumer consumer, final int alpha) {
        return consumer.setColor(ARGB.color(alpha, 0xFFFFFF));
    }

    public static CardinalLighting cardinalLighting(final BlockAndTintGetter level) {
        return new CardinalLighting(shade(level, Direction.DOWN), shade(level, Direction.UP),
                shade(level, Direction.NORTH), shade(level, Direction.SOUTH), shade(level, Direction.WEST),
                shade(level, Direction.EAST));
    }

    private static float shade(final BlockAndTintGetter level, final Direction direction) {
        MethodHandle handle = SHADES.get(level.getClass());
        if (handle == null) {
            handle = findShade(level.getClass());
            if (handle != null) {
                SHADES.put(level.getClass(), handle);
            }
        }
        if (handle == null) {
            return CardinalLighting.DEFAULT.byFace(direction);
        }
        try {
            return (float) handle.invoke(level, direction, true);
        } catch (final Throwable e) {
            return CardinalLighting.DEFAULT.byFace(direction);
        }
    }

    private static MethodHandle findShade(final Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVirtual(type, "getShade",
                    MethodType.methodType(float.class, Direction.class, boolean.class));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static Function<Identifier, TextureAtlasSprite> textureAtlas(final Minecraft minecraft,
            final Identifier atlas) {
        return sprite -> {
            try {
                return minecraft.getAtlasManager().getAtlasOrThrow(atlas).getSprite(sprite);
            } catch (final RuntimeException e) {
                return null;
            }
        };
    }

    public static TextureAtlasSprite quadSprite(final BakedQuad quad) {
        return quad.materialInfo().sprite();
    }

    public static int quadTintIndex(final BakedQuad quad) {
        return quad.materialInfo().tintIndex();
    }

    public static Direction quadDirection(final BakedQuad quad) {
        return quad.direction();
    }

    public static boolean quadTinted(final BakedQuad quad) {
        return quad.materialInfo().isTinted();
    }

    public static boolean quadShade(final BakedQuad quad) {
        return quad.materialInfo().shadeDirectionOverride() == null;
    }

    public static boolean quadAmbientOcclusion(final BakedQuad quad) {
        return true;
    }

    private static final int FULL_BRIGHT = 0x00F000F0;

    public static int[] quadVertices(final BakedQuad quad) {
        final int[] vertices = new int[32];
        for (int vertex = 0; vertex < 4; vertex++) {
            final int at = vertex * 8;
            vertices[at] = Float.floatToRawIntBits(quad.position(vertex).x());
            vertices[at + 1] = Float.floatToRawIntBits(quad.position(vertex).y());
            vertices[at + 2] = Float.floatToRawIntBits(quad.position(vertex).z());
            vertices[at + 3] = -1;
            final long uv = quad.packedUV(vertex);
            vertices[at + 4] = Float.floatToRawIntBits(UVPair.unpackU(uv));
            vertices[at + 5] = Float.floatToRawIntBits(UVPair.unpackV(uv));
            vertices[at + 6] = FULL_BRIGHT;
            vertices[at + 7] = 0;
        }
        return vertices;
    }

    public static void openUri(final Util.OS os, final String uri) {
        try {
            openUri(os, new URI(uri));
        } catch (final URISyntaxException e) {
        }
    }

    public static void openUri(final Util.OS os, final URI uri) {
        try {
            Blaze3D.openUri(uri);
        } catch (final RuntimeException | LinkageError e) {
        }
    }

    public static void openPath(final Util.OS os, final Path path) {
        try {
            Blaze3D.openPath(path);
        } catch (final RuntimeException | LinkageError e) {
        }
    }

    public static URI uri(final String text) {
        try {
            return new URI(text);
        } catch (final URISyntaxException e) {
            return URI.create("about:blank");
        }
    }

    public static String uriText(final URI uri) {
        return uri.toString();
    }

    public static ConfirmLinkScreen newConfirmLink(final BooleanConsumer callback, final String url,
            final boolean showWarning) {
        return new ConfirmLinkScreen(callback, uri(url), showWarning);
    }

    public static void confirmLinkNow(final Screen screen, final String url, final boolean showWarning) {
        ConfirmLinkScreen.confirmLinkNow(screen, uri(url), showWarning);
    }

    public static void confirmLinkNow(final Screen screen, final String url) {
        ConfirmLinkScreen.confirmLinkNow(screen, uri(url));
    }

    public static Button.OnPress confirmLink(final Screen screen, final String url, final boolean showWarning) {
        return ConfirmLinkScreen.confirmLink(screen, uri(url), showWarning);
    }

    public static Button.OnPress confirmLink(final Screen screen, final String url) {
        return ConfirmLinkScreen.confirmLink(screen, uri(url));
    }

    public static void editBoxFilter(final EditBox box, final Predicate<String> filter) {
    }

    public static void widgetFilter(final AbstractWidget widget, final Predicate<String> filter) {
    }

    public static AbstractScrollArea.ScrollbarSettings scrollbarSettings() {
        return AbstractScrollArea.defaultSettings(6);
    }

    private static final Map<Class<?>, Optional<MethodHandle>> INNER_HEIGHTS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<MethodHandle>> CONTENT_RENDERS = new ConcurrentHashMap<>();

    public static int scrollContentHeight(final AbstractScrollArea widget) {
        final MethodHandle inner = handle(widget.getClass(), "getInnerHeight", MethodType.methodType(int.class), INNER_HEIGHTS);
        if (inner == null) {
            return widget.getHeight();
        }
        try {
            return (int) inner.invoke(widget);
        } catch (final Throwable e) {
            return widget.getHeight();
        }
    }

    public static int innerPadding(final Object widget) {
        return 4;
    }

    public static int totalInnerPadding(final Object widget) {
        return 8;
    }

    public static void scrollExtractState(final AbstractScrollArea widget, final GuiGraphicsExtractor graphics,
            final int mouseX, final int mouseY, final float partialTick) throws Throwable {
        if (!widget.visible) {
            return;
        }
        final int x = widget.getX();
        final int y = widget.getY();
        final int right = x + widget.getWidth();
        final int bottom = y + widget.getHeight();
        boolean scissored = false;
        boolean pushed = false;
        try {
            graphics.enableScissor(x + 1, y + 1, right - 1, bottom - 1);
            scissored = true;
            graphics.pose().pushMatrix();
            pushed = true;
            graphics.pose().translate(0.0F, (float) -widget.scrollAmount());
            final MethodHandle contents = handle(widget.getClass(), "renderContents", MethodType.methodType(void.class,
                    GuiGraphicsExtractor.class, int.class, int.class, float.class), CONTENT_RENDERS);
            if (contents != null) {
                contents.invoke(widget, graphics, mouseX, mouseY, partialTick);
            }
        } catch (final Throwable error) {
            failed(widget, error);
        } finally {
            if (pushed) {
                graphics.pose().popMatrix();
            }
            if (scissored) {
                graphics.disableScissor();
            }
        }
    }

    public static boolean canSeeEffects(final AbstractContainerScreen<?> screen) {
        return screen.width - (ContainerFields.left(screen) + ContainerFields.width(screen) + 2) >= 32;
    }

    private static final class ContainerFields {
        static final java.lang.reflect.Field LEFT_POS = find("leftPos");
        static final java.lang.reflect.Field IMAGE_WIDTH = find("imageWidth");

        private ContainerFields() {
        }

        private static java.lang.reflect.Field find(final String name) {
            try {
                final java.lang.reflect.Field field = AbstractContainerScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (final NoSuchFieldException | RuntimeException e) {
                return null;
            }
        }

        static int left(final AbstractContainerScreen<?> screen) {
            final int value = read(LEFT_POS, screen);
            return value == Integer.MIN_VALUE ? (screen.width - width(screen)) / 2 : value;
        }

        static int width(final AbstractContainerScreen<?> screen) {
            final int value = read(IMAGE_WIDTH, screen);
            return value == Integer.MIN_VALUE ? 176 : value;
        }

        private static int read(final java.lang.reflect.Field field, final AbstractContainerScreen<?> screen) {
            if (field == null) {
                return Integer.MIN_VALUE;
            }
            try {
                return field.getInt(screen);
            } catch (final IllegalAccessException | RuntimeException e) {
                return Integer.MIN_VALUE;
            }
        }
    }

    private static MethodHandle handle(final Class<?> owner, final String name, final MethodType type,
            final Map<Class<?>, Optional<MethodHandle>> cache) {
        return cache.computeIfAbsent(owner, key -> {
            try {
                return Optional.of(MethodHandles.privateLookupIn(key, MethodHandles.lookup()).findVirtual(key, name, type));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private static void failed(final Object object, final Throwable error) throws Throwable {
        final Throwable gap;
        if (error instanceof LinkageError linkage) {
            gap = LegacyListenerGuard.gap(linkage) ? linkage : null;
        } else if (error instanceof RuntimeException runtime) {
            final LinkageError wrapped = LegacyListenerGuard.wrappedGap(runtime);
            gap = wrapped != null ? wrapped : LegacyHooks.leftOutEntry(runtime) ? runtime : null;
        } else {
            gap = null;
        }
        if (gap == null) {
            throw error;
        }
        if (BROKEN.add(object.getClass())) {
            LegacyEvents.LOGGER.warn("1.21 {} draws with something 26.3 lacks ({}); it is not drawn", object.getClass().getName(),
                    LegacyNotices.reason(gap));
        }
    }
}
