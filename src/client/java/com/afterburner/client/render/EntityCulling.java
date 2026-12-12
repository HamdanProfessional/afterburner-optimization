package com.afterburner.client.render;

import com.afterburner.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;

public final class EntityCulling {
	public static final boolean ENABLED = Features.ENTITY_CULLING.enabled() && OcclusionCulling.ENABLED;
	static final int BOX_BYTES = 32;
	private static final double MAX_SPEED = 0.5;
	private static final double MAX_MOVE = 0.5;
	private static final int MAX_BOXES = 1 << 16;

	private static boolean picking;
	private static boolean gathering;
	private static double[] boxes = new double[256 * 6];
	private static ByteBuffer boxData = MemoryUtil.memAlloc(256 * BOX_BYTES);
	private static Object[] owners = new Object[256];
	private static double[] positions = new double[256 * 3];
	private static int count;
	public static long culledEntities, culledBlockEntities;
	private static final ClassValue<Double> REACH = new ClassValue<>() {
		@Override
		protected Double computeValue(Class<?> type) {
			return reach(type);
		}
	};

	private EntityCulling() {
	}

	static void gather(boolean occlusion) {
		gathering = ENABLED && occlusion && Features.ENTITY_CULLING.active();
		if (!gathering) clearBoxes();
	}

	public static void picking(boolean picking) {
		EntityCulling.picking = picking;
	}

	public static boolean hide(Entity entity, AABB box, double camX, double camY, double camZ) {
		if (!picking || !gathering || !cullable(entity) || near(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, camX, camY, camZ)) {
			return false;
		}
		add(entity, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, entity.getX(), entity.getY(), entity.getZ());
		OccludedObject o = (OccludedObject) entity;
		boolean hidden = OcclusionCulling.recent(o.afterburner$hiddenAt(), camX, camY, camZ)
				&& o.afterburner$movedSq(entity.getX(), entity.getY(), entity.getZ()) < MAX_MOVE * MAX_MOVE;
		if (hidden && OcclusionCulling.measuring) culledEntities++;
		return hidden;
	}

	private static boolean cullable(Entity entity) {
		if (entity instanceof Player || entity instanceof Display.TextDisplay || entity instanceof FishingHook) return false;
		if (entity.shouldShowName() || Minecraft.getInstance().shouldEntityAppearGlowing(entity)) return false;
		double dx = entity.getX() - entity.xOld, dy = entity.getY() - entity.yOld, dz = entity.getZ() - entity.zOld;
		return dx * dx + dy * dy + dz * dz <= MAX_SPEED * MAX_SPEED;
	}

	public static boolean hide(BlockEntity blockEntity, Vec3 camera, int viewDistance) {
		if (!gathering || viewDistance > 64) return false;
		BlockPos pos = blockEntity.getBlockPos();
		double g = REACH.get(blockEntity.getClass());
		double x0 = pos.getX() - g, y0 = pos.getY() - g, z0 = pos.getZ() - g, x1 = pos.getX() + 1 + g, y1 = pos.getY() + 1 + g, z1 = pos.getZ() + 1 + g;
		if (blockEntity instanceof LidBlockEntity) {
			y1 += 1;
			BlockState state = blockEntity.getBlockState();
			Direction facing = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
			if (facing == null || facing.getAxis() == Direction.Axis.X) {
				z0 -= 0.5;
				z1 += 0.5;
			}
			if (facing == null || facing.getAxis() == Direction.Axis.Z) {
				x0 -= 0.5;
				x1 += 0.5;
			}
		}
		if (near(x0, y0, z0, x1, y1, z1, camera.x, camera.y, camera.z)) return false;
		add(blockEntity, x0, y0, z0, x1, y1, z1, pos.getX(), pos.getY(), pos.getZ());
		boolean hidden = OcclusionCulling.recent(((OccludedObject) blockEntity).afterburner$hiddenAt(), camera.x, camera.y, camera.z);
		if (hidden && OcclusionCulling.measuring) culledBlockEntities++;
		return hidden;
	}

	private static double reach(Class<?> type) {
		if (!type.getName().startsWith("net.minecraft.")) return 1.5;
		if (BannerBlockEntity.class.isAssignableFrom(type) || PistonMovingBlockEntity.class.isAssignableFrom(type)
				|| SkullBlockEntity.class.isAssignableFrom(type) || ShulkerBoxBlockEntity.class.isAssignableFrom(type)
				|| SpawnerBlockEntity.class.isAssignableFrom(type) || TrialSpawnerBlockEntity.class.isAssignableFrom(type)
				|| VaultBlockEntity.class.isAssignableFrom(type)) {
			return 1.0;
		}
		return 0.5;
	}

	private static boolean near(double x0, double y0, double z0, double x1, double y1, double z1, double camX, double camY, double camZ) {
		return camX > x0 - 1 && camX < x1 + 1 && camY > y0 - 1 && camY < y1 + 1 && camZ > z0 - 1 && camZ < z1 + 1;
	}

	private static void add(Object owner, double x0, double y0, double z0, double x1, double y1, double z1, double x, double y, double z) {
		if (count == MAX_BOXES) return;
		if (count == owners.length) {
			owners = Arrays.copyOf(owners, count * 2);
			positions = Arrays.copyOf(positions, count * 6);
			boxes = Arrays.copyOf(boxes, count * 12);
		}
		int b = count * 6;
		boxes[b] = x0;
		boxes[b + 1] = y0;
		boxes[b + 2] = z0;
		boxes[b + 3] = x1;
		boxes[b + 4] = y1;
		boxes[b + 5] = z1;
		owners[count] = owner;
		positions[count * 3] = x;
		positions[count * 3 + 1] = y;
		positions[count * 3 + 2] = z;
		count++;
	}

	static int takeBoxes(double camX, double camY, double camZ) {
		if (count == 0) return 0;
		if (boxData.capacity() < count * BOX_BYTES) {
			MemoryUtil.memFree(boxData);
			boxData = MemoryUtil.memAlloc(Math.max(count * BOX_BYTES, boxData.capacity() * 2));
		}
		for (int i = 0; i < count; i++) {
			int a = i * 6, b = i * BOX_BYTES;
			boxData.putFloat(b, (float) (boxes[a] - camX));
			boxData.putFloat(b + 4, (float) (boxes[a + 1] - camY));
			boxData.putFloat(b + 8, (float) (boxes[a + 2] - camZ));
			boxData.putFloat(b + 12, 0);
			boxData.putFloat(b + 16, (float) (boxes[a + 3] - camX));
			boxData.putFloat(b + 20, (float) (boxes[a + 4] - camY));
			boxData.putFloat(b + 24, (float) (boxes[a + 5] - camZ));
			boxData.putFloat(b + 28, 0);
		}
		return count;
	}

	static void clearBoxes() {
		Arrays.fill(owners, 0, count, null);
		count = 0;
		boxData.clear();
	}

	static ByteBuffer boxData() {
		return boxData;
	}

	static Object[] owners() {
		return owners;
	}

	static double[] positions() {
		return positions;
	}

	public static void resetStats() {
		culledEntities = culledBlockEntities = 0;
	}
}
