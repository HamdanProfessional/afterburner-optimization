package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import com.afterburner.loader.api.content.EffectSpec;
import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.EffectSlot;
import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.ItemSlot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

final class ResourceGenerator {
    private static final String NS = AfterburnerLoader.MODID;
    private static final String UNBOUND_BLOCK = NS + ":block/unbound";
    private static final String UNBOUND_ITEM = NS + ":item/unbound";
    private static final String[] HORIZONTAL = {"north", "east", "south", "west"};

    private final PackOutput out = new PackOutput();
    private final PackOutput hotAssets;

    private ResourceGenerator(final PackOutput hotAssets) {
        this.hotAssets = hotAssets;
    }

    static PackOutput generate(final PackOutput hotAssets, final String description) {
        final ResourceGenerator generator = new ResourceGenerator(hotAssets);
        generator.run(description);
        return generator.out;
    }

    private void run(final String description) {
        out.json("pack.mcmeta", PackMeta.json(description, PackMeta.RESOURCE_FORMAT));
        placeholders();
        for (final BlockSlot slot : ContentRegistration.blockSlots()) {
            if (slot.isBound() && slot.spec() != null) {
                block(slot);
            } else {
                unboundBlock(slot.id().getPath());
            }
        }
        for (final ItemSlot slot : ContentRegistration.itemSlots()) {
            if (slot.isBound() && slot.spec() != null) {
                item(slot);
            } else {
                itemDefinition(slot.id().getPath(), UNBOUND_ITEM, null);
            }
        }
        for (final FluidSlot slot : ContentRegistration.fluidSlots()) {
            fluid(slot);
        }
        effects();
        out.addAll(hotAssets);
    }

    private static String id(final String raw, final String namespace) {
        final String value = raw.trim();
        if (value.indexOf(':') >= 0) {
            return value.toLowerCase(Locale.ROOT);
        }
        return namespace + ":" + value.toLowerCase(Locale.ROOT);
    }

    private static boolean blank(final String value) {
        return value == null || value.isBlank();
    }

    private static String face(final Map<String, String> textures, final String fallback, final String... keys) {
        for (final String key : keys) {
            final String value = textures.get(key);
            if (!blank(value)) {
                return value;
            }
        }
        return fallback;
    }

    private static JsonObject variant(final String model, final int x, final int y, final boolean uvlock) {
        final JsonObject variant = new JsonObject();
        variant.addProperty("model", model);
        if (x != 0) {
            variant.addProperty("x", x);
        }
        if (y != 0) {
            variant.addProperty("y", y);
        }
        if (uvlock && (x != 0 || y != 0)) {
            variant.addProperty("uvlock", true);
        }
        return variant;
    }

    private void blockstate(final String path, final JsonObject variants) {
        final JsonObject root = new JsonObject();
        root.add("variants", variants);
        out.json("assets/" + NS + "/blockstates/" + path + ".json", root);
    }

    private void itemDefinition(final String path, final String model, final JsonArray tints) {
        final JsonObject definition = new JsonObject();
        definition.addProperty("type", "minecraft:model");
        definition.addProperty("model", model);
        if (tints != null) {
            definition.add("tints", tints);
        }
        final JsonObject root = new JsonObject();
        root.add("model", definition);
        out.json("assets/" + NS + "/items/" + path + ".json", root);
    }

    private boolean remap(final String folder, final Identifier hotId, final String slotPath) {
        final String source = "assets/" + hotId.getNamespace() + "/" + folder + "/" + hotId.getPath() + ".json";
        final byte[] bytes = hotAssets.get(source);
        if (bytes == null) {
            return false;
        }
        out.bytes("assets/" + NS + "/" + folder + "/" + slotPath + ".json", bytes);
        return true;
    }

    private final class BlockModels {
        private final BlockSlot slot;
        private final BlockSpec spec;
        private final String namespace;
        private final String path;
        private final String fallback;
        private final String renderType;

