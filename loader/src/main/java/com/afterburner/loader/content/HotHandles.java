package com.afterburner.loader.content;

import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.api.content.EffectSpec;
import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.api.content.HotAdvancement;
import com.afterburner.loader.api.content.HotBlock;
import com.afterburner.loader.api.content.HotEffect;
import com.afterburner.loader.api.content.HotEnchantment;
import com.afterburner.loader.api.content.HotFluid;
import com.afterburner.loader.api.content.HotItem;
import com.afterburner.loader.api.content.ItemSpec;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

final class HotHandles {
    private HotHandles() {}

    static <T> T copy(final T spec, final Class<T> type) {
        return ContentManager.SPEC_GSON.fromJson(ContentManager.SPEC_GSON.toJson(spec), type);
    }

    static final class BlockHandle implements HotBlock {
        private final Identifier id;
        private final BlockKind kind;

        BlockHandle(final Identifier id, final BlockKind kind) {
            this.id = id;
            this.kind = kind;
        }

        private @Nullable BlockSlot slot() {
            final BlockSlot slot = ContentManager.get().blockSlot(id);
            return slot != null && id.equals(slot.hotId()) ? slot : null;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public Identifier slotId() {
            final BlockSlot slot = slot();
            return slot != null ? slot.id() : id;
        }

        @Override
        public BlockKind kind() {
            return kind;
        }

        @Override
        public Block block() {
            final BlockSlot slot = slot();
            return slot != null ? slot.block() : Blocks.AIR;
        }

        @Override
        public @Nullable Item item() {
            final BlockSlot slot = slot();
            return slot != null && slot.spec().hasItem ? slot.item().item() : null;
        }

        @Override
        public BlockState defaultState() {
            return block().defaultBlockState();
        }

        @Override
        public ItemStack stack(final int count) {
            final Item item = item();
            return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
        }

        @Override
        public BlockSpec spec() {
            final BlockSlot slot = slot();
            return slot != null ? copy(slot.spec(), BlockSpec.class) : new BlockSpec();
        }

        @Override
        public boolean isBound() {
            return slot() != null;
        }

        @Override
        public String toString() {
            return "HotBlock[" + id + "]";
        }
    }

    static final class ItemHandle implements HotItem {
        private final Identifier id;

        ItemHandle(final Identifier id) {
            this.id = id;
        }

        private @Nullable ItemSlot slot() {
            final ItemSlot slot = ContentManager.get().itemSlot(id);
            return slot != null && id.equals(slot.hotId()) ? slot : null;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public Identifier slotId() {
            final ItemSlot slot = slot();
            return slot != null ? slot.id() : id;
        }

        @Override
        public Item item() {
            final ItemSlot slot = slot();
            return slot != null ? slot.item() : net.minecraft.world.item.Items.AIR;
        }

        @Override
        public ItemStack stack(final int count) {
            final ItemSlot slot = slot();
            return slot != null ? new ItemStack(slot.item(), count) : ItemStack.EMPTY;
        }

        @Override
        public ItemSpec spec() {
            final ItemSlot slot = slot();
            return slot != null ? copy(slot.spec(), ItemSpec.class) : new ItemSpec();
        }

        @Override
        public boolean isBound() {
            return slot() != null;
        }

        @Override
        public String toString() {
            return "HotItem[" + id + "]";
        }
    }

    static final class FluidHandle implements HotFluid {
        private final Identifier id;

        FluidHandle(final Identifier id) {
            this.id = id;
        }

        private @Nullable FluidSlot slot() {
            final FluidSlot slot = ContentManager.get().fluidSlot(id);
            return slot != null && id.equals(slot.hotId()) ? slot : null;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public Identifier slotId() {
            final FluidSlot slot = slot();
            return slot != null ? slot.id() : id;
        }

        @Override
        public FlowingFluid source() {
            final FluidSlot slot = slot();
            return slot != null ? slot.source() : Fluids.WATER;
        }

        @Override
        public FlowingFluid flowing() {
            final FluidSlot slot = slot();
            return slot != null ? slot.flowing() : Fluids.FLOWING_WATER;
        }

        @Override
        public Block block() {
            final FluidSlot slot = slot();
            return slot != null ? slot.block() : Blocks.AIR;
        }

        @Override
        public BlockState sourceBlockState() {
            final FluidSlot slot = slot();
            return slot != null ? slot.source().defaultFluidState().createLegacyBlock() : Blocks.AIR.defaultBlockState();
        }

        @Override
        public @Nullable Item bucket() {
            final FluidSlot slot = slot();
            return slot != null && slot.spec().hasBucket ? slot.bucket().item() : null;
        }

        @Override
        public FluidSpec spec() {
            final FluidSlot slot = slot();
            return slot != null ? copy(slot.spec(), FluidSpec.class) : new FluidSpec();
        }

        @Override
        public boolean isBound() {
            return slot() != null;
        }

        @Override
        public String toString() {
            return "HotFluid[" + id + "]";
        }
    }

