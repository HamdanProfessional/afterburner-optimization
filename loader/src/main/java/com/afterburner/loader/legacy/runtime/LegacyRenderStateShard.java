package com.afterburner.loader.legacy.runtime;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;

import net.minecraft.resources.Identifier;

public abstract class LegacyRenderStateShard {
    public static final double MAX_ENCHANTMENT_GLINT_SPEED_MILLIS = 8.0;

    protected final String name;

    public static final TransparencyStateShard NO_TRANSPARENCY = new TransparencyStateShard("no_transparency", null, null);
    public static final TransparencyStateShard ADDITIVE_TRANSPARENCY = new TransparencyStateShard("additive_transparency", null, null);
    public static final TransparencyStateShard LIGHTNING_TRANSPARENCY = new TransparencyStateShard("lightning_transparency", null, null);
    public static final TransparencyStateShard GLINT_TRANSPARENCY = new TransparencyStateShard("glint_transparency", null, null);
    public static final TransparencyStateShard CRUMBLING_TRANSPARENCY = new TransparencyStateShard("crumbling_transparency", null, null);
    public static final TransparencyStateShard TRANSLUCENT_TRANSPARENCY = new TransparencyStateShard("translucent_transparency", null, null);

    public static final ShaderStateShard NO_SHADER = new ShaderStateShard();
    public static final ShaderStateShard POSITION_COLOR_LIGHTMAP_SHADER = new ShaderStateShard();
    public static final ShaderStateShard POSITION_SHADER = new ShaderStateShard();
    public static final ShaderStateShard POSITION_TEX_SHADER = new ShaderStateShard();
    public static final ShaderStateShard POSITION_COLOR_TEX_LIGHTMAP_SHADER = new ShaderStateShard();
    public static final ShaderStateShard POSITION_COLOR_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_SOLID_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_CUTOUT_MIPPED_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_CUTOUT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TRANSLUCENT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ARMOR_CUTOUT_NO_CULL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_SOLID_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_CUTOUT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_CUTOUT_NO_CULL_Z_OFFSET_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_TRANSLUCENT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_SMOOTH_CUTOUT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_BEACON_BEAM_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_DECAL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_NO_OUTLINE_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_SHADOW_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_ALPHA_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_EYES_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENERGY_SWIRL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_LEASH_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_WATER_MASK_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_OUTLINE_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GLINT_TRANSLUCENT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GLINT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_GLINT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_ENTITY_GLINT_DIRECT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_CRUMBLING_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_BACKGROUND_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_INTENSITY_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_SEE_THROUGH_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_BACKGROUND_SEE_THROUGH_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TEXT_INTENSITY_SEE_THROUGH_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_LIGHTNING_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_TRIPWIRE_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_END_PORTAL_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_END_GATEWAY_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_CLOUDS_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_LINES_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GUI_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GUI_OVERLAY_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GUI_TEXT_HIGHLIGHT_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_GUI_GHOST_RECIPE_OVERLAY_SHADER = new ShaderStateShard();
    public static final ShaderStateShard RENDERTYPE_BREEZE_WIND_SHADER = new ShaderStateShard();

    public static final TextureStateShard BLOCK_SHEET_MIPPED = new TextureStateShard(null, true, true);
    public static final TextureStateShard BLOCK_SHEET = new TextureStateShard(null, false, false);
    public static final EmptyTextureStateShard NO_TEXTURE = new EmptyTextureStateShard();
    public static final TexturingStateShard DEFAULT_TEXTURING = new TexturingStateShard("default_texturing", null, null);
    public static final TexturingStateShard GLINT_TEXTURING = new TexturingStateShard("glint_texturing", null, null);
    public static final TexturingStateShard ENTITY_GLINT_TEXTURING = new TexturingStateShard("entity_glint_texturing", null, null);

