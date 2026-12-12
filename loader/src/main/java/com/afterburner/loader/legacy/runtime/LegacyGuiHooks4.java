package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;

public final class LegacyGuiHooks4 {
    private static final MethodHandle ENTITY_STATE = entityState();
    private static final MethodHandle INSERT_TEXT = insertText();

    private LegacyGuiHooks4() {
    }

    public static void renderEntityInInventory(final GuiGraphicsExtractor graphics, final float x, final float y,
            final float scale, final Vector3f translation, final Quaternionf angleX, final Quaternionf angleY,
            final LivingEntity entity) {
        if (ENTITY_STATE == null) {
            return;
        }
        try {
            final EntityRenderState state = (EntityRenderState) ENTITY_STATE.invoke(entity);
            final int left = (int) x - 256;
            final int top = (int) y - 256;
            final int right = (int) x + 256;
            final int bottom = (int) y + 256;
            graphics.entity(state, scale, translation, angleX, angleY, left, top, right, bottom);
        } catch (final Throwable e) {
        }
    }

    private static MethodHandle entityState() {
        try {
            return MethodHandles.privateLookupIn(InventoryScreen.class, MethodHandles.lookup()).findStatic(
                    InventoryScreen.class, "extractRenderState",
                    MethodType.methodType(EntityRenderState.class, LivingEntity.class));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static TabNavigationBar.Builder tabNavigationBuilder(final TabManager manager, final int width) {
        return TabNavigationBar.builder(manager, width, 24, 0, 0);
    }

    public static TabNavigationBar.Builder addTabs(final TabNavigationBar.Builder builder,
            final net.minecraft.client.gui.components.tabs.Tab[] tabs) {
        return builder;
    }

    public static void arrangeElements(final TabNavigationBar bar) {
        bar.arrangeElements(bar.getWidth());
    }

    public static Component screenTitle(final Screen screen) {
        return screen.getTitle();
    }

    public static void setScreenTitle(final Screen screen, final Component title) {
        com.afterburner.loader.forge.LegacyFieldAccess.set(screen, Screen.class, "title", title);
    }

    public static List<?> screenChildren(final Screen screen) {
        return screen.children();
    }

    public static List<?> screenNarratables(final Screen screen) {
        return (List<?>) field(screen, "narratables");
    }

    public static Identifier inworldMenuBackground() {
        return (Identifier) staticField(Screen.class, "INWORLD_MENU_BACKGROUND");
    }

    public static com.mojang.blaze3d.vertex.PoseStack pose(final GuiGraphicsExtractor graphics) {
        return LegacyClient.pose(graphics);
    }

    public static void applyScissor(final GuiGraphicsExtractor graphics,
            final net.minecraft.client.gui.navigation.ScreenRectangle rectangle) {
        graphics.enableScissor(rectangle.left(), rectangle.top(), rectangle.right(), rectangle.bottom());
    }

    public static GuiGraphicsExtractor newGraphics(final Minecraft minecraft,
            final LegacyMultiBufferSource.BufferSource buffers) {
        return new GuiGraphicsExtractor(minecraft, new GuiRenderState(),
                minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
    }

    public static GuiGraphicsExtractor newGraphics(final Minecraft minecraft,
            final com.mojang.blaze3d.vertex.PoseStack pose, final LegacyMultiBufferSource.BufferSource buffers) {
        return newGraphics(minecraft, buffers);
    }

    public static ChatScreen newChatScreen(final String initial) {
        return new ChatScreen(initial, false);
    }

    public static net.minecraft.client.gui.components.MultiLineEditBox newMultiLineEditBox(final Font font, final int x,
            final int y, final int width, final int height, final Component message, final Component placeholder) {
        return net.minecraft.client.gui.components.MultiLineEditBox.builder().setX(x).setY(y)
                .setPlaceholder(placeholder).build(font, width, height, message);
    }

    public static SpriteIconButton.Builder newSpriteIconBuilder(final Component message, final Button.OnPress onPress,
            final boolean iconOnly) {
        try {
            final Constructor<SpriteIconButton.Builder> constructor = SpriteIconButton.Builder.class
                    .getDeclaredConstructor(Component.class, Button.OnPress.class, boolean.class);
            constructor.setAccessible(true);
            return constructor.newInstance(message, onPress, iconOnly);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static net.minecraft.client.gui.screens.inventory.SignEditScreen newSignEditScreen(
            final SignBlockEntity sign, final boolean front, final boolean filtered) {
        return new net.minecraft.client.gui.screens.inventory.SignEditScreen(sign, LegacyGuiHooks3.signSlot(front),
                filtered);
    }

    public static net.minecraft.client.gui.screens.inventory.HangingSignEditScreen newHangingSignEditScreen(
            final SignBlockEntity sign, final boolean front, final boolean filtered) {
        return new net.minecraft.client.gui.screens.inventory.HangingSignEditScreen(sign,
                LegacyGuiHooks3.signSlot(front), filtered);
    }

    public static net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen newAbstractSignEditScreen(
            final SignBlockEntity sign, final boolean front, final boolean filtered) {
        return new net.minecraft.client.gui.screens.inventory.SignEditScreen(sign, LegacyGuiHooks3.signSlot(front),
                filtered);
    }

    public static net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen newAbstractSignEditScreen(
            final SignBlockEntity sign, final boolean front, final boolean filtered, final Component title) {
        return new net.minecraft.client.gui.screens.inventory.SignEditScreen(sign, LegacyGuiHooks3.signSlot(front),
                filtered);
    }

    public static boolean hideGui(final net.minecraft.client.Options options) {
        return Minecraft.getInstance().gui.hud.isHidden();
    }

    public static InputConstants.Key keyMappingKey(final net.minecraft.client.KeyMapping mapping) {
        return mapping.getKey();
    }

    public static InputConstants.Key keyMappingDefaultKey(final net.minecraft.client.KeyMapping mapping) {
        return mapping.getDefaultKey();
    }

    public static Identifier debugOverlayLayer() {
        return Identifier.fromNamespaceAndPath("neoforge", "debug_overlay");
    }

    public static void pingServer(final net.minecraft.client.multiplayer.ServerStatusPinger pinger,
            final net.minecraft.client.multiplayer.ServerData data, final Runnable success, final Runnable failure) {
        try {
            pinger.pingServer(data, success, failure, net.minecraft.server.network.EventLoopGroupHolder.remote(false));
        } catch (final java.net.UnknownHostException e) {
            failure.run();
        }
    }

    public static void openFresh(final Minecraft minecraft, final Screen parent) {
        net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(minecraft,
                () -> minecraft.gui.setScreen(parent));
    }

    public static void grabOrReleaseMouse(final long window, final int mode, final double x, final double y) {
        final Window gameWindow = Minecraft.getInstance().getWindow();
        if (mode == 0) {
            InputConstants.releaseMouse(gameWindow, x, y);
        } else {
            InputConstants.grabMouse(gameWindow, x, y);
        }
    }

    public static net.minecraft.client.OptionInstance<?> newOptionInstance(final String caption,
            final net.minecraft.client.OptionInstance.TooltipSupplier<?> tooltip,
            final net.minecraft.client.OptionInstance.CaptionBasedToString<?> toString,
            final net.minecraft.client.OptionInstance.ValueSet<?> values, final Object initial,
            final java.util.function.Consumer<?> consumer) {
        return newOption(caption, tooltip, toString, values, initial, consumer);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static net.minecraft.client.OptionInstance<?> newOption(final String caption,
            final net.minecraft.client.OptionInstance.TooltipSupplier<?> tooltip,
            final net.minecraft.client.OptionInstance.CaptionBasedToString<?> toString,
            final net.minecraft.client.OptionInstance.ValueSet<?> values, final Object initial,
            final java.util.function.Consumer<?> consumer) {
        return new net.minecraft.client.OptionInstance(caption, (net.minecraft.client.OptionInstance.TooltipSupplier) tooltip,
                (net.minecraft.client.OptionInstance.CaptionBasedToString) toString,
                (net.minecraft.client.OptionInstance.ValueSet) values, initial,
                (net.minecraft.client.OptionInstance.ValueUpdateListener) value -> ((java.util.function.Consumer) consumer).accept(value));
    }

    public static void setGuiScaleIgnored(final Window window, final double scale) {
    }

    public static void fillGhostRecipe(final net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener listener,
            final net.minecraft.world.item.crafting.display.RecipeDisplay display) {
        LegacyGuiHooks3.fillGhostRecipe(listener, display);
    }

    private static MethodHandle insertText() {
        try {
            return MethodHandles.privateLookupIn(Screen.class, MethodHandles.lookup()).findVirtual(Screen.class,
                    "insertText", MethodType.methodType(void.class, String.class, boolean.class));
        } catch (final ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Object field(final Object owner, final String name) {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                final java.lang.reflect.Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(owner);
            } catch (final NoSuchFieldException e) {
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static Object staticField(final Class<?> owner, final String name) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                final java.lang.reflect.Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(null);
            } catch (final NoSuchFieldException e) {
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    public static void blitSpritePart(final GuiGraphicsExtractor graphics, final net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
            final int textureWidth, final int textureHeight, final int u, final int v, final int x, final int y, final int blitOffset,
            final int uWidth, final int vHeight) {
        if (uWidth == 0 || vHeight == 0) {
            return;
        }
        graphics.blit(sprite.atlasLocation(), x, y, x + uWidth, y + vHeight, sprite.getU((float) u / textureWidth),
                sprite.getU((float) (u + uWidth) / textureWidth), sprite.getV((float) v / textureHeight),
                sprite.getV((float) (v + vHeight) / textureHeight));
    }

    public static void blitNineSlicedSprite(final GuiGraphicsExtractor graphics, final net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
            final net.minecraft.client.resources.metadata.gui.GuiSpriteScaling.NineSlice slice, final int x, final int y, final int blitOffset,
            final int width, final int height) {
        final MethodHandle handle = PrivateBlits.NINE_SLICED;
        if (handle == null) {
            graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
            return;
        }
        invokeBlit(handle, graphics, sprite, slice, x, y, width, height, -1);
    }

    public static void blitTiledSprite(final GuiGraphicsExtractor graphics, final net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
            final int x, final int y, final int blitOffset, final int width, final int height, final int u, final int v, final int spriteWidth,
            final int spriteHeight, final int nineSliceWidth, final int nineSliceHeight) {
        final MethodHandle handle = PrivateBlits.TILED;
        if (handle == null) {
            graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
            return;
        }
        invokeBlit(handle, graphics, sprite, x, y, width, height, u, v, spriteWidth, spriteHeight, nineSliceWidth, nineSliceHeight, -1);
    }

    private static void invokeBlit(final MethodHandle handle, final GuiGraphicsExtractor graphics, final Object... args) {
        final Object[] all = new Object[args.length + 2];
        all[0] = graphics;
        all[1] = net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
        System.arraycopy(args, 0, all, 2, args.length);
        try {
            handle.invokeWithArguments(all);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class PrivateBlits {
        static final MethodHandle NINE_SLICED = find("blitNineSlicedSprite", com.mojang.renderpearl.api.pipeline.RenderPipeline.class,
                net.minecraft.client.renderer.texture.TextureAtlasSprite.class, net.minecraft.client.resources.metadata.gui.GuiSpriteScaling.NineSlice.class,
                int.class, int.class, int.class, int.class, int.class);
        static final MethodHandle TILED = find("blitTiledSprite", com.mojang.renderpearl.api.pipeline.RenderPipeline.class,
                net.minecraft.client.renderer.texture.TextureAtlasSprite.class, int.class, int.class, int.class, int.class, int.class, int.class,
                int.class, int.class, int.class, int.class, int.class);

        private static MethodHandle find(final String name, final Class<?>... parameters) {
            try {
                return MethodHandles.lookup().unreflect(com.afterburner.loader.forge.LegacyFieldAccess.method(GuiGraphicsExtractor.class, name, parameters));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    public static LegacyBakedModel handleCameraTransforms(final com.mojang.blaze3d.vertex.PoseStack poseStack, final LegacyBakedModel model,
            final net.minecraft.world.item.ItemDisplayContext context, final boolean leftHand) {
        if (model != null) {
            model.getTransforms().getTransform(context).apply(leftHand, poseStack.last());
        }
        return model;
    }
}
