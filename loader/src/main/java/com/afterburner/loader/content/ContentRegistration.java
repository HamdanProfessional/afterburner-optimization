package com.afterburner.loader.content;

import com.afterburner.loader.AfterburnerLoader;
import org.jspecify.annotations.Nullable;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.content.block.MachineBlockEntity;
import com.afterburner.loader.content.block.SlotBlock;
import com.afterburner.loader.content.effect.SlotEffect;
import com.afterburner.loader.content.fluid.SlotFluid;
import com.afterburner.loader.content.fluid.SlotFluidType;
import com.afterburner.loader.content.fluid.SlotLiquidBlock;
import com.afterburner.loader.content.item.SlotBlockItem;
import com.afterburner.loader.content.item.SlotBucketItem;
import com.afterburner.loader.content.item.SlotItem;
import com.afterburner.loader.content.loot.HotLootModifier;
import com.afterburner.loader.content.recipe.RemovedRecipe;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ContentRegistration {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, AfterburnerLoader.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, AfterburnerLoader.MODID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, AfterburnerLoader.MODID);
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, AfterburnerLoader.MODID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, AfterburnerLoader.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, AfterburnerLoader.MODID);
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, AfterburnerLoader.MODID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.RECIPE_TYPES, AfterburnerLoader.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.RECIPE_SERIALIZERS, AfterburnerLoader.MODID);

    private static final Map<BlockKind, List<BlockSlot>> BLOCK_SLOTS = new EnumMap<>(BlockKind.class);
    private static final List<BlockSlot> ALL_BLOCK_SLOTS = new ArrayList<>();
    private static final List<ItemSlot> ITEM_SLOTS = new ArrayList<>();
    private static final List<FluidSlot> FLUID_SLOTS = new ArrayList<>();
    private static final List<EffectSlot> EFFECT_SLOTS = new ArrayList<>();

    private static RegistryObject<BlockEntityType<MachineBlockEntity>> machineType;
    private static boolean registered;
    private static boolean pools;
    private static @Nullable SlotConfig registeredSizes;

    private ContentRegistration() {}

    public static synchronized @Nullable SlotConfig registeredSizes() {
        return registeredSizes;
    }

    public static synchronized boolean hasPools() {
        return pools;
    }

    public static synchronized void register(final BusGroup modBusGroup, final SlotConfig config, final boolean hotMods) {
        if (registered) {
            return;
        }
        registered = true;
        LOOT_MODIFIERS.register("hot_loot", () -> HotLootModifier.CODEC);
        RECIPE_TYPES.register("removed", () -> RemovedRecipe.TYPE);
        LOOT_MODIFIERS.register(modBusGroup);
        RECIPE_TYPES.register(modBusGroup);
        pools = hotMods || config.always();
        if (!pools) {
            registeredSizes = config.withoutPools();
            AfterburnerLoader.LOGGER.info("No hot mods in mods/ and no 1.21 mods in mods/legacy, so no content slots are registered: games without "
                    + "Afterburner Loader can join this one and the other way round (set always in {} to register them "
                    + "anyway)", SlotConfig.file());
            return;
        }
        registeredSizes = config;
        AfterburnerLoader.LOGGER.info("Registering content slot pools ({}): every game that joins needs Afterburner "
                + "Loader", hotMods ? "mods/ has hot mods" : "always is set in " + SlotConfig.file());

        for (final BlockKind kind : BlockKind.values()) {
            final List<BlockSlot> pool = new ArrayList<>();
            for (int i = 0; i < config.blocks(kind); i++) {
                final BlockSlot slot = new BlockSlot(kind, i, id(kind.id() + "_" + i));
                pool.add(slot);
                ALL_BLOCK_SLOTS.add(slot);
                registerBlock(slot);
            }
            BLOCK_SLOTS.put(kind, Collections.unmodifiableList(pool));
        }

        for (int i = 0; i < config.items(); i++) {
            final ItemSlot slot = new ItemSlot("item", i, id("item_" + i));
            ITEM_SLOTS.add(slot);
            final ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, slot.id());
            ITEMS.register(slot.id().getPath(), () -> {
                final SlotItem item = new SlotItem(slot, new Item.Properties().setId(key));
                slot.setItem(item);
                return item;
            });
        }

        for (int i = 0; i < config.fluids(); i++) {
            registerFluid(new FluidSlot(i, id("fluid_" + i), id("bucket_" + i)));
        }

        for (int i = 0; i < config.effects(); i++) {
            final EffectSlot slot = new EffectSlot(i, id("effect_" + i));
            EFFECT_SLOTS.add(slot);
            EFFECTS.register(slot.id().getPath(), () -> {
                final SlotEffect effect = new SlotEffect(slot);
                slot.setEffect(effect);
                return effect;
            });
        }

        machineType = BLOCK_ENTITIES.register("machine", () -> {
            final Set<Block> blocks = new HashSet<>();
            for (final BlockSlot slot : BLOCK_SLOTS.getOrDefault(BlockKind.MACHINE, List.of())) {
                blocks.add(slot.block());
            }
            return new BlockEntityType<>(MachineBlockEntity::new, blocks);
        });

        RECIPE_SERIALIZERS.register("removed", () -> RemovedRecipe.SERIALIZER);

        BLOCKS.register(modBusGroup);
        ITEMS.register(modBusGroup);
        FLUID_TYPES.register(modBusGroup);
        FLUIDS.register(modBusGroup);
        EFFECTS.register(modBusGroup);
        BLOCK_ENTITIES.register(modBusGroup);
        RECIPE_SERIALIZERS.register(modBusGroup);
    }

    private static void registerBlock(final BlockSlot slot) {
        final ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, slot.id());
        BLOCKS.register(slot.id().getPath(), () -> {
            final BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                    .setId(blockKey)
                    .mapColor(MapColor.STONE)
                    .strength(1.5F, 6.0F)
                    .randomTicks()
                    .isRedstoneConductor((state, level, pos) -> {
                        final BlockSpec spec = slot.spec();
                        return spec.redstoneConductor && spec.occludes && spec.collision;
                    })
                    .isSuffocating((state, level, pos) -> {
                        final BlockSpec spec = slot.spec();
                        return spec.occludes && spec.collision;
                    })
                    .isViewBlocking((state, level, pos, box) -> {
                        final BlockSpec spec = slot.spec();
                        return spec.occludes && spec.collision;
                    })
                    .emissiveRendering(state -> slot.spec().emissive);
            if (slot.kind() == BlockKind.PLANT) {
                properties.noCollision().noOcclusion().instabreak().pushReaction(PushReaction.POPPED)
                        .sound(SoundType.GRASS);
            }
            final Block block = SlotBlock.create(slot, properties);
            slot.setBlock(block);
            StateMutator.apply(slot);
            return block;
        });
        final ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, slot.id());
        ITEMS.register(slot.id().getPath(), () -> {
            final SlotBlockItem item = new SlotBlockItem(slot.item(), slot.block(),
                    new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
            slot.item().setItem(item);
            return item;
        });
    }

    private static void registerFluid(final FluidSlot slot) {
        FLUID_SLOTS.add(slot);
        final String path = slot.id().getPath();
        final RegistryObject<FluidType> type = FLUID_TYPES.register(path, () -> new SlotFluidType(slot));
        final RegistryObject<SlotFluid.Source> source;
        final RegistryObject<SlotFluid.Flowing> flowing;
        final RegistryObject<SlotLiquidBlock> block;
        final RegistryObject<SlotBucketItem> bucket;

        final ForgeFlowingFluid.Properties[] properties = new ForgeFlowingFluid.Properties[1];
        source = FLUIDS.register(path, () -> new SlotFluid.Source(slot, properties[0]));
        flowing = FLUIDS.register("flowing_" + path, () -> new SlotFluid.Flowing(slot, properties[0]));

        final ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, slot.id());
        block = BLOCKS.register(path, () -> {
            final SlotLiquidBlock liquid = new SlotLiquidBlock(slot, source, BlockBehaviour.Properties.of()
                    .setId(blockKey)
                    .mapColor(MapColor.WATER)
                    .replaceable()
                    .noCollision()
                    .strength(100.0F)
                    .pushReaction(PushReaction.POPPED)
                    .noLootTable()
                    .liquid()
                    .sound(SoundType.EMPTY));
            return liquid;
        });

        final ResourceKey<Item> bucketKey = ResourceKey.create(Registries.ITEM, slot.bucket().id());
        bucket = ITEMS.register(slot.bucket().id().getPath(), () -> {
            final SlotBucketItem item = new SlotBucketItem(slot.bucket(), source,
                    new Item.Properties().setId(bucketKey).craftRemainder(Items.BUCKET).stacksTo(1));
            slot.bucket().setItem(item);
            return item;
        });

        properties[0] = new ForgeFlowingFluid.Properties(type, source, flowing)
                .bucket(bucket)
                .block(block);

        FLUID_SLOT_OBJECTS.add(new FluidObjects(slot, type, source, flowing, block));
    }

    private record FluidObjects(FluidSlot slot, RegistryObject<FluidType> type, RegistryObject<SlotFluid.Source> source,
                                RegistryObject<SlotFluid.Flowing> flowing, RegistryObject<SlotLiquidBlock> block) {
        void resolve() {
            if (slot.block() == null && type.isPresent() && source.isPresent() && flowing.isPresent() && block.isPresent()) {
                slot.setObjects(type.get(), source.get(), flowing.get(), block.get());
                StateMutator.applyFluid(slot);
            }
        }
    }

    private static final List<FluidObjects> FLUID_SLOT_OBJECTS = new ArrayList<>();

    public static synchronized void resolveFluids() {
        for (final FluidObjects objects : FLUID_SLOT_OBJECTS) {
            objects.resolve();
        }
    }

    private static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath(AfterburnerLoader.MODID, path);
    }

    public static BlockEntityType<MachineBlockEntity> machineType() {
        return machineType.get();
    }

    public static List<BlockSlot> blockSlots(final BlockKind kind) {
        return BLOCK_SLOTS.getOrDefault(kind, List.of());
    }

    public static List<BlockSlot> blockSlots() {
        return Collections.unmodifiableList(ALL_BLOCK_SLOTS);
    }

    public static List<ItemSlot> itemSlots() {
        return Collections.unmodifiableList(ITEM_SLOTS);
    }

    public static List<FluidSlot> fluidSlots() {
        return Collections.unmodifiableList(FLUID_SLOTS);
    }

    public static List<EffectSlot> effectSlots() {
        return Collections.unmodifiableList(EFFECT_SLOTS);
    }

    public static List<ItemSlot> allItemSlots() {
        final List<ItemSlot> out = new ArrayList<>(ITEM_SLOTS.size() + ALL_BLOCK_SLOTS.size() + FLUID_SLOTS.size());
        out.addAll(ITEM_SLOTS);
        for (final BlockSlot slot : ALL_BLOCK_SLOTS) {
            out.add(slot.item());
        }
        for (final FluidSlot slot : FLUID_SLOTS) {
            out.add(slot.bucket());
        }
        return out;
    }
}