    public static final LightmapStateShard LIGHTMAP = new LightmapStateShard(true);
    public static final LightmapStateShard NO_LIGHTMAP = new LightmapStateShard(false);
    public static final OverlayStateShard OVERLAY = new OverlayStateShard(true);
    public static final OverlayStateShard NO_OVERLAY = new OverlayStateShard(false);
    public static final CullStateShard CULL = new CullStateShard(true);
    public static final CullStateShard NO_CULL = new CullStateShard(false);
    public static final DepthTestStateShard NO_DEPTH_TEST = new DepthTestStateShard("no_depth_test", 519);
    public static final DepthTestStateShard EQUAL_DEPTH_TEST = new DepthTestStateShard("equal_depth_test", 514);
    public static final DepthTestStateShard LEQUAL_DEPTH_TEST = new DepthTestStateShard("lequal_depth_test", 515);
    public static final DepthTestStateShard GREATER_DEPTH_TEST = new DepthTestStateShard("greater_depth_test", 516);
    public static final WriteMaskStateShard COLOR_DEPTH_WRITE = new WriteMaskStateShard(true, true);
    public static final WriteMaskStateShard COLOR_WRITE = new WriteMaskStateShard(true, false);
    public static final WriteMaskStateShard DEPTH_WRITE = new WriteMaskStateShard(false, true);
    public static final LayeringStateShard NO_LAYERING = new LayeringStateShard("no_layering", null, null);
    public static final LayeringStateShard POLYGON_OFFSET_LAYERING = new LayeringStateShard("polygon_offset_layering", null, null);
    public static final LayeringStateShard VIEW_OFFSET_Z_LAYERING = new LayeringStateShard("view_offset_z_layering", null, null);
    public static final OutputStateShard MAIN_TARGET = new OutputStateShard("main_target", null, null);
    public static final OutputStateShard OUTLINE_TARGET = new OutputStateShard("outline_target", null, null);
    public static final OutputStateShard TRANSLUCENT_TARGET = new OutputStateShard("translucent_target", null, null);
    public static final OutputStateShard PARTICLES_TARGET = new OutputStateShard("particles_target", null, null);
    public static final OutputStateShard WEATHER_TARGET = new OutputStateShard("weather_target", null, null);
    public static final OutputStateShard CLOUDS_TARGET = new OutputStateShard("clouds_target", null, null);
    public static final OutputStateShard ITEM_ENTITY_TARGET = new OutputStateShard("item_entity_target", null, null);
    public static final LineStateShard DEFAULT_LINE = new LineStateShard(OptionalDouble.empty());
    public static final ColorLogicStateShard NO_COLOR_LOGIC = new ColorLogicStateShard("no_color_logic", null, null);
    public static final ColorLogicStateShard OR_REVERSE_COLOR_LOGIC = new ColorLogicStateShard("or_reverse_color_logic", null, null);

    protected LegacyRenderStateShard(final String name, final Runnable setup, final Runnable clear) {
        this.name = name;
    }

    public void setupRenderState() {
    }

    public void clearRenderState() {
    }

    @Override
    public String toString() {
        return Objects.requireNonNullElse(name, "legacy_render_state");
    }

    public static class TransparencyStateShard extends LegacyRenderStateShard {
        public TransparencyStateShard(final String name, final Runnable setup, final Runnable clear) {
            super(name, setup, clear);
        }
    }

    public static class ShaderStateShard extends LegacyRenderStateShard {
        public ShaderStateShard(final Supplier<LegacyShaderInstance> shader) {
            this();
        }

        public ShaderStateShard() {
            super("shader", null, null);
        }

        @Override
        public String toString() {
            return "legacy_shader";
        }
    }

    public static class EmptyTextureStateShard extends LegacyRenderStateShard {
        public EmptyTextureStateShard(final Runnable setup, final Runnable clear) {
            super("texture", setup, clear);
        }

        EmptyTextureStateShard() {
            super("texture", null, null);
        }

        protected Optional<Identifier> cutoutTexture() {
            return Optional.empty();
        }
    }

    public static class TextureStateShard extends EmptyTextureStateShard {
        public TextureStateShard(final Identifier texture, final boolean blur, final boolean mipmap) {
            super(null, null);
        }

        @Override
        protected Optional<Identifier> cutoutTexture() {
            return Optional.empty();
        }
    }

    public static class TexturingStateShard extends LegacyRenderStateShard {
        public TexturingStateShard(final String name, final Runnable setup, final Runnable clear) {
            super(name, setup, clear);
        }
    }

    public static class LightmapStateShard extends LegacyRenderStateShard {
        public LightmapStateShard(final boolean enabled) {
            super("lightmap", null, null);
        }
    }

    public static class OverlayStateShard extends LegacyRenderStateShard {
        public OverlayStateShard(final boolean enabled) {
            super("overlay", null, null);
        }
    }

    public static class CullStateShard extends LegacyRenderStateShard {
        public CullStateShard(final boolean culling) {
            super("cull", null, null);
        }
    }

    public static class DepthTestStateShard extends LegacyRenderStateShard {
        public DepthTestStateShard(final String name, final int depthFunction) {
            super(name, null, null);
        }
    }

    public static class WriteMaskStateShard extends LegacyRenderStateShard {
        public WriteMaskStateShard(final boolean color, final boolean depth) {
            super("write_mask", null, null);
        }
    }

    public static class LayeringStateShard extends LegacyRenderStateShard {
        public LayeringStateShard(final String name, final Runnable setup, final Runnable clear) {
            super(name, setup, clear);
        }
    }

    public static class OutputStateShard extends LegacyRenderStateShard {
        public OutputStateShard(final String name, final Runnable setup, final Runnable clear) {
            super(name, setup, clear);
        }
    }

    public static class LineStateShard extends LegacyRenderStateShard {
        public LineStateShard(final OptionalDouble width) {
            super("line", null, null);
        }
    }

    public static class ColorLogicStateShard extends LegacyRenderStateShard {
        public ColorLogicStateShard(final String name, final Runnable setup, final Runnable clear) {
            super(name, setup, clear);
        }
    }
}
