package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class LegacyEntityHooks {
    private static final Map<Entity, Float> WALK_DIST_O = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Entity, Boolean> NO_CULLING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<LivingEntity, InteractionHand> SWING_ARM = Collections.synchronizedMap(new WeakHashMap<>());

    private static final MethodHandle SET_DIRECTION_RAW = virtual(HangingEntity.class, "setDirectionRaw",
            MethodType.methodType(void.class, Direction.class));
    private static final MethodHandle SWING_STATE = getter(LivingEntity.class, "swingState",
            MethodType.methodType(LivingEntity.SwingState.class));
    private static final MethodHandle SWING_TICKS = getter(LivingEntity.SwingState.class, "ticks",
            MethodType.methodType(int.class));
    private static final MethodHandle SWING_TICK = virtual(LivingEntity.SwingState.class, "tick",
            MethodType.methodType(void.class));
    private static final MethodHandle ON_INSIDE_BLOCK = virtual(Entity.class, "onInsideBlock",
            MethodType.methodType(void.class, BlockState.class));
    private static final MethodHandle BASE_EXPERIENCE = virtual(LivingEntity.class, "getBaseExperienceReward",
            MethodType.methodType(int.class, ServerLevel.class));
    private static final MethodHandle ACTUALLY_HURT = virtual(LivingEntity.class, "actuallyHurt",
            MethodType.methodType(void.class, ServerLevel.class,
                    net.minecraft.world.damagesource.DamageSource.class, float.class));
    private static final MethodHandle DROP_EQUIPMENT = virtual(LivingEntity.class, "dropEquipment",
            MethodType.methodType(void.class, ServerLevel.class));
    private static final MethodHandle TICK_HEAD_TURN = virtual(LivingEntity.class, "tickHeadTurn",
            MethodType.methodType(void.class, float.class));
    private static final MethodHandle CUSTOM_SERVER_AI_STEP = virtual(Mob.class, "customServerAiStep",
            MethodType.methodType(void.class, ServerLevel.class));

    private LegacyEntityHooks() {
    }

    public static float walkDistO(final Entity self) {
        final Float stored = WALK_DIST_O.get(self);
        return stored != null ? stored : self.moveDist;
    }

    public static void setWalkDistO(final Entity self, final float value) {
        WALK_DIST_O.put(self, value);
    }

    public static void setNoCulling(final Entity self, final boolean value) {
        NO_CULLING.put(self, value);
    }

    public static boolean wasOnFire(final Entity self) {
        return self.isOnFire();
    }

    public static Direction hangingDirection(final HangingEntity self) {
        return self.getDirection();
    }

    public static void setHangingDirection(final HangingEntity self, final Direction direction) {
        call(() -> {
            SET_DIRECTION_RAW.invoke(self, direction);
            return null;
        });
    }

    public static Predicate<Entity> hangingEntityPredicate() {
        return entity -> entity instanceof HangingEntity;
    }

    public static boolean isSwinging(final LivingEntity self) {
        return self.isSwinging();
    }

    public static void setSwinging(final LivingEntity self, final boolean value) {
        if (value && !self.isSwinging()) {
            self.swing(SWING_ARM.getOrDefault(self, InteractionHand.MAIN_HAND), SwingAnimation.DEFAULT, true);
        }
    }

    public static float attackAnim(final LivingEntity self) {
        return self.getSwingAnimation(1.0F);
    }

    public static float oAttackAnim(final LivingEntity self) {
        return self.getSwingAnimation(0.0F);
    }

    public static int swingTime(final LivingEntity self) {
        if (!self.isSwinging()) {
            return 0;
        }
        return (Integer) call(() -> SWING_TICKS.invoke(SWING_STATE.invoke(self)));
    }

    public static InteractionHand swingingArm(final LivingEntity self) {
        final LivingEntity.SwingDescription swing = self.getCurrentSwing();
        if (swing != null) {
            return swing.hand();
        }
        return SWING_ARM.getOrDefault(self, InteractionHand.MAIN_HAND);
    }

    public static void setSwingingArm(final LivingEntity self, final InteractionHand hand) {
        SWING_ARM.put(self, hand);
    }

    public static void setSwingTime(final LivingEntity self, final int value) {
    }

    public static void updateSwingTime(final LivingEntity self) {
        call(() -> {
            SWING_TICK.invoke(SWING_STATE.invoke(self));
            return null;
        });
    }

    public static void superUpdateSwingTime(final LivingEntity self) {
        updateSwingTime(self);
    }

    public static Player lastHurtByPlayer(final LivingEntity self) {
        return self.getLastHurtByPlayer();
    }

    public static void setLastHurtByPlayerField(final LivingEntity self, final Player player) {
        self.setLastHurtByPlayer(player, LivingEntity.PLAYER_HURT_EXPERIENCE_TIME);
    }

    public static int lastHurtByPlayerTime(final LivingEntity self) {
        return self.getLastHurtByPlayerMemoryTime();
    }

    public static void setLastHurtByPlayerTime(final LivingEntity self, final int time) {
        self.setLastHurtByPlayer(self.getLastHurtByPlayer(), Math.max(0, time));
    }

    public static void setLastHurtByPlayer(final LivingEntity self, final Player player) {
        self.setLastHurtByPlayer(player, LivingEntity.PLAYER_HURT_EXPERIENCE_TIME);
    }

    public static boolean canBeCollidedWith(final Entity self, final Entity other, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self));
    }

    public static boolean superCanBeCollidedWith(final Entity self) {
        return (Boolean) invokeBase(self, "canBeCollidedWith", MethodType.methodType(boolean.class, Entity.class), self);
    }

    public static boolean canBeCollidedWithCall(final Entity self) {
        return self.canBeCollidedWith(self);
    }

    public static InteractionResult interact(final Entity self, final Player player, final InteractionHand hand,
            final Vec3 hit, final MethodHandle old) {
        return (InteractionResult) call(() -> old.invoke(self, player, hand));
    }

    public static InteractionResult superInteract(final Entity self, final Player player, final InteractionHand hand) {
        return (InteractionResult) invokeBase(self, "interact",
                MethodType.methodType(InteractionResult.class, Player.class, InteractionHand.class, Vec3.class),
                player, hand, Vec3.ZERO);
    }

    public static InteractionResult interactCall(final Entity self, final Player player, final InteractionHand hand) {
        return self.interact(player, hand, Vec3.ZERO);
    }

    public static InteractionResult interactAt(final Entity self, final Player player, final InteractionHand hand,
            final Vec3 hit, final MethodHandle old) {
        return (InteractionResult) call(() -> old.invoke(self, player, hit, hand));
    }

    public static InteractionResult superInteractAt(final Entity self, final Player player, final Vec3 hit,
            final InteractionHand hand) {
        return InteractionResult.PASS;
    }

    public static InteractionResult interactAtCall(final Entity self, final Player player, final Vec3 hit,
            final InteractionHand hand) {
        return self.interact(player, hand, hit);
    }

    public static InteractionResult interactOn(final Player self, final Entity target, final InteractionHand hand) {
        return self.interactOn(target, hand, target.position());
    }

    public static void kill(final Entity self, final ServerLevel level, final MethodHandle old) {
        call(() -> {
            old.invoke(self);
            return null;
        });
    }

    public static void superKill(final Entity self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            invokeBase(self, "kill", MethodType.methodType(void.class, ServerLevel.class), level);
            return null;
        });
    }

    public static boolean isInvulnerableTo(final LivingEntity self, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, source));
    }

    public static boolean superIsInvulnerableTo(final Entity self,
            final net.minecraft.world.damagesource.DamageSource source) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return (Boolean) invokeBase(self, "isInvulnerableTo",
                MethodType.methodType(boolean.class, ServerLevel.class, net.minecraft.world.damagesource.DamageSource.class),
                level, source);
    }

    public static void lerpMotion(final Entity self, final Vec3 movement, final MethodHandle old) {
        call(() -> {
            old.invoke(self, movement.x, movement.y, movement.z);
            return null;
        });
    }

    public static void superLerpMotion(final Entity self, final double x, final double y, final double z) {
        call(() -> {
            invokeBase(self, "lerpMotion", MethodType.methodType(void.class, Vec3.class), new Vec3(x, y, z));
            return null;
        });
    }

    public static void lerpMotionCall(final Entity self, final double x, final double y, final double z) {
        self.lerpMotion(new Vec3(x, y, z));
    }

    public static boolean canChangeDimensions(final Entity self, final Level from, final Level to) {
        return true;
    }

    public static boolean doHurtTarget(final LivingEntity self, final ServerLevel level, final Entity target,
            final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, target));
    }

    public static boolean superDoHurtTarget(final LivingEntity self, final Entity target) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return (Boolean) invokeBase(self, "doHurtTarget",
                MethodType.methodType(boolean.class, ServerLevel.class, Entity.class), level, target);
    }

    public static boolean doHurtTargetCall(final LivingEntity self, final Entity target) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return self.doHurtTarget(level, target);
    }

    public static int baseExperienceReward(final LivingEntity self, final ServerLevel level, final MethodHandle old) {
        return (Integer) call(() -> old.invoke(self));
    }

    public static int superBaseExperienceReward(final LivingEntity self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return (Integer) invokeBase(self, "getBaseExperienceReward",
                MethodType.methodType(int.class, ServerLevel.class), level);
    }

    public static int baseExperienceRewardCall(final LivingEntity self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return (Integer) call(() -> BASE_EXPERIENCE.invoke(self, level));
    }

    public static void actuallyHurt(final LivingEntity self, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount, final MethodHandle old) {
        call(() -> {
            old.invoke(self, source, amount);
            return null;
        });
    }

    public static void superActuallyHurt(final LivingEntity self,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            invokeBase(self, "actuallyHurt",
                    MethodType.methodType(void.class, ServerLevel.class,
                            net.minecraft.world.damagesource.DamageSource.class, float.class),
                    level, source, amount);
            return null;
        });
    }

    public static void actuallyHurtCall(final LivingEntity self,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            ACTUALLY_HURT.invoke(self, level, source, amount);
            return null;
        });
    }

    public static void dropEquipment(final LivingEntity self, final ServerLevel level, final MethodHandle old) {
        call(() -> {
            old.invoke(self);
            return null;
        });
    }

    public static void superDropEquipment(final LivingEntity self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            invokeBase(self, "dropEquipment", MethodType.methodType(void.class, ServerLevel.class), level);
            return null;
        });
    }

    public static void dropEquipmentCall(final LivingEntity self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            DROP_EQUIPMENT.invoke(self, level);
            return null;
        });
    }

    public static void tickHeadTurn(final LivingEntity self, final float headRot, final MethodHandle old) {
        call(() -> {
            old.invoke(self, headRot, headRot);
            return null;
        });
    }

    public static float superTickHeadTurn(final LivingEntity self, final float headRot, final float unused) {
        call(() -> {
            invokeBase(self, "tickHeadTurn", MethodType.methodType(void.class, float.class), headRot);
            return null;
        });
        return headTurnResult(self, unused);
    }

    public static float tickHeadTurnCall(final LivingEntity self, final float headRot, final float unused) {
        call(() -> {
            TICK_HEAD_TURN.invoke(self, headRot);
            return null;
        });
        return headTurnResult(self, unused);
    }

    private static float headTurnResult(final LivingEntity self, final float animStep) {
        final float diff = net.minecraft.util.Mth.wrapDegrees(self.getYRot() - self.yBodyRot);
        return diff < -90.0F || diff >= 90.0F ? -animStep : animStep;
    }

    public static void knockback(final LivingEntity self, final double strength, final double x, final double z,
            final net.minecraft.world.damagesource.DamageSource source, final float amount, final MethodHandle old) {
        call(() -> {
            old.invoke(self, strength, x, z);
            return null;
        });
    }

    public static void superKnockback(final LivingEntity self, final double strength, final double x, final double z) {
        call(() -> {
            invokeBase(self, "knockback", MethodType.methodType(void.class, double.class, double.class, double.class,
                    net.minecraft.world.damagesource.DamageSource.class, float.class), strength, x, z, null, 0.0F);
            return null;
        });
    }

    public static void customServerAiStep(final Mob self, final ServerLevel level, final MethodHandle old) {
        call(() -> {
            old.invoke(self);
            return null;
        });
    }

    public static void superCustomServerAiStep(final Mob self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            invokeBase(self, "customServerAiStep", MethodType.methodType(void.class, ServerLevel.class), level);
            return null;
        });
    }

    public static void customServerAiStepCall(final Mob self) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        call(() -> {
            CUSTOM_SERVER_AI_STEP.invoke(self, level);
            return null;
        });
    }

    public static boolean wantsToPickUp(final Mob self, final ServerLevel level, final ItemStack stack,
            final MethodHandle old) {
        return (Boolean) call(() -> old.invoke(self, stack));
    }

    public static boolean superWantsToPickUp(final Mob self, final ItemStack stack) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return (Boolean) invokeBase(self, "wantsToPickUp",
                MethodType.methodType(boolean.class, ServerLevel.class, ItemStack.class), level, stack);
    }

    public static boolean wantsToPickUpCall(final Mob self, final ItemStack stack) {
        final ServerLevel level = self.level() instanceof ServerLevel server ? server : null;
        return self.wantsToPickUp(level, stack);
    }

    public static ServerLevel serverLevel(final Level level) {
        return level instanceof ServerLevel server ? server : null;
    }

    public static Level levelOf(final ServerLevel level) {
        return level;
    }

    static ServerLevel serverLevel(final Entity entity) {
        return entity.level() instanceof ServerLevel server ? server : null;
    }

    static Object call(final LegacyCall callback) {
        try {
            return callback.call();
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    static Object invokeBase(final Object self, final String name, final MethodType type, final Object... args) {
        final Class<?> caller = translatedCaller(self.getClass());
        final MethodHandle handle = BASES.get(caller).computeIfAbsent(name + type, key -> findBase(caller, name, type));
        if (handle == null) {
            throw new IllegalStateException("no 26.3 base " + name + type + " for " + caller.getName());
        }
        return call(() -> handle.invokeWithArguments(argsWithReceiver(handle, self, args)));
    }

    private static List<Object> argsWithReceiver(final MethodHandle handle, final Object self, final Object[] args) {
        final List<Object> all = new ArrayList<>(args.length + 1);
        all.add(self);
        Collections.addAll(all, args);
        return all;
    }

    private static final ClassValue<Map<String, MethodHandle>> BASES = new ClassValue<>() {
        @Override
        protected Map<String, MethodHandle> computeValue(final Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    private static MethodHandle findBase(final Class<?> caller, final String name, final MethodType type) {
        for (Class<?> base = caller.getSuperclass(); base != null; base = base.getSuperclass()) {
            if (declares(base, name, type)) {
                return special(caller, base, name, type);
            }
        }
        for (final Class<?> itf : interfaces(caller)) {
            if (declares(itf, name, type)) {
                return special(caller, itf, name, type);
            }
        }
        return null;
    }

    private static MethodHandle special(final Class<?> caller, final Class<?> base, final String name,
            final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(caller, MethodHandles.lookup()).findSpecial(base, name, type, caller);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    private static List<Class<?>> interfaces(final Class<?> type) {
        final List<Class<?>> found = new ArrayList<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            collectInterfaces(current, found);
        }
        return found;
    }

    private static void collectInterfaces(final Class<?> type, final List<Class<?>> found) {
        for (final Class<?> itf : type.getInterfaces()) {
            if (!found.contains(itf)) {
                found.add(itf);
                collectInterfaces(itf, found);
            }
        }
    }

    private static boolean declares(final Class<?> owner, final String name, final MethodType type) {
        try {
            owner.getDeclaredMethod(name, type.parameterArray());
            return true;
        } catch (final NoSuchMethodException e) {
            return false;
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

    static MethodHandle virtual(final Class<?> owner, final String name, final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVirtual(owner, name, type);
        } catch (final IllegalAccessException | NoSuchMethodException e) {
            return null;
        }
    }

    private static MethodHandle getter(final Class<?> owner, final String name, final MethodType type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findGetter(owner, name, type.returnType());
        } catch (final IllegalAccessException | NoSuchFieldException e) {
            return null;
        }
    }

    interface LegacyCall {
        Object call() throws Throwable;
    }
}
