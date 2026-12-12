package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.BiConsumer;

import com.mojang.datafixers.util.Pair;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.minecraftforge.client.extensions.common.IClientBlockExtensions;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundAction;
import net.minecraftforge.common.extensions.IForgeBlock;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.server.ServerLifecycleHooks;

import org.joml.Vector4f;

public final class LegacyOverrideHooks {
    private LegacyOverrideHooks() {
    }

    public static void extractBackgroundBridge(final AbstractContainerScreen<?> self,
            final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick,
            final MethodHandle old) {
        call(() -> {
            BASE_EXTRACT_BACKGROUND.get(self.getClass()).invoke(self, graphics, mouseX, mouseY, partialTick);
            old.invoke(self, graphics, partialTick, mouseX, mouseY);
            return null;
        });
    }

    public static void superRenderBg(final AbstractContainerScreen<?> self, final GuiGraphicsExtractor graphics,
            final float partialTick, final int mouseX, final int mouseY) {
        call(() -> {
            BASE_EXTRACT_BACKGROUND.get(self.getClass()).invoke(self, graphics, mouseX, mouseY, partialTick);
            return null;
        });
    }

    public static void renderBg(final AbstractContainerScreen<?> self, final GuiGraphicsExtractor graphics,
            final float partialTick, final int mouseX, final int mouseY) {
        self.extractBackground(graphics, mouseX, mouseY, partialTick);
    }

    public static void extractBlurredBackgroundBridge(final Screen self, final GuiGraphicsExtractor graphics,
            final MethodHandle old) {
        final Object outer = blurGraphics;
        blurGraphics = graphics;
        try {
            call(() -> old.invoke(self, partialTick()));
        } finally {
            blurGraphics = outer;
        }
    }

    private static Object blurGraphics;

    public static void superRenderBlurredBackground(final Screen self, final float partialTick) {
        final Object graphics = blurGraphics;
        if (graphics != null) {
            call(() -> BASE_EXTRACT_BLURRED_BACKGROUND.get(self.getClass()).invoke(self, (GuiGraphicsExtractor) graphics));
        }
    }

