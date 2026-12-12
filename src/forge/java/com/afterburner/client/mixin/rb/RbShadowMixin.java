package com.afterburner.client.mixin.rb;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.CheckCounter;
import com.afterburner.client.render.ParticleCulling;
import com.afterburner.client.render.ShadowCells;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderer.class)
public abstract class RbShadowMixin<T extends Entity, S extends EntityRenderState> {
	@Unique
	private static final boolean afterburner$CHECK = Boolean.getBoolean("afterburner.checkEntityShadows");
	@Unique
	private static final CheckCounter afterburner$COUNTER = new CheckCounter("entityShadows");

	@Shadow
	protected abstract float getShadowRadius(S state);

	@Shadow
	protected abstract float getShadowStrength(S state);

	@WrapMethod(method = "extractShadow")
	private void afterburner$extractShadow(S state, Minecraft minecraft, Level level, Operation<Void> original) {
		if (MixinFailures.failed(Features.ENTITY_SHADOW_CACHE) || MixinFailures.failed(Features.FAST_PARTICLES) || !(level instanceof ClientLevel)) {
			original.call(state, minecraft, level);
			return;
		}
		afterburner$cached(state, minecraft, level);
		if (!afterburner$CHECK) return;
		List<EntityRenderState.ShadowPiece> mine = new ArrayList<>(state.shadowPieces);
		float mineRadius = state.shadowRadius;
		original.call(state, minecraft, level);
		boolean same = mineRadius == state.shadowRadius && mine.equals(state.shadowPieces);
		if (same) afterburner$COUNTER.same();
		else afterburner$COUNTER.differs(() -> "entity at " + state.x + "," + state.y + "," + state.z + " radius " + mineRadius + "/" + state.shadowRadius
				+ " pieces cached " + mine.size() + " game " + state.shadowPieces.size() + " first cached " + (mine.isEmpty() ? "-" : mine.get(0))
				+ " first game " + (state.shadowPieces.isEmpty() ? "-" : state.shadowPieces.get(0)));
	}

	@Unique
	private void afterburner$cached(S state, Minecraft minecraft, Level level) {
		state.shadowPieces.clear();
		if (minecraft.options.entityShadows().get() && !state.isInvisible) {
			float shadowRadius = Math.min(this.getShadowRadius(state), 32.0F);
			state.shadowRadius = shadowRadius;
			if (shadowRadius > 0.0F) {
				double distSq = state.distanceToCameraSq;
				float strength = this.getShadowStrength(state);
				float pow = (float) ((1.0 - distSq / 256.0) * strength);
				if (pow > 0.0F) {
					int x0 = Mth.floor(state.x - shadowRadius);
					int x1 = Mth.floor(state.x + shadowRadius);
					int z0 = Mth.floor(state.z - shadowRadius);
					int z1 = Mth.floor(state.z + shadowRadius);
					float depth = Math.min(pow / 0.5F - 1.0F, shadowRadius);
					int y0 = Mth.floor(state.y - depth);
					int y1 = Mth.floor(state.y);
					int sky = level.getSkyDarken();
					int epoch = ParticleCulling.lightEpoch;
					ShadowCells cells = ShadowCells.slot(x0, x1, z0, z1, y1);
					if (!cells.valid(level, epoch, sky, x0, x1, z0, z1, y0, y1)) {
						float maxPow = (float) (1.0 * strength);
						float maxDepth = Math.min(maxPow / 0.5F - 1.0F, shadowRadius);
						int yLo = Math.min(Mth.floor(state.y - maxDepth), y0);
						afterburner$scan(cells, level, epoch, sky, x0, x1, z0, z1, yLo, y1);
					}
					List<EntityRenderState.ShadowPiece> out = state.shadowPieces;
					cells.emit(state.x, state.y, state.z, pow, y0,
							(rx, ry, rz, shape, alpha) -> out.add(new EntityRenderState.ShadowPiece(rx, ry, rz, (VoxelShape) shape, alpha)));
				}
			}
		} else {
			state.shadowRadius = 0.0F;
		}
	}

	@Unique
	private static void afterburner$scan(ShadowCells cells, Level level, int epoch, int sky, int x0, int x1, int z0, int z1, int yLo, int y1) {
		cells.begin(level, epoch, sky, x0, x1, z0, z1, yLo, y1, b -> LightTexture.getBrightness(level.dimensionType(), b));
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++) {
				pos.set(x, 0, z);
				ChunkAccess chunk = level.getChunk(pos);
				for (int y = yLo; y <= y1; y++) {
					pos.setY(y);
					below.set(pos).move(0, -1, 0);
					BlockState belowState = chunk.getBlockState(below);
					if (belowState.getRenderShape() != RenderShape.INVISIBLE) {
						int brightness = level.getMaxLocalRawBrightness(pos);
						if (brightness > 3 && belowState.isCollisionShapeFullBlock(chunk, below)) {
							VoxelShape shape = belowState.getShape(chunk, below);
							if (!shape.isEmpty()) cells.add(y, brightness, shape);
						}
					}
				}
				cells.endColumn();
			}
		}
	}
}
