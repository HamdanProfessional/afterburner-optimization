package com.afterburner.loader.api.content;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public final class ItemSpec {
    public String name;
    public String texture;
    public String textureOverlay;
    public String model;
    public boolean handheld;

    public int maxStackSize = 64;
    public int durability;
    public String rarity = "common";
    public boolean fireResistant;
    public boolean glint;
    public int enchantability;
    public String repairItem;
    public String craftingRemainder;
    public int burnTime;
    public float cooldownSeconds;
    public String useAnimation;
    public int useDuration;

    public List<String> tooltip = new ArrayList<>();
    public String creativeTab;
    public List<String> tags = new ArrayList<>();
    public JsonObject components;

    public FoodSpec food;
    public ToolSpec tool;
    public ArmorSpec armor;

    public ItemSpec() {}

    public static final class FoodSpec {
        public int nutrition = 4;
        public float saturation = 0.3F;
        public boolean alwaysEdible;
        public float eatSeconds = 1.6F;
        public boolean drink;
        public String convertsTo;
        public List<EffectChance> effects = new ArrayList<>();

        public FoodSpec() {}
    }

    public static final class EffectChance {
        public String effect;
        public int duration = 200;
        public int amplifier;
        public float chance = 1.0F;

        public EffectChance() {}

        public EffectChance(final String effect, final int duration, final int amplifier, final float chance) {
            this.effect = effect;
            this.duration = duration;
            this.amplifier = amplifier;
            this.chance = chance;
        }
    }

    public static final class ToolSpec {
        public String type = "pickaxe";
        public String tier = "iron";
        public float miningSpeed;
        public float attackDamage = Float.NaN;
        public float attackSpeed = Float.NaN;
        public int durability;
        public float disableBlocking = -1;
        public List<EffectChance> onHitEffects = new ArrayList<>();

        public ToolSpec() {}
    }

    public static final class ArmorSpec {
        public String slot = "chest";
        public int defense = 6;
        public float toughness;
        public float knockbackResistance;
        public String equipmentAsset;
        public int durability;
        public String equipSound;
        public List<EffectChance> wornEffects = new ArrayList<>();

        public ArmorSpec() {}
    }
}