    static final class EffectHandle implements HotEffect {
        private final Identifier id;

        EffectHandle(final Identifier id) {
            this.id = id;
        }

        private @Nullable EffectSlot slot() {
            final EffectSlot slot = ContentManager.get().effectSlot(id);
            return slot != null && id.equals(slot.hotId()) ? slot : null;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public Identifier slotId() {
            final EffectSlot slot = slot();
            return slot != null ? slot.id() : id;
        }

        @Override
        public Holder<MobEffect> holder() {
            final EffectSlot slot = slot();
            if (slot == null) {
                throw new IllegalStateException("Hot effect " + id + " is not loaded");
            }
            return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(slot.effect());
        }

        @Override
        public MobEffectInstance instance(final int durationTicks, final int amplifier) {
            return new MobEffectInstance(holder(), durationTicks, amplifier);
        }

        @Override
        public boolean apply(final LivingEntity entity, final int durationTicks, final int amplifier) {
            if (slot() == null) {
                return false;
            }
            return entity.addEffect(instance(durationTicks, amplifier));
        }

        @Override
        public EffectSpec spec() {
            final EffectSlot slot = slot();
            return slot != null ? copy(slot.spec(), EffectSpec.class) : new EffectSpec();
        }

        @Override
        public boolean isBound() {
            return slot() != null;
        }

        @Override
        public String toString() {
            return "HotEffect[" + id + "]";
        }
    }

    static final class EnchantmentHandle implements HotEnchantment {
        private final Identifier id;

        EnchantmentHandle(final Identifier id) {
            this.id = id;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public Optional<Holder<Enchantment>> holder() {
            final HolderLookup.Provider provider = ContentManager.get().provider();
            if (provider == null) {
                return Optional.empty();
            }
            return provider.lookup(Registries.ENCHANTMENT)
                    .flatMap(lookup -> lookup.get(ResourceKey.create(Registries.ENCHANTMENT, id)))
                    .map(reference -> reference);
        }

        @Override
        public int level(final ItemStack stack) {
            return holder().map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack)).orElse(0);
        }

        @Override
        public int level(final LivingEntity entity) {
            final Optional<Holder<Enchantment>> holder = holder();
            if (holder.isEmpty()) {
                return 0;
            }
            int best = 0;
            for (final EquipmentSlot slot : EquipmentSlot.values()) {
                best = Math.max(best, EnchantmentHelper.getItemEnchantmentLevel(holder.get(), entity.getItemBySlot(slot)));
            }
            return best;
        }

        @Override
        public boolean enchant(final ItemStack stack, final int level) {
            final Optional<Holder<Enchantment>> holder = holder();
            if (holder.isEmpty() || stack.isEmpty()) {
                return false;
            }
            stack.enchant(holder.get(), Math.max(1, level));
            return true;
        }

        @Override
        public String toString() {
            return "HotEnchantment[" + id + "]";
        }
    }

    static final class AdvancementHandle implements HotAdvancement {
        private final Identifier id;

        AdvancementHandle(final Identifier id) {
            this.id = id;
        }

        private static @Nullable MinecraftServer server(final ServerPlayer player) {
            return player.level().getServer();
        }

        private @Nullable AdvancementHolder holder(final ServerPlayer player) {
            final MinecraftServer server = server(player);
            return server == null ? null : server.getAdvancements().get(id);
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public boolean grant(final ServerPlayer player) {
            final AdvancementHolder holder = holder(player);
            if (holder == null) {
                return false;
            }
            final AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
            for (final String criterion : progress.getRemainingCriteria()) {
                player.getAdvancements().award(holder, criterion);
            }
            return true;
        }

        @Override
        public boolean revoke(final ServerPlayer player) {
            final AdvancementHolder holder = holder(player);
            if (holder == null) {
                return false;
            }
            final AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
            for (final String criterion : progress.getCompletedCriteria()) {
                player.getAdvancements().revoke(holder, criterion);
            }
            return true;
        }

        @Override
        public boolean isDone(final ServerPlayer player) {
            final AdvancementHolder holder = holder(player);
            return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
        }

        @Override
        public String toString() {
            return "HotAdvancement[" + id + "]";
        }
    }
}