        BlockModels(final BlockSlot slot) {
            this.slot = slot;
            this.spec = slot.spec();
            this.namespace = slot.hotId().getNamespace();
            this.path = slot.id().getPath();
            this.fallback = namespace + ":block/" + slot.hotId().getPath();
            this.renderType = spec.renderType == null ? "solid" : spec.renderType.toLowerCase(Locale.ROOT);
        }

        private JsonElement material(final String texture) {
            final String sprite = id(texture, namespace);
            if (renderType.startsWith("translucent")) {
                final JsonObject object = new JsonObject();
                object.addProperty("sprite", sprite);
                object.addProperty("force_translucent", true);
                return object;
            }
            return new JsonPrimitive(sprite);
        }

        String model(final String suffix, final String parent, final Map<String, String> textures) {
            final JsonObject model = new JsonObject();
            model.addProperty("parent", parent);
            final JsonObject texturesJson = new JsonObject();
            textures.forEach((key, value) -> texturesJson.add(key, material(value)));
            model.add("textures", texturesJson);
            if (renderType.startsWith("cutout") || slot.kind() == BlockKind.PLANT && !renderType.startsWith("translucent")) {
                model.addProperty("render_type", "minecraft:cutout");
            }
            final String name = path + suffix;
            out.json("assets/" + NS + "/models/block/" + name + ".json", model);
            return NS + ":block/" + name;
        }

        private Map<String, String> cube(final Map<String, String> t) {
            final Map<String, String> map = new LinkedHashMap<>();
            map.put("particle", face(t, fallback, "particle", "side", "all"));
            map.put("down", face(t, fallback, "down", "bottom", "side", "all"));
            map.put("up", face(t, fallback, "up", "top", "side", "all"));
            map.put("north", face(t, fallback, "north", "side", "all"));
            map.put("south", face(t, fallback, "south", "side", "all"));
            map.put("east", face(t, fallback, "east", "side", "all"));
            map.put("west", face(t, fallback, "west", "side", "all"));
            return map;
        }

        private Map<String, String> orientable(final Map<String, String> t) {
            final Map<String, String> map = new LinkedHashMap<>();
            map.put("particle", face(t, fallback, "particle", "front", "side", "all"));
            map.put("top", face(t, fallback, "top", "side", "all"));
            map.put("bottom", face(t, fallback, "bottom", "side", "all"));
            map.put("side", face(t, fallback, "side", "all"));
            map.put("front", face(t, fallback, "front", "side", "all"));
            return map;
        }

        private Map<String, String> vertical(final Map<String, String> t) {
            final Map<String, String> map = new LinkedHashMap<>();
            map.put("particle", face(t, fallback, "particle", "front", "side", "all"));
            map.put("side", face(t, fallback, "side", "all"));
            map.put("front", face(t, fallback, "front", "side", "all"));
            return map;
        }

        private Map<String, String> column(final Map<String, String> t) {
            final Map<String, String> map = new LinkedHashMap<>();
            map.put("particle", face(t, fallback, "particle", "side", "all"));
            map.put("end", face(t, fallback, "end", "top", "all"));
            map.put("side", face(t, fallback, "side", "all"));
            return map;
        }

        private Map<String, String> slabFaces(final Map<String, String> t) {
            final Map<String, String> map = new LinkedHashMap<>();
            map.put("particle", face(t, fallback, "particle", "side", "all"));
            map.put("bottom", face(t, fallback, "bottom", "side", "all"));
            map.put("top", face(t, fallback, "top", "side", "all"));
            map.put("side", face(t, fallback, "side", "all"));
            return map;
        }
    }