    private static float partialTick() {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? 0.0F : minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static Identifier noItemIcon(final Pair<?, ?> pair) {
        return pair == null || !(pair.getFirst() instanceof Identifier icon) ? null : icon;
    }

    public static Pair<Identifier, Identifier> noItemIconPair(final Identifier icon) {
        return icon == null ? null : Pair.of(icon, icon);
    }

    public static int analogOutputSignal(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos, final Direction direction, final MethodHandle old) {
        return (Integer) call(() -> old.invoke(self, state, level, pos));
    }

    public static int superAnalogOutputSignal(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos) {
        return (Integer) call(() -> BASE_ANALOG_OUTPUT.get(self.getClass()).invoke(self, state, level, pos, Direction.NORTH));
    }

    public static int analogOutputSignalCall(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos) {
        return state.getAnalogOutputSignal(level, pos, Direction.NORTH);
    }

    public static boolean propagatesSkylightDownBridge(final BlockBehaviour self, final BlockState state,
            final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    public static boolean superPropagatesSkylightDown(final BlockBehaviour self, final BlockState state,
            final BlockGetter level, final BlockPos pos) {
        return (Boolean) call(() -> BASE_PROPAGATES_SKYLIGHT.get(self.getClass()).invoke(self, state));
    }

    public static boolean propagatesSkylightDownCall(final BlockBehaviour self, final BlockState state,
            final BlockGetter level, final BlockPos pos) {
        return state.propagatesSkylightDown();
    }

    public static VoxelShape getOcclusionShapeBridge(final BlockBehaviour self, final BlockState state,
            final MethodHandle old) {
        return (VoxelShape) call(() -> old.invoke(self, state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    public static VoxelShape superGetOcclusionShape(final BlockBehaviour self, final BlockState state,
            final BlockGetter level, final BlockPos pos) {
        return (VoxelShape) call(() -> BASE_OCCLUSION_SHAPE.get(self.getClass()).invoke(self, state));
    }

    public static VoxelShape getOcclusionShapeCall(final BlockBehaviour self, final BlockState state,
            final BlockGetter level, final BlockPos pos) {
        return state.getOcclusionShape();
    }

    public static int lightDampeningBridge(final BlockBehaviour self, final BlockState state, final MethodHandle old) {
        return (Integer) call(() -> old.invoke(self, state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    public static int superLightBlock(final BlockBehaviour self, final BlockState state, final BlockGetter level,
            final BlockPos pos) {
        return (Integer) call(() -> BASE_LIGHT_DAMPENING.get(self.getClass()).invoke(self, state));
    }

    public static int lightBlockCall(final BlockBehaviour self, final BlockState state, final BlockGetter level,
            final BlockPos pos) {
        return state.getLightDampening();
    }

    public static void superOnExplosionHit(final BlockBehaviour self, final BlockState state, final Level level,
            final BlockPos pos, final net.minecraft.world.level.Explosion explosion,
            final BiConsumer<ItemStack, BlockPos> consumer) {
        call(() -> {
            BASE_ON_EXPLOSION_HIT.get(self.getClass()).invoke(self, state, (net.minecraft.server.level.ServerLevel) level,
                    pos, explosion, consumer);
            return null;
        });
    }

    public static void superWasExploded(final Block self, final Level level, final BlockPos pos,
            final net.minecraft.world.level.Explosion explosion) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            call(() -> BASE_WAS_EXPLODED.get(self.getClass()).invoke(self, server, pos, explosion));
        }
    }

    public static ItemStack superCloneItemStackHit(final IForgeBlock self, final BlockState state, final HitResult hit,
            final LevelReader level, final BlockPos pos, final Player player) {
        return (ItemStack) call(() -> BASE_CLONE_ITEM_STACK.get(self.getClass()).invoke(self, level, pos, state, false));
    }

    public static ItemStack cloneItemStackHitCall(final IForgeBlock self, final BlockState state, final HitResult hit,
            final LevelReader level, final BlockPos pos, final Player player) {
        return state.getCloneItemStack(level, pos, false);
    }

    public static boolean addHitEffects(final IClientBlockExtensions self, final BlockState state, final Level level,
            final Direction direction, final ParticleEngine engine, final MethodHandle old) {
        final HitResult hit = new BlockHitResult(Vec3.ZERO, direction, BlockPos.ZERO, false);
        return (Boolean) call(() -> old.invoke(self, state, level, hit, engine));
    }

    public static void modifyFogRenderBridge(final IClientFluidTypeExtensions self, final Camera camera,
            final FogType type, final float renderDistance, final FogData data, final Vector4f color,
            final MethodHandle old) {
        call(() -> {
            old.invoke(self, camera, FogRenderer.FogMode.WORLD, renderDistance, partialTick(),
                    data.renderDistanceStart, data.renderDistanceEnd, LegacyFogShape.SPHERE);
            return null;
        });
    }

    public static void superModifyFogRender(final IClientFluidTypeExtensions self, final Camera camera,
            final FogRenderer.FogMode mode, final float renderDistance, final float partialTick,
            final float nearPlane, final float farPlane, final LegacyFogShape shape) {
    }

    public static ParticleRenderType getGroup(final Particle self, final MethodHandle old) {
        final LegacyParticleRenderType type = (LegacyParticleRenderType) call(() -> old.invoke(self));
        if (type == LegacyParticleRenderType.NO_RENDER) {
            return ParticleRenderType.NO_RENDER;
        }
        return ParticleRenderType.SINGLE_QUADS;
    }

    public static boolean canDestroyBlockBridge(final Item self, final ItemStack stack, final BlockState state,
            final Level level, final BlockPos pos, final LivingEntity entity, final MethodHandle old) {
        if (entity instanceof Player player) {
            return (Boolean) call(() -> old.invoke(self, state, level, pos, player));
        }
        return (Boolean) call(() -> BASE_CAN_DESTROY_BLOCK.get(self.getClass()).invoke(self, stack, state, level, pos, entity));
    }

    public static boolean superCanAttackBlock(final Item self, final BlockState state, final Level level,
            final BlockPos pos, final Player player) {
        return (Boolean) call(() -> BASE_CAN_DESTROY_BLOCK.get(self.getClass()).invoke(self, player.getMainHandItem(), state,
                level, pos, (LivingEntity) player));
    }

    public static boolean canAttackBlockCall(final Item self, final BlockState state, final Level level,
            final BlockPos pos, final Player player) {
        return self.canDestroyBlock(self.getDefaultInstance(), state, level, pos, player);
    }

    public static Monster monster(final Enderman enderman) {
        return enderman;
    }

    public static Enderman enderman(final Monster monster) {
        return monster instanceof Enderman enderman ? enderman : null;
    }

    public static HolderLookup.Provider currentProvider() {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess();
        }
        try {
            return LegacyClient.registryAccess();
        } catch (final LinkageError e) {
            return RegistryAccess.EMPTY;
        }
    }

    public static LevelReader levelReaderFromTint(final BlockAndTintGetter getter) {
        return getter instanceof LevelReader reader ? reader : null;
    }

    public static BlockAndTintGetter tintFromLevelReader(final LevelReader reader) {
        return reader instanceof BlockAndTintGetter getter ? getter : null;
    }

    public static void onVaporizeBridge(final FluidType self, final LivingEntity entity, final Level level,
            final BlockPos pos, final FluidStack stack, final MethodHandle old) {
        final Player player = entity instanceof Player p ? p : null;
        call(() -> {
            old.invoke(self, player, level, pos, stack);
            return null;
        });
    }

    public static SoundEvent getSoundBridge(final FluidType self, final LivingEntity entity, final BlockGetter level,
            final BlockPos pos, final SoundAction action, final MethodHandle old) {
        final Player player = entity instanceof Player p ? p : null;
        return (SoundEvent) call(() -> old.invoke(self, player, level, pos, action));
    }

    public static void playSoundBridge(final Level self, final Entity entity, final double x, final double y,
            final double z, final SoundEvent sound, final SoundSource source, final float volume, final float pitch,
            final MethodHandle old) {
        final Player player = entity instanceof Player p ? p : null;
        call(() -> {
            old.invoke(self, player, x, y, z, sound, source, volume, pitch);
            return null;
        });
    }

    public static void playSoundAtEntityBridge(final Level self, final Entity entity, final Entity sourceEntity,
            final SoundEvent sound, final SoundSource source, final float volume, final float pitch,
            final MethodHandle old) {
        final Player player = entity instanceof Player p ? p : null;
        call(() -> {
            old.invoke(self, player, sourceEntity, sound, source, volume, pitch);
            return null;
        });
    }

    public static void superPlaySound(final Level self, final Player player, final double x, final double y,
            final double z, final SoundEvent sound, final SoundSource source, final float volume, final float pitch) {
        call(() -> {
            BASE_PLAY_SOUND.get(self.getClass()).invoke(self, player, x, y, z, sound, source, volume, pitch);
            return null;
        });
    }

    public static void superPlaySoundAtEntity(final Level self, final Player player, final Entity sourceEntity,
            final SoundEvent sound, final SoundSource source, final float volume, final float pitch) {
        call(() -> {
            BASE_PLAY_SOUND_AT_ENTITY.get(self.getClass()).invoke(self, player, sourceEntity, sound, source, volume, pitch);
            return null;
        });
    }

    public static void playSoundCall(final Level self, final Player player, final double x, final double y,
            final double z, final SoundEvent sound, final SoundSource source, final float volume, final float pitch) {
        self.playSound(player, x, y, z, sound, source, volume, pitch);
    }

    public static void playSoundAtEntityCall(final Level self, final Player player, final Entity sourceEntity,
            final SoundEvent sound, final SoundSource source, final float volume, final float pitch) {
        self.playSound(player, sourceEntity, sound, source, volume, pitch);
    }

    public static ItemStack shapedAssemble(final ShapedRecipe self, final CraftingInput input, final MethodHandle old) {
        return (ItemStack) call(() -> old.invoke(self, input, currentProvider()));
    }

    public static ItemStack shapelessAssemble(final ShapelessRecipe self, final CraftingInput input, final MethodHandle old) {
        return (ItemStack) call(() -> old.invoke(self, input, currentProvider()));
    }

    private static MethodHandle gameSpecial(final Class<?> self, final String name, final MethodType type) {
        final Class<?> caller = translatedCaller(self);
        final Class<?> gameSuper = caller.getSuperclass();
        try {
            return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(gameSuper, name, type, caller);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            throw new IllegalStateException("Can't reach the 26.3 base " + gameSuper.getName() + "." + name + type, e);
        }
    }

    private static Class<?> translatedCaller(final Class<?> self) {
        Class<?> current = self;
        while (current.getSuperclass() != null && !isGameClass(current.getSuperclass())) {
            current = current.getSuperclass();
        }
        if (current.getSuperclass() == null) {
            throw new IllegalStateException(self.getName() + " has no game superclass");
        }
        return current;
    }

    private static boolean isGameClass(final Class<?> type) {
        final String name = type.getName();
        return name.startsWith("net.minecraft.") || name.startsWith("net.minecraftforge.") || name.startsWith("com.mojang.");
    }

    private static final ClassValue<MethodHandle> BASE_EXTRACT_BACKGROUND = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "extractBackground",
                    MethodType.methodType(void.class, GuiGraphicsExtractor.class, int.class, int.class, float.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_EXTRACT_BLURRED_BACKGROUND = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "extractBlurredBackground", MethodType.methodType(void.class, GuiGraphicsExtractor.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_ANALOG_OUTPUT = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "getAnalogOutputSignal",
                    MethodType.methodType(int.class, BlockState.class, Level.class, BlockPos.class, Direction.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_PROPAGATES_SKYLIGHT = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "propagatesSkylightDown", MethodType.methodType(boolean.class, BlockState.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_OCCLUSION_SHAPE = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "getOcclusionShape", MethodType.methodType(VoxelShape.class, BlockState.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_LIGHT_DAMPENING = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "getLightDampening", MethodType.methodType(int.class, BlockState.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_ON_EXPLOSION_HIT = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "onExplosionHit", MethodType.methodType(void.class, BlockState.class,
                    net.minecraft.server.level.ServerLevel.class, BlockPos.class, net.minecraft.world.level.Explosion.class,
                    BiConsumer.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_WAS_EXPLODED = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "wasExploded", MethodType.methodType(void.class,
                    net.minecraft.server.level.ServerLevel.class, BlockPos.class, net.minecraft.world.level.Explosion.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_CLONE_ITEM_STACK = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "getCloneItemStack",
                    MethodType.methodType(ItemStack.class, LevelReader.class, BlockPos.class, BlockState.class, boolean.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_CAN_DESTROY_BLOCK = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "canDestroyBlock", MethodType.methodType(boolean.class, ItemStack.class, BlockState.class,
                    Level.class, BlockPos.class, LivingEntity.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_PLAY_SOUND = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "playSound", MethodType.methodType(void.class, Entity.class, double.class, double.class,
                    double.class, SoundEvent.class, SoundSource.class, float.class, float.class));
        }
    };

    private static final ClassValue<MethodHandle> BASE_PLAY_SOUND_AT_ENTITY = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> type) {
            return gameSpecial(type, "playSound", MethodType.methodType(void.class, Entity.class, Entity.class,
                    SoundEvent.class, SoundSource.class, float.class, float.class));
        }
    };

    private static Object call(final LegacyCall call) {
        try {
            return call.call();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    private interface LegacyCall {
        Object call() throws Throwable;
    }
}
