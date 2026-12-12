package com.afterburner.loader.legacy.runtime;

import com.mojang.math.Transformation;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Util;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootTable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class LegacyMiscHooks3 {
    private LegacyMiscHooks3() {
    }

    public static void kill(final Entity self) {
        if (self.level() instanceof ServerLevel server) {
            self.kill(server);
        } else if (!(self instanceof LivingEntity)) {
            self.remove(Entity.RemovalReason.KILLED);
        }
    }

    public static ItemEntity spawnAtLocation(final Entity self, final ItemStack stack, final float offsetY) {
        return self.level() instanceof ServerLevel server ? self.spawnAtLocation(server, stack, offsetY) : null;
    }

    public static ItemEntity spawnAtLocation(final Entity self, final ItemStack stack) {
        return spawnAtLocation(self, stack, 0.0F);
    }

    public static ItemEntity spawnAtLocation(final Entity self, final ItemLike item) {
        return spawnAtLocation(self, new ItemStack(item), 0.0F);
    }

    public static ItemEntity spawnAtLocation(final Entity self, final ItemLike item, final int offsetY) {
        return spawnAtLocation(self, new ItemStack(item), offsetY);
    }

    public static boolean isInvulnerableTo(final Entity self, final DamageSource source) {
        if (self instanceof LivingEntity living && self.level() instanceof ServerLevel server) {
            return living.isInvulnerableTo(server, source);
        }
        final boolean base = self.isRemoved()
                || self.isInvulnerable() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.isCreativePlayer()
                || source.is(DamageTypeTags.IS_FIRE) && self.fireImmune()
                || source.is(DamageTypeTags.IS_FALL) && self.typeHolder().is(EntityTypeTags.FALL_DAMAGE_IMMUNE);
        return LegacyLoaderHooks3.entityInvulnerableTo(self, source, base);
    }

    public static boolean isControlledByLocalInstance(final Entity self) {
        return self.isLocalInstanceAuthoritative();
    }

    public static void sendDebugPackets(final Mob self) {
    }

    public static void setOwnerUUID(final TamableAnimal self, final UUID owner) {
        self.setOwnerReference(owner == null ? null : EntityReference.of(owner));
    }

    public static boolean tryLoadLootTable(final RandomizableContainer self, final CompoundTag tag) {
        final Identifier id = tag.getString("LootTable").map(Identifier::tryParse).orElse(null);
        if (id == null) {
            return false;
        }
        self.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        self.setLootTableSeed(tag.getLongOr("LootTableSeed", 0L));
        return true;
    }

    public static boolean trySaveLootTable(final RandomizableContainer self, final CompoundTag tag) {
        final ResourceKey<LootTable> table = self.getLootTable();
        if (table == null) {
            return false;
        }
        tag.putString("LootTable", table.identifier().toString());
        final long seed = self.getLootTableSeed();
        if (seed != 0L) {
            tag.putLong("LootTableSeed", seed);
        }
        return true;
    }

    public static double simplexValue(final net.minecraft.world.level.levelgen.synth.SimplexNoise self, final double x,
            final double y) {
        return self.get(x, y);
    }

    public static double simplexValue(final net.minecraft.world.level.levelgen.synth.SimplexNoise self, final double x,
            final double y, final double z) {
        return self.get(x, y, z);
    }

    public static boolean ruleTest(final net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest self,
            final net.minecraft.world.level.block.state.BlockState state, final net.minecraft.util.RandomSource random) {
        return self.test(state, net.minecraft.core.BlockPos.ZERO, random);
    }

    public static boolean ruleTestBridge(final net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest self,
            final net.minecraft.world.level.block.state.BlockState state, final net.minecraft.core.BlockPos pos,
            final net.minecraft.util.RandomSource random, final java.lang.invoke.MethodHandle old) {
        try {
            return (boolean) old.invoke(self, state, random);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static ExecutorService backgroundExecutor() {
        return Util.backgroundExecutor().service();
    }

    public static Matrix4f getMatrix(final Transformation self) {
        final Matrix4fc matrix = self.getMatrix();
        return matrix instanceof Matrix4f mutable ? mutable : new Matrix4f(matrix);
    }

    public static java.util.UUID angerTarget(final net.minecraft.world.entity.NeutralMob self) {
        final net.minecraft.world.entity.EntityReference<?> target = self.getPersistentAngerTarget();
        return target == null ? null : target.getUUID();
    }

    public static void setAngerTarget(final net.minecraft.world.entity.NeutralMob self, final java.util.UUID target) {
        self.setPersistentAngerTarget(target == null ? null : net.minecraft.world.entity.EntityReference.of(target));
    }

    public static boolean itemPredicateTest(final net.minecraft.advancements.predicates.ItemPredicate self, final ItemStack stack) {
        return self.test((ItemInstance) stack);
    }
}
