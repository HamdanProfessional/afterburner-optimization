package com.afterburner.loader.content;

import com.afterburner.loader.api.content.EnchantmentBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

public final class EnchantmentHooks {
    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();
    private static boolean installed;

    private EnchantmentHooks() {}

    private record Entry(String owner, Identifier id, EnchantmentBuilder.AttackHook attack,
                         EnchantmentBuilder.BreakHook breakHook, EnchantmentBuilder.TickHook tick,
                         EnchantmentBuilder.HurtHook hurt) {
        boolean any() {
            return attack != null || breakHook != null || tick != null || hurt != null;
        }
    }

    static void register(final String owner, final Identifier id, final EnchantmentBuilder builder) {
        final Entry entry = new Entry(owner, id, builder.onAttack, builder.onBlockBreak, builder.onTick, builder.onHurt);
        ENTRIES.removeIf(e -> e.id.equals(id));
        if (entry.any()) {
            ENTRIES.add(entry);
            install();
        }
    }

    static void removeOwner(final String owner) {
        ENTRIES.removeIf(e -> e.owner.equals(owner));
    }

    private static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        LivingHurtEvent.BUS.addListener(EnchantmentHooks::onHurt);
        BlockEvent.BreakEvent.BUS.addListener(EnchantmentHooks::onBreak);
        TickEvent.PlayerTickEvent.Post.BUS.addListener(EnchantmentHooks::onPlayerTick);
    }

    private static Optional<Holder<Enchantment>> holder(final Entity entity, final Identifier id) {
        final HolderLookup.Provider provider = entity.level().registryAccess();
        return provider.lookup(Registries.ENCHANTMENT)
                .flatMap(lookup -> lookup.get(ResourceKey.create(Registries.ENCHANTMENT, id)))
                .map(reference -> reference);
    }

    private static boolean onHurt(final LivingHurtEvent event) {
        if (ENTRIES.isEmpty() || !(event.getEntity().level() instanceof ServerLevel level)) {
            return false;
        }
        final LivingEntity victim = event.getEntity();
        final @Nullable Entity source = event.getSource().getEntity();
        for (final Entry entry : ENTRIES) {
            if (entry.attack != null && source instanceof LivingEntity attacker) {
                final Optional<Holder<Enchantment>> holder = holder(attacker, entry.id);
                if (holder.isPresent()) {
                    final ItemStack weapon = attacker.getMainHandItem();
                    final int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(holder.get(), weapon);
                    if (enchantLevel > 0) {
                        try {
                            entry.attack.attack(level, attacker, victim, enchantLevel, weapon, event.getAmount());
                        } catch (final Throwable t) {
                            HotCalls.report(entry.id, "onAttack", t);
                        }
                    }
                }
            }
            if (entry.hurt != null) {
                final Optional<Holder<Enchantment>> holder = holder(victim, entry.id);
                if (holder.isPresent()) {
                    for (final EquipmentSlot slot : EquipmentSlot.values()) {
                        final ItemStack stack = victim.getItemBySlot(slot);
                        final int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(holder.get(), stack);
                        if (enchantLevel > 0) {
                            try {
                                event.setAmount(entry.hurt.hurt(level, victim, event.getSource(), event.getAmount(),
                                        enchantLevel, stack));
                            } catch (final Throwable t) {
                                HotCalls.report(entry.id, "onHurt", t);
                            }
                        }
                    }
                }
            }
        }
        return event.getAmount() <= 0.0F;
    }

    private static boolean onBreak(final BlockEvent.BreakEvent event) {
        if (ENTRIES.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        final Player player = event.getPlayer();
        final ItemStack tool = player.getMainHandItem();
        for (final Entry entry : ENTRIES) {
            if (entry.breakHook == null) {
                continue;
            }
            final Optional<Holder<Enchantment>> holder = holder(player, entry.id);
            if (holder.isEmpty()) {
                continue;
            }
            final int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(holder.get(), tool);
            if (enchantLevel > 0) {
                try {
                    entry.breakHook.broken(level, player, event.getPos(), event.getState(), enchantLevel, tool);
                } catch (final Throwable t) {
                    HotCalls.report(entry.id, "onBlockBreak", t);
                }
            }
        }
        return false;
    }

    private static void onPlayerTick(final TickEvent.PlayerTickEvent.Post event) {
        final Player player = event.player();
        if (ENTRIES.isEmpty() || player.tickCount % 20 != 0 || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        for (final Entry entry : ENTRIES) {
            if (entry.tick == null) {
                continue;
            }
            final Optional<Holder<Enchantment>> holder = holder(player, entry.id);
            if (holder.isEmpty()) {
                continue;
            }
            for (final EquipmentSlot slot : EquipmentSlot.values()) {
                final ItemStack stack = player.getItemBySlot(slot);
                final int enchantLevel = EnchantmentHelper.getItemEnchantmentLevel(holder.get(), stack);
                if (enchantLevel > 0) {
                    try {
                        entry.tick.tick(level, player, enchantLevel, stack);
                    } catch (final Throwable t) {
                        HotCalls.report(entry.id, "onTick", t);
                    }
                }
            }
        }
    }
}
