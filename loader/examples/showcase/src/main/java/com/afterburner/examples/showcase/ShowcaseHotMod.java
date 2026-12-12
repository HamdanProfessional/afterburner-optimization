package com.afterburner.examples.showcase;

import com.afterburner.loader.api.HotMod;
import com.afterburner.loader.api.HotModContext;
import com.afterburner.loader.api.KeybindDefinition;
import com.afterburner.loader.api.Scheduler;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.ContentRegistry;
import com.afterburner.loader.api.content.HotAdvancement;
import com.afterburner.loader.api.content.HotBlock;
import com.afterburner.loader.api.content.HotEffect;
import com.afterburner.loader.api.content.HotItem;
import com.afterburner.loader.api.content.MachineData;
import com.afterburner.loader.api.menu.MenuHandle;
import com.afterburner.loader.api.server.HotBossBar;
import com.afterburner.loader.api.server.HotSidebar;
import com.afterburner.loader.api.world.WorldControl;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public final class ShowcaseHotMod implements HotMod {
    private static final int CRUSH_TICKS = 40;

    private HotModContext context;
    private WorldControl world;

    private HotItem ruby;
    private HotBlock rubyOre;
    private HotItem[] rubyArmor;
    private HotEffect featherweight;
    private HotAdvancement bounceAdvancement;

    private HotSidebar sidebar;
    private HotBossBar stormBar;
    private Scheduler.Task stormCountdown;
    private int rubyOresMined;
    private boolean rubyHud = true;

    @Override
    public void onLoad(final HotModContext context) {
        this.context = context;
        this.world = context.world();
        final ContentRegistry content = context.content();

        registerEffect(content);
        registerItems(content);
        registerBlocks(content);
        registerFluid(content);
        registerEnchantments(content);
        registerAdvancements(content);
        registerRecipes(content);
        registerLootAndTags(content);
        registerInteractions();
        registerCommands();
        registerClientFeatures();

        context.scheduler().runRepeating(20, 20, this::refreshSidebar);
        context.logger().info("Showcase loaded: {} blocks, items, a fluid, an effect and more", "ruby");
    }

    private void registerEffect(final ContentRegistry content) {
        featherweight = content.effect("featherweight")
                .name("Featherweight")
                .beneficial()
                .color(0xE0F0FF)
                .attribute("minecraft:gravity", -0.3, "add_multiplied_total")
                .attribute("minecraft:safe_fall_distance", 6, "add_value")
                .onTick((level, entity, amplifier) -> {
                    if (entity.getDeltaMovement().y < -0.6) {
                        entity.resetFallDistance();
                    }
                    return true;
                })
                .register();
    }

    private void registerItems(final ContentRegistry content) {
        ruby = content.item("ruby")
                .name("Ruby")
                .tooltip("A gem pulled from deep stone.")
                .rarity("uncommon")
                .tag("c:gems", "c:gems/ruby")
                .register();

        content.item("ruby_sword")
                .name("Ruby Sword")
                .sword("iron")
                .attack(7.0f, -2.4f)
                .durability(900)
                .repairedWith("showcase:ruby")
                .hitEffect("minecraft:slowness", 60, 0, 0.25f)
                .register();

        content.item("ruby_pickaxe")
                .name("Ruby Pickaxe")
                .pickaxe("diamond")
                .miningSpeed(9.0f)
                .durability(1100)
                .repairedWith("showcase:ruby")
                .register();

        final String[][] armor = {
                {"helmet", "head", "3", "Ruby Helmet"},
                {"chestplate", "chest", "7", "Ruby Chestplate"},
                {"leggings", "legs", "5", "Ruby Leggings"},
                {"boots", "feet", "3", "Ruby Boots"}};
        rubyArmor = new HotItem[armor.length];
        for (int i = 0; i < armor.length; i++) {
            rubyArmor[i] = content.item("ruby_" + armor[i][0])
                    .name(armor[i][3])
                    .armor(armor[i][1], Integer.parseInt(armor[i][2]), "showcase:ruby")
                    .toughness(1.5f)
                    .durability(300 + i * 40)
                    .repairedWith("showcase:ruby")
                    .register();
        }

        content.item("ruby_apple")
                .name("Ruby Apple")
                .texture("minecraft:item/apple")
                .glint()
                .rarity("rare")
                .food(6, 0.8f)
                .alwaysEdible()
                .foodEffect("showcase:featherweight", 600, 0, 1.0f)
                .register();

        content.item("storm_staff")
                .name("Storm Staff")
                .texture("minecraft:item/blaze_rod")
                .handheld()
                .stacksTo(1)
                .cooldown(5)
                .tooltip("Right-click: call a thunderstorm", "Sneak + right-click: clear skies")
                .onUse((level, player, hand) -> {
                    if (level instanceof ServerLevel) {
                        if (player.isShiftKeyDown()) {
                            world.clearWeather(12000);
                            endStorm();
                        } else {
                            startStorm();
                        }
                    }
                    return InteractionResult.SUCCESS;
                })
                .register();

        content.item("chronometer")
                .name("Chronometer")
                .texture("minecraft:item/clock_00")
                .stacksTo(1)
                .dynamicTooltip((stack, lines) -> lines.add(Component.literal("Tick rate: " + world.tickRate())))
                .onUse((level, player, hand) -> {
                    if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                        final float next = player.isShiftKeyDown() ? 20 : world.tickRate() >= 40 ? 10
                                : world.tickRate() >= 20 ? 40 : 20;
                        world.setTickRate(next);
                        context.serverHud().actionBar(serverPlayer, Component.literal("Tick rate: " + next));
                    }
                    return InteractionResult.SUCCESS;
                })
                .register();
    }

    private void registerBlocks(final ContentRegistry content) {
        rubyOre = content.block("ruby_ore")
                .name("Ruby Ore")
                .strength(3.0f, 3.0f)
                .sound("stone")
                .requiresTool("pickaxe", "iron")
                .dropsItem("showcase:ruby", 1, 2)
                .fortune()
                .silkTouch()
                .experience(3, 7)
                .tag("c:ores", "c:ores/ruby")
                .register();

        content.block("ruby_block")
                .name("Block of Ruby")
                .strength(5.0f, 6.0f)
                .sound("metal")
                .mapColor("color_red")
                .requiresTool("pickaxe", "iron")
                .dropsSelf()
                .tag("minecraft:beacon_base_blocks")
                .register();

        content.block("ruby_slab", BlockKind.SLAB)
                .name("Ruby Slab")
                .texture("showcase:block/ruby_block")
                .strength(5.0f, 6.0f)
                .requiresTool("pickaxe", "iron")
                .dropsSelf()
                .register();

        content.block("ruby_stairs", BlockKind.STAIRS)
                .name("Ruby Stairs")
                .texture("showcase:block/ruby_block")
                .strength(5.0f, 6.0f)
                .requiresTool("pickaxe", "iron")
                .dropsSelf()
                .register();

        content.block("sky_flower", BlockKind.PLANT)
                .name("Sky Flower")
                .transparent()
                .instabreak()
                .noCollision()
                .sound("grass")
                .light(5)
                .dropsSelf()
                .tag("minecraft:small_flowers")
                .onEntityInside((state, level, pos, entity) -> {
                    if (!level.isClientSide() && entity instanceof LivingEntity living && level.getGameTime() % 40 == 0) {
                        featherweight.apply(living, 100, 0);
                    }
                })
                .register();

        content.block("bounce_pad")
                .name("Bounce Pad")
                .texture("minecraft:block/slime_block")
                .strength(0.5f, 0.5f)
                .sound("slime_block")
                .tool("shovel")
                .dropsSelf()
                .bounce(1.0f)
                .onFallOn((level, state, pos, entity, fallDistance) -> {
                    if (entity.isSuppressingBounce()) {
                        return false;
                    }
                    if (level instanceof ServerLevel) {
                        if (fallDistance < 2.0) {
                            world.setVelocity(entity, entity.getDeltaMovement().x, 1.0, entity.getDeltaMovement().z);
                        }
                        if (entity instanceof ServerPlayer player && bounceAdvancement != null) {
                            bounceAdvancement.grant(player);
                        }
                    }
                    return true;
                })
                .register();

        content.block("crusher", BlockKind.MACHINE)
                .name("Crusher")
                .texture("front", "showcase:block/crusher_front")
                .texture("side", "showcase:block/crusher_side")
                .texture("top", "showcase:block/crusher_top")
                .texture("bottom", "showcase:block/crusher_top")
                .activeTexture("front", "showcase:block/crusher_front_on")
                .activeLight(10)
                .strength(3.5f, 6.0f)
                .sound("metal")
                .requiresTool("pickaxe", "stone")
                .dropsSelf()
                .inventory(9)
                .outputSlots(8)
                .onMachineTick(1, this::crusherTick)
                .comparatorOutput((state, level, pos) -> state.getLightEmission() > 0 ? 15 : 0)
                .register();
    }

    private void crusherTick(final ServerLevel level, final BlockPos pos, final BlockState state,
                             final MachineData data) {
        final Container inventory = data.inventory();
        final Item oreItem = rubyOre.item();
        int input = -1;
        for (int slot = 0; slot < 8; slot++) {
            if (inventory.getItem(slot).is(oreItem)) {
                input = slot;
                break;
            }
        }
        final ItemStack output = inventory.getItem(8);
        final boolean room = output.isEmpty() || output.is(ruby.item()) && output.getCount() + 2 <= output.getMaxStackSize();
        if (input < 0 || !room) {
            data.data().putInt("progress", 0);
            data.setActive(false);
            return;
        }
        data.setActive(true);
        final int progress = data.data().getIntOr("progress", 0) + 1;
        if (progress < CRUSH_TICKS) {
            data.data().putInt("progress", progress);
            data.markDirty();
            return;
        }
        data.data().putInt("progress", 0);
        inventory.removeItem(input, 1);
        if (output.isEmpty()) {
            inventory.setItem(8, ruby.stack(2));
        } else {
            output.grow(2);
        }
        world.sound(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, "minecraft:block.grindstone.use",
                0.6f, 1.2f);
        data.markDirty();
    }

    private void registerFluid(final ContentRegistry content) {
        content.fluid("sparkling_water")
                .name("Sparkling Water")
                .bucketName("Bucket of Sparkling Water")
                .color(0xC07FE0FF)
                .fog(0x7FE0FF, 16.0F)
                .light(6)
                .tickDelay(8)
                .onEntityInside((level, pos, state, entity) -> {
                    if (!level.isClientSide() && entity instanceof LivingEntity living && level.getGameTime() % 20 == 0) {
                        featherweight.apply(living, 200, 0);
                    }
                })
                .register();
    }

    private void registerEnchantments(final ContentRegistry content) {
        content.enchantment("lifesteal")
                .name("Lifesteal")
                .maxLevel(3)
                .weight(2)
                .anvilCost(4)
                .minCost(10, 10)
                .maxCost(40, 10)
                .supportedItems("#minecraft:enchantable/weapon")
                .slots("mainhand")
                .onAttack((level, attacker, target, enchantmentLevel, weapon, damage) ->
                        attacker.heal(damage * 0.08f * enchantmentLevel))
                .register();

        content.enchantment("prospector")
                .name("Prospector")
                .maxLevel(2)
                .weight(1)
                .treasure()
                .supportedItems("#minecraft:enchantable/mining")
                .slots("mainhand")
                .onBlockBreak((level, player, pos, state, enchantmentLevel, tool) -> {
                    if (state.is(BlockTags.BASE_STONE_OVERWORLD)
                            && level.getRandom().nextFloat() < 0.02f * enchantmentLevel) {
                        Block.popResource(level, pos, ruby.stack(1));
                    }
                })
                .register();
    }

    private void registerAdvancements(final ContentRegistry content) {
        content.advancement("root")
                .title("Afterburner Showcase")
                .description("Find a ruby")
                .icon("showcase:ruby")
                .background("minecraft:gui/advancements/backgrounds/stone")
                .whenObtained("showcase:ruby")
                .register();
        content.advancement("crusher")
                .parent("root")
                .title("Crushing It")
                .description("Place a Crusher")
                .icon("showcase:crusher")
                .whenPlaced("showcase:crusher")
                .register();
        content.advancement("featherweight")
                .parent("root")
                .title("Light as a Feather")
                .description("Become Featherweight")
                .icon("showcase:ruby_apple")
                .whenEffectGained("showcase:featherweight")
                .register();
        bounceAdvancement = content.advancement("bounce")
                .parent("root")
                .title("Boing!")
                .description("Land on a Bounce Pad")
                .icon("showcase:bounce_pad")
                .manual()
                .register();
        content.advancement("ruby_knight")
                .parent("crusher")
                .title("Ruby Knight")
                .description("Own a full set of ruby armor")
                .icon("showcase:ruby_chestplate")
                .frame("challenge")
                .requireAll()
                .whenObtained("showcase:ruby_helmet")
                .whenObtained("showcase:ruby_chestplate")
                .whenObtained("showcase:ruby_leggings")
                .whenObtained("showcase:ruby_boots")
                .rewardExperience(100)
                .register();
    }

    private void registerRecipes(final ContentRegistry content) {
        final var recipes = content.recipes();
        recipes.shaped("ruby_block", "ruby_block", 1).pattern("RRR", "RRR", "RRR").key('R', "ruby").register();
        recipes.shapeless("ruby_from_block", "ruby", 9, "ruby_block");
        recipes.shaped("ruby_sword", "ruby_sword", 1).pattern("R", "R", "S")
                .key('R', "ruby").key('S', "stick").category("equipment").register();
        recipes.shaped("ruby_pickaxe", "ruby_pickaxe", 1).pattern("RRR", " S ", " S ")
                .key('R', "ruby").key('S', "stick").category("equipment").register();
        recipes.shaped("ruby_helmet", "ruby_helmet", 1).pattern("RRR", "R R").key('R', "ruby")
                .category("equipment").register();
        recipes.shaped("ruby_chestplate", "ruby_chestplate", 1).pattern("R R", "RRR", "RRR").key('R', "ruby")
                .category("equipment").register();
        recipes.shaped("ruby_leggings", "ruby_leggings", 1).pattern("RRR", "R R", "R R").key('R', "ruby")
                .category("equipment").register();
        recipes.shaped("ruby_boots", "ruby_boots", 1).pattern("R R", "R R").key('R', "ruby")
                .category("equipment").register();
        recipes.shaped("ruby_slab", "ruby_slab", 6).pattern("BBB").key('B', "ruby_block").register();
        recipes.shaped("ruby_stairs", "ruby_stairs", 4).pattern("B  ", "BB ", "BBB").key('B', "ruby_block").register();
        recipes.stonecutting("ruby_slab_cutting", "ruby_block", "ruby_slab", 2);
        recipes.stonecutting("ruby_stairs_cutting", "ruby_block", "ruby_stairs", 1);
        recipes.shaped("crusher", "crusher", 1).pattern("III", "IRI", "SSS")
                .key('I', "iron_ingot").key('R', "ruby").key('S', "#stone_crafting_materials").register();
        recipes.shaped("bounce_pad", "bounce_pad", 2).pattern("SSS", "RRR").key('S', "slime_ball").key('R', "ruby")
                .register();
        recipes.shapeless("ruby_apple", "ruby_apple", 1, "apple", "ruby", "ruby");
        recipes.shapeless("sky_flower", "sky_flower", 1, "#small_flowers", "ruby");
        recipes.shaped("storm_staff", "storm_staff", 1).pattern("  R", " B ", "B  ")
                .key('R', "ruby_block").key('B', "blaze_rod").register();
        recipes.shaped("chronometer", "chronometer", 1).pattern(" R ", "RCR", " R ")
                .key('R', "ruby").key('C', "clock").register();
        recipes.smelting("ruby_from_ore", "ruby_ore", "ruby", 1.0f, 200);
        recipes.blasting("ruby_from_ore_blasting", "ruby_ore", "ruby", 1.0f, 100);
    }

    private void registerLootAndTags(final ContentRegistry content) {
        content.loot().add("minecraft:chests/simple_dungeon", "showcase:ruby", 1, 4, 0.6f);
        content.loot().add("minecraft:chests/abandoned_mineshaft", "showcase:ruby", 1, 3, 0.5f);
        content.loot().add("minecraft:entities/zombie", "showcase:ruby", 1, 1, 0.05f);
        content.tag("item", "minecraft:piglin_loved", "showcase:ruby", "showcase:ruby_block");
    }

    private void registerInteractions() {
        context.interactions().onBlockBreak((player, level, pos, state) -> {
            if (state.is(rubyOre.block())) {
                rubyOresMined++;
            }
            return true;
        });
        context.interactions().onChat((player, message) -> {
            final String text = message.getString();
            return text.contains(":ruby:") ? Component.literal(text.replace(":ruby:", "♦")) : message;
        });
        context.interactions().onHurt((entity, source, amount) -> {
            if (!source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
                return amount;
            }
            final EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                    EquipmentSlot.FEET};
            for (int i = 0; i < slots.length; i++) {
                if (!entity.getItemBySlot(slots[i]).is(rubyArmor[i].item())) {
                    return amount;
                }
            }
            return amount * 0.5f;
        });
    }

    private void registerCommands() {
        context.registerCommand(Commands.literal("showcase")
                .requires(source -> Commands.LEVEL_GAMEMASTERS.check(source.permissions()))
                .then(Commands.literal("menu").executes(ctx -> {
                    openControlPanel(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("kit").executes(ctx -> {
                    giveKit(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("sidebar").executes(ctx -> {
                    toggleSidebar(ctx.getSource());
                    return 1;
                }))
                .then(Commands.literal("tickrate")
                        .then(Commands.argument("rate", FloatArgumentType.floatArg(1, 1000)).executes(ctx -> {
                            final float rate = FloatArgumentType.getFloat(ctx, "rate");
                            world.setTickRate(rate);
                            ctx.getSource().sendSuccess(() -> Component.literal("Tick rate set to " + rate), true);
                            return 1;
                        }))));
    }

    private void giveKit(final ServerPlayer player) {
        final ContentRegistry content = context.content();
        for (final String id : List.of("ruby", "ruby_sword", "ruby_pickaxe", "ruby_helmet", "ruby_chestplate",
                "ruby_leggings", "ruby_boots", "ruby_apple", "storm_staff", "chronometer", "ruby_ore", "ruby_block",
                "ruby_slab", "ruby_stairs", "sky_flower", "bounce_pad", "crusher", "sparkling_water_bucket")) {
            final ItemStack stack = content.stack("showcase:" + id, id.equals("ruby") ? 32 : 1);
            if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                player.drop(stack, false, Prediction.SERVER_ONLY);
            }
        }
    }

    private static ItemStack icon(final Item item, final String name) {
        final ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private void openControlPanel(final ServerPlayer player) {
        final MenuHandle panel = context.menus().chest(panelTitle(), 3)
                .fill(icon(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY), " "))
                .button(10, icon(Items.SUNFLOWER, "Clear weather"), click -> {
                    world.clearWeather(12000);
                    endStorm();
                })
                .button(11, icon(Items.WATER_BUCKET, "Rain"), click -> world.rain(6000))
                .button(12, icon(Items.LIGHTNING_ROD.weathering().unaffected(), "Thunderstorm"), click -> startStorm())
                .button(14, icon(Items.CLOCK, "Morning"),
                        click -> world.setTime(world.time() - world.timeOfDay() % 24000 + 1000))
                .button(15, icon(Items.BED.pick(DyeColor.BLACK), "Night"),
                        click -> world.setTime(world.time() - world.timeOfDay() % 24000 + 13000))
                .button(16, icon(Items.ENDER_EYE, "Strike lightning near you"), click -> {
                    final ServerPlayer clicker = click.player();
                    world.lightning(clicker.level(), clicker.blockPosition().offset(4, 0, 0), false);
                })
                .button(19, icon(Items.SOUL_TORCH, "Tick rate 10"), click -> world.setTickRate(10))
                .button(20, icon(Items.TORCH, "Tick rate 20 (normal)"), click -> {
                    world.setTickRate(20);
                    world.freeze(false);
                })
                .button(21, icon(Items.REDSTONE_TORCH, "Tick rate 60"), click -> world.setTickRate(60))
                .button(22, icon(Items.BLUE_ICE, "Freeze / unfreeze"), click -> world.freeze(!world.isFrozen()))
                .button(23, icon(Items.REPEATER, "Step 20 ticks (while frozen)"), click -> world.step(20))
                .button(25, icon(Items.CRAFTING_TABLE, "Portable crafting"), click ->
                        context.menus().openCrafting(click.player()))
                .open(player);
        final String[] shown = {panelTitle().getString()};
        final Scheduler.Task[] watcher = new Scheduler.Task[1];
        watcher[0] = context.scheduler().runRepeating(10, 10, () -> {
            if (!panel.isOpen()) {
                watcher[0].cancel();
                return;
            }
            final Component title = panelTitle();
            if (!title.getString().equals(shown[0])) {
                shown[0] = title.getString();
                panel.retitle(title);
            }
        });
    }

    private Component panelTitle() {
        final String weather = world.isThundering() ? "storm" : world.isRaining() ? "rain" : "clear";
        return Component.literal("Showcase | " + weather + " | " + world.tickRate() + " tps"
                + (world.isFrozen() ? " | frozen" : ""));
    }

    private void startStorm() {
        world.thunder(600);
        endStorm();
        stormBar = context.serverHud().bossBar("storm", Component.literal("Storm"), "purple", "notched_10")
                .darkenSky(true)
                .showToAll(true)
                .progress(1.0f);
        final int[] remaining = {30};
        stormCountdown = context.scheduler().runRepeating(20, 20, () -> {
            remaining[0]--;
            if (stormBar != null) {
                stormBar.progress(remaining[0] / 30.0f);
            }
            if (remaining[0] <= 0) {
                endStorm();
            }
        });
    }

    private void endStorm() {
        if (stormCountdown != null) {
            stormCountdown.cancel();
            stormCountdown = null;
        }
        if (stormBar != null) {
            stormBar.remove();
            stormBar = null;
        }
    }

    private void toggleSidebar(final CommandSourceStack source) {
        if (sidebar != null) {
            sidebar.remove();
            sidebar = null;
            source.sendSuccess(() -> Component.literal("Showcase sidebar hidden"), false);
            return;
        }
        sidebar = context.serverHud().sidebar(Component.literal("Showcase"));
        refreshSidebar();
        source.sendSuccess(() -> Component.literal("Showcase sidebar shown"), false);
    }

    private void refreshSidebar() {
        if (sidebar == null || !world.isAvailable()) {
            return;
        }
        final List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Tick rate: " + world.tickRate() + (world.isFrozen() ? " (frozen)" : "")));
        lines.add(Component.literal("Weather: " + (world.isThundering() ? "storm" : world.isRaining() ? "rain" : "clear")));
        lines.add(Component.literal("Day time: " + world.timeOfDay() % 24000));
        lines.add(Component.literal("Ruby ore mined: " + rubyOresMined));
        sidebar.lines(lines);
    }

    private void registerClientFeatures() {
        if (!context.hud().isAvailable()) {
            return;
        }
        context.hud().addLayer("ruby_counter", (canvas, partialTick) -> {
            final Player player = canvas.player();
            if (!rubyHud || player == null) {
                return;
            }
            int count = 0;
            final Item rubyItem = ruby.item();
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                final ItemStack stack = player.getInventory().getItem(slot);
                if (stack.is(rubyItem)) {
                    count += stack.getCount();
                }
            }
            canvas.fill(2, 2, 46, 22, 0x80000000);
            canvas.item(ruby.stack(1), 4, 4);
            canvas.text("x" + count, 22, 8, 0xFFFF5577);
        });
        context.registerKeybind(KeybindDefinition.builder("toggle_hud", "Toggle ruby counter", 11)
                .onPress(() -> {
                    rubyHud = !rubyHud;
                    context.hud().actionBar("Ruby counter " + (rubyHud ? "on" : "off"));
                })
                .build());
    }

    @Override
    public void onWorldJoin(final ServerPlayer player) {
        player.sendSystemMessage(Component.literal("Showcase loaded: /showcase kit, /showcase menu, /showcase sidebar"));
    }

    @Override
    public void onUnload() {
        endStorm();
        if (sidebar != null) {
            sidebar.remove();
        }
        context.logger().info("Showcase unloaded after {} ruby ore mined", rubyOresMined);
    }
}