    private void block(final BlockSlot slot) {
        final BlockModels models = new BlockModels(slot);
        final BlockSpec spec = slot.spec();
        final String path = slot.id().getPath();
        final BlockKind kind = slot.kind();
        final Map<String, String> textures = spec.textures == null ? Map.of() : spec.textures;
        final Map<String, String> activeTextures = new LinkedHashMap<>(textures);
        if (spec.activeTextures != null) {
            activeTextures.putAll(spec.activeTextures);
        }
        final boolean hasActiveLook = (spec.activeTextures != null && !spec.activeTextures.isEmpty())
                || !blank(spec.activeModel);
        final boolean custom = !blank(spec.model) && kind != BlockKind.SLAB && kind != BlockKind.STAIRS;
        final String namespace = slot.hotId().getNamespace();
        String itemModel = NS + ":block/" + path;

        if (!remap("blockstates", slot.hotId(), path)) {
            final JsonObject variants = new JsonObject();
            switch (kind) {
                case CUBE -> {
                    final String base = custom ? id(spec.model, namespace) : models.model("", "minecraft:block/cube", models.cube(textures));
                    final String active = active(models, spec, base, hasActiveLook,
                            () -> models.model("_active", "minecraft:block/cube", models.cube(activeTextures)));
                    variants.add("active=false", variant(base, 0, 0, false));
                    variants.add("active=true", variant(active, 0, 0, false));
                    itemModel = base;
                }
                case HORIZONTAL, MACHINE -> {
                    final String base = custom ? id(spec.model, namespace)
                            : models.model("", "minecraft:block/orientable_with_bottom", models.orientable(textures));
                    final String active = active(models, spec, base, hasActiveLook,
                            () -> models.model("_active", "minecraft:block/orientable_with_bottom", models.orientable(activeTextures)));
                    for (int i = 0; i < HORIZONTAL.length; i++) {
                        variants.add("active=false,facing=" + HORIZONTAL[i], variant(base, 0, i * 90, false));
                        variants.add("active=true,facing=" + HORIZONTAL[i], variant(active, 0, i * 90, false));
                    }
                    itemModel = base;
                }
                case DIRECTIONAL -> {
                    final String base;
                    final String vertical;
                    if (custom) {
                        base = id(spec.model, namespace);
                        vertical = base;
                    } else {
                        base = models.model("", "minecraft:block/orientable_with_bottom", models.orientable(textures));
                        vertical = models.model("_vertical", "minecraft:block/orientable_vertical", models.vertical(textures));
                    }
                    final String active = active(models, spec, base, hasActiveLook,
                            () -> models.model("_active", "minecraft:block/orientable_with_bottom", models.orientable(activeTextures)));
                    final String activeVertical = custom ? active : hasActiveLook
                            ? models.model("_active_vertical", "minecraft:block/orientable_vertical", models.vertical(activeTextures))
                            : vertical;
                    for (final boolean on : new boolean[]{false, true}) {
                        final String horizontal = on ? active : base;
                        final String up = on ? activeVertical : vertical;
                        for (int i = 0; i < HORIZONTAL.length; i++) {
                            variants.add("active=" + on + ",facing=" + HORIZONTAL[i], variant(horizontal, 0, i * 90, false));
                        }
                        variants.add("active=" + on + ",facing=up", variant(up, custom ? 270 : 0, 0, false));
                        variants.add("active=" + on + ",facing=down", variant(up, custom ? 90 : 180, 0, false));
                    }
                    itemModel = base;
                }
                case PILLAR -> {
                    final String base;
                    final String horizontal;
                    if (custom) {
                        base = id(spec.model, namespace);
                        horizontal = base;
                    } else {
                        base = models.model("", "minecraft:block/cube_column", models.column(textures));
                        horizontal = models.model("_horizontal", "minecraft:block/cube_column_horizontal", models.column(textures));
                    }
                    variants.add("axis=y", variant(base, 0, 0, false));
                    variants.add("axis=z", variant(horizontal, 90, 0, false));
                    variants.add("axis=x", variant(horizontal, 90, 90, false));
                    itemModel = base;
                }
                case SLAB -> {
                    final Map<String, String> faces = models.slabFaces(textures);
                    final String bottom = models.model("", "minecraft:block/slab", faces);
                    final String top = models.model("_top", "minecraft:block/slab_top", faces);
                    final String full = models.model("_double", "minecraft:block/cube_bottom_top", faces);
                    variants.add("type=bottom", variant(bottom, 0, 0, false));
                    variants.add("type=top", variant(top, 0, 0, false));
                    variants.add("type=double", variant(full, 0, 0, false));
                    itemModel = bottom;
                }
                case STAIRS -> {
                    final Map<String, String> faces = models.slabFaces(textures);
                    final String straight = models.model("", "minecraft:block/stairs", faces);
                    final String inner = models.model("_inner", "minecraft:block/inner_stairs", faces);
                    final String outer = models.model("_outer", "minecraft:block/outer_stairs", faces);
                    stairs(variants, straight, inner, outer);
                    itemModel = straight;
                }
                case PLANT -> {
                    final String base;
                    if (custom) {
                        base = id(spec.model, namespace);
                    } else {
                        final Map<String, String> cross = new LinkedHashMap<>();
                        cross.put("cross", face(textures, namespace + ":block/" + slot.hotId().getPath(), "cross", "all", "side"));
                        base = models.model("", "minecraft:block/cross", cross);
                    }
                    variants.add("", variant(base, 0, 0, false));
                    itemModel = null;
                }
            }
            blockstate(path, variants);
        } else if (custom) {
            itemModel = id(spec.model, namespace);
        }

        if (!spec.hasItem || remap("items", slot.hotId(), path)) {
            return;
        }
        final ItemSpec itemSpec = slot.item().isBound() ? slot.item().spec() : spec.item;
        if (itemSpec != null && !blank(itemSpec.model)) {
            itemDefinition(path, id(itemSpec.model, namespace), null);
        } else if (itemSpec != null && !blank(itemSpec.texture)) {
            itemDefinition(path, flatItemModel(path, id(itemSpec.texture, namespace), null, false), null);
        } else if (itemModel == null) {
            final String texture = face(textures, namespace + ":block/" + slot.hotId().getPath(), "cross", "all", "side");
            itemDefinition(path, flatItemModel(path, id(texture, namespace), null, false), null);
        } else {
            itemDefinition(path, itemModel, null);
        }
    }

