package com.afterburner.loader.legacy.runtime;

import java.util.function.Supplier;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public enum LegacyBoatType implements StringRepresentable {
    OAK(() -> Blocks.OAK_PLANKS, "oak", () -> EntityTypes.OAK_BOAT, () -> EntityTypes.OAK_CHEST_BOAT, false),
    SPRUCE(() -> Blocks.SPRUCE_PLANKS, "spruce", () -> EntityTypes.SPRUCE_BOAT, () -> EntityTypes.SPRUCE_CHEST_BOAT, false),
    BIRCH(() -> Blocks.BIRCH_PLANKS, "birch", () -> EntityTypes.BIRCH_BOAT, () -> EntityTypes.BIRCH_CHEST_BOAT, false),
    JUNGLE(() -> Blocks.JUNGLE_PLANKS, "jungle", () -> EntityTypes.JUNGLE_BOAT, () -> EntityTypes.JUNGLE_CHEST_BOAT, false),
    ACACIA(() -> Blocks.ACACIA_PLANKS, "acacia", () -> EntityTypes.ACACIA_BOAT, () -> EntityTypes.ACACIA_CHEST_BOAT, false),
    CHERRY(() -> Blocks.CHERRY_PLANKS, "cherry", () -> EntityTypes.CHERRY_BOAT, () -> EntityTypes.CHERRY_CHEST_BOAT, false),
    DARK_OAK(() -> Blocks.DARK_OAK_PLANKS, "dark_oak", () -> EntityTypes.DARK_OAK_BOAT, () -> EntityTypes.DARK_OAK_CHEST_BOAT, false),
    MANGROVE(() -> Blocks.MANGROVE_PLANKS, "mangrove", () -> EntityTypes.MANGROVE_BOAT, () -> EntityTypes.MANGROVE_CHEST_BOAT, false),
    BAMBOO(() -> Blocks.BAMBOO_PLANKS, "bamboo", () -> EntityTypes.BAMBOO_RAFT, () -> EntityTypes.BAMBOO_CHEST_RAFT, true);

    public static final StringRepresentable.EnumCodec<LegacyBoatType> CODEC = StringRepresentable.fromEnum(LegacyBoatType::values);

    private final Supplier<Block> planks;
    private final String name;
    private final Supplier<? extends EntityType<? extends AbstractBoat>> boat;
    private final Supplier<? extends EntityType<? extends AbstractBoat>> chestBoat;
    private final boolean raft;

    LegacyBoatType(final Supplier<Block> planks, final String name, final Supplier<? extends EntityType<? extends AbstractBoat>> boat,
            final Supplier<? extends EntityType<? extends AbstractBoat>> chestBoat, final boolean raft) {
        this.planks = planks;
        this.name = name;
        this.boat = boat;
        this.chestBoat = chestBoat;
        this.raft = raft;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public String getName() {
        return name;
    }

    public Block getPlanks() {
        return planks.get();
    }

    public Item getSticks() {
        return Items.STICK;
    }

    public boolean isRaft() {
        return raft;
    }

    @Override
    public String toString() {
        return name;
    }

    public EntityType<? extends AbstractBoat> entityType(final boolean chest) {
        return chest ? chestBoat.get() : boat.get();
    }

    public static LegacyBoatType byId(final int id) {
        final LegacyBoatType[] values = values();
        return id >= 0 && id < values.length ? values[id] : OAK;
    }

    public static LegacyBoatType byName(final String name) {
        return CODEC.byName(name, OAK);
    }

    public static BoatItem boatItem(final boolean hasChest, final LegacyBoatType type, final Item.Properties properties) {
        return new BoatItem(type.entityType(hasChest), properties);
    }
}
