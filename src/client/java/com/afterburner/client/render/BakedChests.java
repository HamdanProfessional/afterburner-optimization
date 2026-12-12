package com.afterburner.client.render;

import com.afterburner.Features;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.client.model.geom.ModelLayerLocation;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.BellRenderer;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.DecoratedPotPatterns;
import java.util.Optional;
import net.minecraft.client.model.object.bell.BellModel;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class BakedChests {
	public static final boolean ENABLED = Features.BAKED_CHESTS.enabled();
	private static final Vector3fc LIGHT_0 = new Vector3f(0.2f, 1.0f, -0.7f).normalize();
	private static final Vector3fc LIGHT_1 = new Vector3f(-0.2f, 1.0f, 0.7f).normalize();
	private static final Vector3fc NETHER_LIGHT_1 = new Vector3f(-0.2f, -1.0f, 0.7f).normalize();
	private static final Map<Integer, Long> BREAKING = new ConcurrentHashMap<>();
	private static volatile @Nullable Models models;

	private BakedChests() {
	}

	public interface Lid {
		boolean afterburner$still();
	}

	public interface Chest {
		Lid afterburner$lid();

		boolean afterburner$drawn();

		void afterburner$setDrawn(boolean drawn);
	}

	private record Models(EntityModelSet from, Map<ChestType, ModelPart> chests, ModelPart shulkerBox, ModelPart bell, ModelPart potBase, ModelPart potSides) {
	}

	public static boolean bake(BlockEntity be, RenderSectionRegion region, Supplier<BufferBuilder> layer) {
		if (!(be instanceof Chest chest) || TerrainExtras.active()) return false;
		try {
			BlockPos pos = be.getBlockPos();
			if (!still(chest, pos)) return false;
			Minecraft mc = Minecraft.getInstance();
			var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(be);
			if (renderer == null) return false;
			Models m = models();
			BlockState state = be.getBlockState();
			int light = LevelRenderer.getLightColor(region, pos);
			Material id;
			ModelPart part;
			java.util.function.Consumer<PoseStack> turn;
			ModelPart[] extraParts = null;
			Material[] extraIds = null;
			if (be instanceof DecoratedPotBlockEntity pot) {
				if (renderer.getClass() != DecoratedPotRenderer.class) return false;
				id = Sheets.DECORATED_POT_BASE;
				part = m.potBase;
				Direction facing = pot.getDirection();
				turn = p -> {
					p.translate(0.5f, 0.0f, 0.5f);
					p.mulPose(Axis.YP.rotationDegrees(180.0f - facing.toYRot()));
					p.translate(-0.5f, 0.0f, -0.5f);
				};
				PotDecorations d = pot.getDecorations();
				extraParts = new ModelPart[] {m.potSides.getChild("front"), m.potSides.getChild("back"), m.potSides.getChild("left"), m.potSides.getChild("right")};
				extraIds = new Material[] {side(d.front()), side(d.back()), side(d.left()), side(d.right())};
			} else if (be instanceof BellBlockEntity) {
				if (renderer.getClass() != BellRenderer.class) return false;
				id = BellRenderer.BELL_TEXTURE;
				part = m.bell;
				turn = null;
			} else if (be instanceof ShulkerBoxBlockEntity box) {
				if (renderer.getClass() != ShulkerBoxRenderer.class) return false;
				id = box.getColor() == null ? Sheets.DEFAULT_SHULKER_TEXTURE_LOCATION : Sheets.getShulkerBoxMaterial(box.getColor());
				part = m.shulkerBox;
				Direction facing = state.getValueOrElse(ShulkerBoxBlock.FACING, Direction.UP);
				turn = p -> {
					p.translate(0.5f, 0.5f, 0.5f);
					p.scale(0.9995f, 0.9995f, 0.9995f);
					p.mulPose(facing.getRotation());
					p.scale(1.0f, -1.0f, -1.0f);
					p.translate(0.0f, -1.0f, 0.0f);
				};
			} else {
				if (renderer.getClass() != ChestRenderer.class || !state.hasProperty(HorizontalDirectionalBlock.FACING)) return false;
				ChestType type = state.hasProperty(ChestBlock.TYPE) ? state.getValue(ChestBlock.TYPE) : ChestType.SINGLE;
				if (type != ChestType.SINGLE) {
					BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
					if (region.getBlockEntity(other) instanceof Chest half) {
						if (!still(half, other)) return false;
						light = maxLight(light, LevelRenderer.getLightColor(region, other));
					}
				}
				id = Sheets.chooseMaterial(material(be, ChestRenderer.xmasTextures()), type);
				part = m.chests.get(type);
				float angle = state.getValue(HorizontalDirectionalBlock.FACING).toYRot();
				turn = p -> {
					p.translate(0.5f, 0.5f, 0.5f);
					p.mulPose(Axis.YP.rotationDegrees(-angle));
					p.translate(-0.5f, -0.5f, -0.5f);
				};
			}
			var atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
			TextureAtlasSprite sprite = atlas.getSprite(id.texture());
			if (sprite == atlas.missingSprite() || part == null) return false;
			PoseStack pose = new PoseStack();
			pose.translate(SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()));
			if (turn != null) turn.accept(pose);
			ClientLevel level = mc.level;
			if (level == null) return false;
			boolean nether = level.dimensionType().cardinalLightType() == DimensionType.CardinalLightType.NETHER;
			Vector3fc light1 = nether ? NETHER_LIGHT_1 : LIGHT_1;
			TextureAtlasSprite[] extraSprites = null;
			if (extraIds != null) {
				extraSprites = new TextureAtlasSprite[extraIds.length];
				for (int i = 0; i < extraIds.length; i++) {
					extraSprites[i] = atlas.getSprite(extraIds[i].texture());
					if (extraSprites[i] == atlas.missingSprite()) return false;
				}
			}
			part.render(pose, new Shaded(layer.get(), sprite, light1), light, OverlayTexture.NO_OVERLAY, -1);
			if (extraParts != null)
				for (int i = 0; i < extraParts.length; i++)
					extraParts[i].render(pose, new Shaded(layer.get(), extraSprites[i], light1), light, OverlayTexture.NO_OVERLAY, -1);
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static ModelLayerLocation layer(ChestType type) {
		return switch (type) {
			case SINGLE -> ModelLayers.CHEST;
			case LEFT -> ModelLayers.DOUBLE_CHEST_LEFT;
			case RIGHT -> ModelLayers.DOUBLE_CHEST_RIGHT;
		};
	}

	private static ChestRenderState.ChestMaterialType material(BlockEntity be, boolean xmas) {
		if (be instanceof EnderChestBlockEntity) return ChestRenderState.ChestMaterialType.ENDER_CHEST;
		if (xmas) return ChestRenderState.ChestMaterialType.CHRISTMAS;
		if (be instanceof TrappedChestBlockEntity) return ChestRenderState.ChestMaterialType.TRAPPED;
		if (be.getBlockState().getBlock() instanceof CopperChestBlock copper) {
			return switch (copper.getState()) {
				case UNAFFECTED -> ChestRenderState.ChestMaterialType.COPPER_UNAFFECTED;
				case EXPOSED -> ChestRenderState.ChestMaterialType.COPPER_EXPOSED;
				case WEATHERED -> ChestRenderState.ChestMaterialType.COPPER_WEATHERED;
				case OXIDIZED -> ChestRenderState.ChestMaterialType.COPPER_OXIDIZED;
			};
		}
		return ChestRenderState.ChestMaterialType.REGULAR;
	}

	private static int maxLight(int a, int b) {
		return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
	}

	private static boolean still(Chest chest, BlockPos pos) {
		return chest.afterburner$lid().afterburner$still() && !BREAKING.containsValue(pos.asLong());
	}

	private static Models models() {
		EntityModelSet set = Minecraft.getInstance().getEntityModels();
		Models m = models;
		if (m == null || m.from != set) {
			synchronized (BakedChests.class) {
				m = models;
				if (m == null || m.from != set) {
					Map<ChestType, ModelPart> chests = new EnumMap<>(ChestType.class);
					for (ChestType t : ChestType.values()) {
						ChestModel model = new ChestModel(set.bakeLayer(layer(t)));
						model.setupAnim(0.0f);
						chests.put(t, model.root());
					}
					ModelPart box = set.bakeLayer(ModelLayers.SHULKER_BOX);
					ModelPart lid = box.getChild("lid");
					lid.setPos(0.0f, 24.0f, 0.0f);
					lid.yRot = 0.0f;
					BellModel bell = new BellModel(set.bakeLayer(ModelLayers.BELL));
					bell.setupAnim(new BellModel.State(0.0f, null));
					models = m = new Models(set, chests, box, bell.root(), set.bakeLayer(ModelLayers.DECORATED_POT_BASE), set.bakeLayer(ModelLayers.DECORATED_POT_SIDES));
				}
			}
		}
		return m;
	}

	public static void sync(BlockEntity chest) {
		Level level = chest.getLevel();
		if (!(level instanceof ClientLevel client)) return;
		BlockPos pos = chest.getBlockPos();
		if (!(chest instanceof Chest c)) return;
		boolean drawn = !still(c, pos);
		if (c.afterburner$drawn() == drawn) return;
		c.afterburner$setDrawn(drawn);
		dirty(client, pos);
		BlockState state = chest.getBlockState();
		if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
			dirty(client, pos.relative(ChestBlock.getConnectedDirection(state)));
	}

	public static void breaking(ClientLevel level, int breaker, BlockPos pos, int progress) {
		Long was = progress >= 0 && progress < 10 ? BREAKING.put(breaker, pos.asLong()) : BREAKING.remove(breaker);
		if (was != null && was != pos.asLong()) check(level, BlockPos.of(was));
		check(level, pos);
	}

	private static void check(ClientLevel level, BlockPos pos) {
		BlockEntity be = level.getBlockEntity(pos);
		if (be != null) sync(be);
	}

	private static Material side(Optional<Item> item) {
		if (item.isPresent()) {
			Material material = Sheets.getDecoratedPotMaterial(DecoratedPotPatterns.getPatternFromItem(item.get()));
			if (material != null) return material;
		}
		return Sheets.DECORATED_POT_SIDE;
	}

	public static void changed(BlockEntity be) {
		if (be.getLevel() instanceof ClientLevel client && be instanceof Chest c && !c.afterburner$drawn()) dirty(client, be.getBlockPos());
	}

	private static void dirty(ClientLevel level, BlockPos pos) {
		int x = SectionPos.blockToSectionCoord(pos.getX()), y = SectionPos.blockToSectionCoord(pos.getY()), z = SectionPos.blockToSectionCoord(pos.getZ());
		level.setSectionRangeDirty(x, y, z, x, y, z);
	}

	private static final class Shaded implements VertexConsumer {
		private final BufferBuilder target;
		private final TextureAtlasSprite sprite;
		private final Vector3fc light1;
		private final float nudgeU, nudgeV;
		private final float[] quad = new float[4 * 11];
		private int count;

		Shaded(BufferBuilder target, TextureAtlasSprite sprite, Vector3fc light1) {
			this.target = target;
			this.sprite = sprite;
			this.light1 = light1;
			nudgeU = 0.05f / sprite.contents().width();
			nudgeV = 0.05f / sprite.contents().height();
		}

		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			float[] q = quad;
			int o = count * 11;
			q[o] = x;
			q[o + 1] = y;
			q[o + 2] = z;
			q[o + 3] = Float.intBitsToFloat(color);
			q[o + 4] = u;
			q[o + 5] = v;
			q[o + 6] = Float.intBitsToFloat(overlay);
			q[o + 7] = Float.intBitsToFloat(light);
			q[o + 8] = nx;
			q[o + 9] = ny;
			q[o + 10] = nz;
			if (++count < 4) return;
			count = 0;
			float cu = (q[4] + q[15] + q[26] + q[37]) * 0.25f, cv = (q[5] + q[16] + q[27] + q[38]) * 0.25f;
			for (int i = 0; i < 44; i += 11) {
				float fu = q[i + 4] + Math.signum(cu - q[i + 4]) * nudgeU, fv = q[i + 5] + Math.signum(cv - q[i + 5]) * nudgeV;
				float fx = q[i + 8], fy = q[i + 9], fz = q[i + 10];
				float d0 = Math.max(0.0f, LIGHT_0.x() * fx + LIGHT_0.y() * fy + LIGHT_0.z() * fz);
				float d1 = Math.max(0.0f, light1.x() * fx + light1.y() * fy + light1.z() * fz);
				float shade = Math.min(1.0f, (d0 + d1) * 0.6f + 0.4f);
				int c = Float.floatToRawIntBits(q[i + 3]);
				int r = Math.round((c >> 16 & 0xFF) * shade), g = Math.round((c >> 8 & 0xFF) * shade), b = Math.round((c & 0xFF) * shade);
				target.addVertex(q[i], q[i + 1], q[i + 2], c & 0xFF000000 | r << 16 | g << 8 | b, sprite.getU(fu), sprite.getV(fv),
						Float.floatToRawIntBits(q[i + 6]), Float.floatToRawIntBits(q[i + 7]), fx, fy, fz);
			}
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setColor(int color) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			throw new UnsupportedOperationException();
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			throw new UnsupportedOperationException();
		}
	}
}