    private static String active(final BlockModels models, final BlockSpec spec, final String base,
                                 final boolean hasActiveLook, final java.util.function.Supplier<String> generated) {
        if (!blank(spec.activeModel)) {
            return id(spec.activeModel, models.namespace);
        }
        if (!blank(spec.model) || !hasActiveLook) {
            return base;
        }
        return generated.get();
    }

    private static void stairs(final JsonObject variants, final String straight, final String inner, final String outer) {
        final Map<String, Integer> base = Map.of("east", 0, "south", 90, "west", 180, "north", 270);
        for (final Map.Entry<String, Integer> facing : base.entrySet()) {
            for (final String half : new String[]{"bottom", "top"}) {
                for (final String shape : new String[]{"straight", "inner_left", "inner_right", "outer_left", "outer_right"}) {
                    final String model = shape.startsWith("inner") ? inner : shape.startsWith("outer") ? outer : straight;
                    int y = facing.getValue();
                    int x = 0;
                    if (half.equals("bottom")) {
                        if (shape.endsWith("left")) {
                            y -= 90;
                        }
                    } else {
                        x = 180;
                        if (shape.endsWith("right")) {
                            y += 90;
                        }
                    }
                    y = Math.floorMod(y, 360);
                    variants.add("facing=" + facing.getKey() + ",half=" + half + ",shape=" + shape,
                            variant(model, x, y, true));
                }
            }
        }
    }

    private void unboundBlock(final String path) {
        final JsonObject variants = new JsonObject();
        variants.add("", variant(UNBOUND_BLOCK, 0, 0, false));
        blockstate(path, variants);
        itemDefinition(path, UNBOUND_BLOCK, null);
    }

