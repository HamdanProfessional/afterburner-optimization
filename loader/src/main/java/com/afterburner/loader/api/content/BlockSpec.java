package com.afterburner.loader.api.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BlockSpec {
    public String kind = BlockKind.CUBE.id();
    public String name;

    public float hardness = 1.5F;
    public float resistance = 6.0F;
    public int light;
    public int activeLight = -1;
    public float friction = 0.6F;
    public float speedFactor = 1.0F;
    public float jumpFactor = 1.0F;
    public float bounce;
    public float fallDamageReduction;
    public String sound = "stone";
    public String mapColor = "stone";

    public String tool = "pickaxe";
    public String toolTier = "none";
    public boolean requiresTool;

    public boolean collision = true;
    public boolean occludes = true;
    public String renderType = "solid";
    public boolean randomTicks;
    public boolean redstoneConductor = true;
    public int redstonePower = -1;
    public int flammability;
    public int fireSpread;
    public boolean replaceable;
    public String pushReaction = "normal";
    public boolean emissive;
    public boolean plantOnAnySurface;

    public String model;
    public String activeModel;
    public Map<String, String> textures = new LinkedHashMap<>();
    public Map<String, String> activeTextures = new LinkedHashMap<>();

    public String drops = "self";
    public String dropItem;
    public int dropMin = 1;
    public int dropMax = 1;
    public boolean fortune;
    public boolean silkTouch;
    public String lootTable;
    public int xpMin;
    public int xpMax;

    public boolean hasItem = true;
    public ItemSpec item = new ItemSpec();

    public List<String> tags = new ArrayList<>();

    public int inventorySize;
    public List<Integer> outputSlots = new ArrayList<>();
    public int tickInterval = 1;

    public BlockSpec() {}
}