    private String flatItemModel(final String path, final String layer0, final String layer1, final boolean handheld) {
        final JsonObject model = new JsonObject();
        model.addProperty("parent", handheld ? "minecraft:item/handheld" : "minecraft:item/generated");
        final JsonObject textures = new JsonObject();
        textures.addProperty("layer0", layer0);
        if (layer1 != null) {
            textures.addProperty("layer1", layer1);
        }
        model.add("textures", textures);
        out.json("assets/" + NS + "/models/item/" + path + ".json", model);
        return NS + ":item/" + path;
    }

    private void item(final ItemSlot slot) {
        final ItemSpec spec = slot.spec();
        final Identifier hot = slot.hotId();
        final String path = slot.id().getPath();
        armorAsset(spec);
        if (remap("items", hot, path)) {
            return;
        }
        if (!blank(spec.model)) {
            itemDefinition(path, id(spec.model, hot.getNamespace()), null);
            return;
        }
        final String texture = blank(spec.texture) ? hot.getNamespace() + ":item/" + hot.getPath()
                : id(spec.texture, hot.getNamespace());
        final String overlay = blank(spec.textureOverlay) ? null : id(spec.textureOverlay, hot.getNamespace());
        final boolean handheld = spec.handheld || (spec.tool != null && !"shears".equalsIgnoreCase(spec.tool.type));
        itemDefinition(path, flatItemModel(path, texture, overlay, handheld), null);
    }

    private void armorAsset(final ItemSpec spec) {
        if (spec.armor == null || blank(spec.armor.equipmentAsset)) {
            return;
        }
        final Identifier asset = Identifier.tryParse(spec.armor.equipmentAsset.trim());
        if (asset == null) {
            return;
        }
        final String file = "assets/" + asset.getNamespace() + "/equipment/" + asset.getPath() + ".json";
        if (hotAssets.has(file) || out.has(file)) {
            return;
        }
        final JsonObject layers = new JsonObject();
        for (final String layer : new String[]{"humanoid", "humanoid_leggings"}) {
            final JsonArray entries = new JsonArray();
            final JsonObject entry = new JsonObject();
            entry.addProperty("texture", asset.toString());
            entries.add(entry);
            layers.add(layer, entries);
        }
        final JsonObject root = new JsonObject();
        root.add("layers", layers);
        out.json(file, root);
    }

    private void fluid(final FluidSlot slot) {
        final String path = slot.id().getPath();
        final String bucketPath = slot.bucket().id().getPath();
        final boolean bound = slot.isBound() && slot.spec() != null;
        final FluidSpec spec = bound ? slot.spec() : new FluidSpec();
        final String namespace = bound ? slot.hotId().getNamespace() : "minecraft";

        final JsonObject model = new JsonObject();
        final JsonObject textures = new JsonObject();
        textures.addProperty("particle", id(blank(spec.stillTexture) ? "minecraft:block/water_still" : spec.stillTexture, namespace));
        model.add("textures", textures);
        out.json("assets/" + NS + "/models/block/" + path + ".json", model);
        final JsonObject variants = new JsonObject();
        variants.add("", variant(NS + ":block/" + path, 0, 0, false));
        blockstate(path, variants);

        if (bound && slot.bucket().isBound() && remap("items", slot.bucket().hotId(), bucketPath)) {
            return;
        }
        if (!blank(spec.bucketTexture)) {
            itemDefinition(bucketPath, flatItemModel(bucketPath, id(spec.bucketTexture, namespace), null, false), null);
            return;
        }
        if (!bound) {
            itemDefinition(bucketPath, "minecraft:item/bucket", null);
            return;
        }
        final String bucketModel = flatItemModel(bucketPath, "minecraft:item/bucket", "forge:item/mask/bucket_fluid", false);
        final JsonArray tints = new JsonArray();
        tints.add(constantTint(0xFFFFFF));
        tints.add(constantTint(spec.color & 0xFFFFFF));
        itemDefinition(bucketPath, bucketModel, tints);
    }

    private static JsonObject constantTint(final int rgb) {
        final JsonObject tint = new JsonObject();
        tint.addProperty("type", "minecraft:constant");
        tint.addProperty("value", rgb);
        return tint;
    }

    private void effects() {
        final JsonArray sources = new JsonArray();
        for (final EffectSlot slot : ContentRegistration.effectSlots()) {
            if (!slot.isBound() || slot.spec() == null) {
                continue;
            }
            final EffectSpec spec = slot.spec();
            final Identifier hot = slot.hotId();
            final String icon;
            if (!blank(spec.icon)) {
                icon = id(spec.icon, hot.getNamespace());
            } else if (hotAssets.has("assets/" + hot.getNamespace() + "/textures/mob_effect/" + hot.getPath() + ".png")) {
                icon = hot.getNamespace() + ":mob_effect/" + hot.getPath();
            } else {
                continue;
            }
            final JsonObject source = new JsonObject();
            source.addProperty("type", "minecraft:single");
            source.addProperty("resource", icon);
            source.addProperty("sprite", NS + ":mob_effect/" + slot.id().getPath());
            sources.add(source);
        }
        if (!sources.isEmpty()) {
            final JsonObject atlas = new JsonObject();
            atlas.add("sources", sources);
            out.mergeJson("assets/minecraft/atlases/gui.json", atlas);
        }
    }

    private void placeholders() {
        final JsonObject block = new JsonObject();
        block.addProperty("parent", "minecraft:block/cube_all");
        final JsonObject blockTextures = new JsonObject();
        blockTextures.addProperty("all", UNBOUND_BLOCK);
        block.add("textures", blockTextures);
        out.json("assets/" + NS + "/models/block/unbound.json", block);

        final JsonObject item = new JsonObject();
        item.addProperty("parent", "minecraft:item/generated");
        final JsonObject itemTextures = new JsonObject();
        itemTextures.addProperty("layer0", UNBOUND_ITEM);
        item.add("textures", itemTextures);
        out.json("assets/" + NS + "/models/item/unbound.json", item);

        final byte[] png = placeholderPng();
        out.bytes("assets/" + NS + "/textures/block/unbound.png", png);
        out.bytes("assets/" + NS + "/textures/item/unbound.png", png);
    }

    static byte[] placeholderPng() {
        final int size = 16;
        final ByteArrayOutputStream raw = new ByteArrayOutputStream();
        for (int y = 0; y < size; y++) {
            raw.write(0);
            for (int x = 0; x < size; x++) {
                final boolean edge = x == 0 || y == 0 || x == size - 1 || y == size - 1;
                final boolean checker = ((x / 4) + (y / 4)) % 2 == 0;
                final int rgb = edge ? 0x2B2B2B : checker ? 0x5A5A5A : 0xE0A030;
                raw.write(rgb >> 16 & 0xFF);
                raw.write(rgb >> 8 & 0xFF);
                raw.write(rgb & 0xFF);
                raw.write(0xFF);
            }
        }
        final Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        deflater.setInput(raw.toByteArray());
        deflater.finish();
        final ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        final byte[] buffer = new byte[4096];
        while (!deflater.finished()) {
            compressed.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();

        final ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        chunk(png, "IHDR", ByteBuffer.allocate(13).putInt(size).putInt(size)
                .put((byte) 8).put((byte) 6).put((byte) 0).put((byte) 0).put((byte) 0).array());
        chunk(png, "IDAT", compressed.toByteArray());
        chunk(png, "IEND", new byte[0]);
        return png.toByteArray();
    }

    private static void chunk(final ByteArrayOutputStream png, final String type, final byte[] data) {
        final byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        png.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        png.writeBytes(typeBytes);
        png.writeBytes(data);
        final CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        png.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
