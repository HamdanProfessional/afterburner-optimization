package com.afterburner.dev;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.zip.Deflater;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockHopper;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.BlockRedstoneRepeater;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.monster.EntityHusk;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NettyCompressionDecoder;
import net.minecraft.network.NettyCompressionEncoder;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class DevLab {
	private static final Logger LOGGER = LogManager.getLogger("AfterburnerDev");

	private BlockPos origin;
	private int built = -1;
	private Template firstIgloo;
	private EntityMinecartChest cart;
	private MapGenStructure[] structures;
	private final Random lookups = new Random(7);
	private long lookupsDone, lookupsInside;

	void tick(MinecraftServer server, WorldServer world, BlockPos player, int tick) {
		if (built < 0 && tick >= 100) {
			built = tick;
			origin = new BlockPos(player.getX() - 8, player.getY(), player.getZ() + 6);
			build(world);
			for (net.minecraft.entity.player.EntityPlayerMP p : server.getPlayerList().getPlayers()) {
				p.connection.setPlayerLocation(p.posX, p.posY, p.posZ, 0.0F, 20.0F);
			}
			checkGameRules(world);
			checkCompression();
			firstIgloo = world.getStructureTemplateManager().getTemplate(server, new ResourceLocation("igloo/igloo_top"));
			LOGGER.info("Dev lab: built at {}; igloo/igloo_top has size {}", origin, firstIgloo.getSize());
		}
		if (built < 0) return;
		int since = tick - built;
		if (since == 4) world.setBlockToAir(origin.add(-1, 1, 0));
		if (since == 2 * 20 * 30) checkTemplates(server, world);
		if (since % 400 == 10) {
			if (cart != null) cart.setDead();
			cart = new EntityMinecartChest(world, origin.getX() + 20.5, origin.getY() + 3, origin.getZ() + 2.5);
			for (int slot = 0; slot < 6; slot++) cart.setInventorySlotContents(slot, new ItemStack(Blocks.DIRT, 16));
			world.spawnEntity(cart);
		}
		if (since % 40 == 20) {
			EntityItem item = new EntityItem(world, origin.getX() + 7.5, origin.getY() + 3, origin.getZ() + 8.5, new ItemStack(Blocks.SAND));
			world.spawnEntity(item);
		}
		if (since == 1000) {
			BlockPos pen = origin.add(12, 1, 13);
			net.minecraft.item.ItemDoor.placeDoor(world, pen.add(4, 0, 8), EnumFacing.NORTH, Blocks.OAK_DOOR, false);
			world.setBlockState(pen.add(0, -1, 8), Blocks.FARMLAND.getDefaultState());
			world.setBlockState(pen.add(0, 0, 8), Blocks.WHEAT.getDefaultState());
		}
		BlockPos ledge = origin.add(4, 8, -10);
		if (since == 30) {
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 3; z++) {
					world.setBlockState(ledge.add(x, -1, z), x == 2 && z == 1 ? Blocks.AIR.getDefaultState() : Blocks.STONE.getDefaultState(), 2);
					world.setBlockState(ledge.add(x, 0, z), x == -1 && z != 0 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
				}
			}
		}
		if (since % 600 == 40) world.setBlockState(ledge.add(-2, 0, 0), Blocks.WATER.getDefaultState());
		if (since % 600 == 340) world.setBlockToAir(ledge.add(-2, 0, 0));
		lookUpStructures(world);
	}

	private void lookUpStructures(WorldServer world) {
		if (structures == null) {
			java.util.List<MapGenStructure> found = new java.util.ArrayList<>();
			IChunkGenerator generator = world.getChunkProvider().chunkGenerator;
			for (Class<?> c = generator.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
				for (java.lang.reflect.Field field : c.getDeclaredFields()) {
					if (!MapGenStructure.class.isAssignableFrom(field.getType())) continue;
					try {
						field.setAccessible(true);
						Object value = field.get(generator);
						if (value != null) found.add((MapGenStructure) value);
					} catch (ReflectiveOperationException e) {
						LOGGER.warn("Dev lab: can't read {}", field, e);
					}
				}
			}
			structures = found.toArray(new MapGenStructure[0]);
			LOGGER.info("Dev lab: {} structure kinds to look up", structures.length);
		}
		IChunkGenerator generator = world.getChunkProvider().chunkGenerator;
		for (int i = 0; i < 64; i++) {
			BlockPos p = origin.add(lookups.nextInt(320) - 160, lookups.nextInt(76) + 4 - origin.getY(), lookups.nextInt(320) - 160);
			for (MapGenStructure structure : structures) {
				lookupsDone++;
				if (structure.isInsideStructure(p)) lookupsInside++;
				if (structure.isPositionInStructure(world, p)) lookupsInside++;
			}
			generator.getPossibleCreatures(EnumCreatureType.MONSTER, p);
		}
		if (lookupsDone % 200_000 < 64 * structures.length) LOGGER.info("Dev lab: {} structure lookups, {} inside", lookupsDone * 2, lookupsInside);
	}

	private void build(WorldServer world) {
		BlockPos o = origin;
		for (int x = -3; x < 24; x++) {
			for (int z = -3; z < 25; z++) {
				world.setBlockState(o.add(x, 0, z), Blocks.STONE.getDefaultState(), 2);
				for (int y = 1; y < 7; y++) world.setBlockState(o.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
			}
		}
		IBlockState dust = Blocks.REDSTONE_WIRE.getDefaultState();
		IBlockState repeater = Blocks.UNPOWERED_REPEATER.getDefaultState().withProperty(BlockRedstoneRepeater.DELAY, 4);
		BlockPos c = o.add(0, 1, 0);
		world.setBlockState(c, dust);
		world.setBlockState(c.add(1, 0, 0), repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.WEST));
		world.setBlockState(c.add(2, 0, 0), dust);
		world.setBlockState(c.add(2, 0, 1), repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.NORTH));
		world.setBlockState(c.add(2, 0, 2), dust);
		world.setBlockState(c.add(1, 0, 2), repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.EAST));
		world.setBlockState(c.add(0, 0, 2), dust);
		world.setBlockState(c.add(0, 0, 1), repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.SOUTH));
		world.setBlockState(c.add(-1, 0, 0), Blocks.REDSTONE_BLOCK.getDefaultState());
		BlockPos w = c.add(3, 0, 2);
		world.setBlockState(w, repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.WEST).withProperty(BlockRedstoneRepeater.DELAY, 1));
		for (int i = 1; i < 16; i++) {
			BlockPos p = w.add(i, i >= 8 ? 1 : 0, 0);
			if (i >= 8) world.setBlockState(p.down(), Blocks.STONE.getDefaultState());
			world.setBlockState(p, dust);
			if (i % 3 == 0) world.setBlockState(p.north(), Blocks.STONE.getDefaultState());
			if (i % 4 == 1) {
				if (i >= 8) {
					for (int k = 1; k <= 3; k++) world.setBlockState(p.south(k).down(), Blocks.STONE.getDefaultState());
				}
				world.setBlockState(p.south(), dust);
				world.setBlockState(p.south(2), dust);
				world.setBlockState(p.south(3), Blocks.STICKY_PISTON.getDefaultState().withProperty(BlockPistonBase.FACING, EnumFacing.UP));
				world.setBlockState(p.south(3).up(), Blocks.PLANKS.getDefaultState());
			}
		}
		BlockPos h = o.add(4, 1, 8);
		world.setBlockState(h.up(), Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, EnumFacing.NORTH));
		fill(world.getTileEntity(h.up()), 27 * 48);
		for (int i = 0; i < 6; i++) {
			BlockPos p = h.add(i, 0, 0);
			world.setBlockState(p, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, i < 5 ? EnumFacing.EAST : EnumFacing.DOWN));
			IBlockState comparator = Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockRedstoneComparator.FACING, EnumFacing.NORTH)
					.withProperty(BlockRedstoneComparator.MODE, i % 2 == 0 ? BlockRedstoneComparator.Mode.SUBTRACT : BlockRedstoneComparator.Mode.COMPARE);
			world.setBlockState(p.south(), comparator);
			world.setBlockState(p.south(2), dust);
		}
		world.setBlockState(h.add(5, -1, 0), Blocks.CHEST.getDefaultState());
		world.setBlockState(h.add(-1, 0, 1), repeater.withProperty(BlockRedstoneRepeater.FACING, EnumFacing.WEST).withProperty(BlockRedstoneRepeater.DELAY, 1));
		world.setBlockState(h.add(-2, 0, 1), dust);
		for (int z = 3; z < 8; z++) world.setBlockState(o.add(2, 1, z), dust);
		world.setBlockState(o.add(2, 1, 8), dust);
		world.setBlockState(o.add(2, 1, 9), dust);
		BlockPos f = o.add(14, 1, 10);
		world.setBlockState(f, Blocks.UNPOWERED_COMPARATOR.getDefaultState().withProperty(BlockRedstoneComparator.FACING, EnumFacing.NORTH));
		world.setBlockState(f.north(), Blocks.STONE.getDefaultState());
		world.setBlockState(f.south(), dust);
		EntityItemFrame frame = new EntityItemFrame(world, f.north(), EnumFacing.NORTH);
		frame.setDisplayedItem(new ItemStack(Items.DIAMOND));
		if (frame.onValidSurface()) world.spawnEntity(frame);
		for (int i = 0; i < 3; i++) {
			BlockPos s = o.add(6 + i * 2, 1, -2);
			world.setBlockState(s, Blocks.STANDING_SIGN.getDefaultState().withProperty(BlockStandingSign.ROTATION, 8));
			TileEntity te = world.getTileEntity(s);
			if (te instanceof TileEntitySign) {
				TileEntitySign sign = (TileEntitySign) te;
				sign.signText[0] = new TextComponentString(i == 0 ? "Afterburner" : "");
				sign.signText[1] = new TextComponentString("");
				sign.signText[2] = new TextComponentString(i == 1 ? "sign test" : "");
				sign.signText[3] = new TextComponentString(i == 2 ? "1.12.2" : "");
				sign.markDirty();
				IBlockState state = world.getBlockState(s);
				world.notifyBlockUpdate(s, state, state, 3);
			}
		}
		BlockPos pen = o.add(12, 1, 13);
		for (int x = -1; x <= 5; x++) {
			for (int z = -1; z <= 9; z++) {
				if (x == -1 || x == 5 || z == -1 || z == 9) {
					for (int y = 0; y < 3; y++) world.setBlockState(pen.add(x, y, z), Blocks.COBBLESTONE_WALL.getDefaultState());
				}
			}
		}
		Random random = new Random(5);
		for (int i = 0; i < 8; i++) spawn(world, new EntityHusk(world), pen.add(random.nextInt(5), 0, random.nextInt(4)));
		for (int i = 0; i < 8; i++) spawn(world, new EntityVillager(world), pen.add(random.nextInt(5), 0, 5 + random.nextInt(4)));
		for (int i = 0; i < 2; i++) spawn(world, new EntityIronGolem(world), pen.add(2, 0, 4));
		BlockPos sheep = o.add(-2, 1, 12);
		for (int x = -1; x <= 3; x++) {
			for (int z = -1; z <= 3; z++) {
				if (x == -1 || x == 3 || z == -1 || z == 3) world.setBlockState(sheep.add(x, 0, z), Blocks.OAK_FENCE.getDefaultState());
			}
		}
		for (int i = 0; i < 14; i++) spawn(world, new EntitySheep(world), sheep.add(random.nextInt(3), 0, random.nextInt(3)));
		for (int i = 0; i < 3; i++) spawn(world, new net.minecraft.entity.passive.EntityRabbit(world), sheep.add(random.nextInt(3), 0, random.nextInt(3)));
		net.minecraft.entity.passive.EntityOcelot cat = new net.minecraft.entity.passive.EntityOcelot(world);
		cat.setTamed(true);
		cat.setOwnerId(java.util.UUID.nameUUIDFromBytes(new byte[] {1}));
		cat.setTameSkin(1);
		spawn(world, cat, pen.add(2, 0, 6));
		world.setBlockState(pen.add(3, -1, 1), Blocks.SAND.getDefaultState(), 2);
		world.setBlockState(pen.add(3, 0, 1), Blocks.CACTUS.getDefaultState(), 2);
		world.setBlockState(pen.add(1, -1, 7), Blocks.NETHERRACK.getDefaultState(), 2);
		world.setBlockState(pen.add(1, 0, 7), Blocks.FIRE.getDefaultState(), 2);
		world.setBlockState(sheep.add(1, -1, 1), Blocks.WATER.getDefaultState(), 2);
		world.spawnEntity(new EntityBoat(world, pen.getX() + 2.5, pen.getY(), pen.getZ() + 2.5));
		BlockPos ch = o.add(20, 1, 2);
		world.setBlockState(ch, Blocks.CHEST.getDefaultState());
		world.setBlockState(ch.up(), Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.DOWN));
		spawnItem(world, o.add(22, 1, 22), Blocks.STONE);
		spawnItem(world, o.add(22, 1, 18), Blocks.DIRT);
		spawnItem(world, o.add(22, 1, 18), Blocks.GRAVEL);
	}

	private static void spawnItem(WorldServer world, BlockPos at, net.minecraft.block.Block block) {
		EntityItem item = new EntityItem(world, at.getX() + 0.5, at.getY() + 0.2, at.getZ() + 0.5, new ItemStack(block));
		item.motionX = item.motionY = item.motionZ = 0;
		world.spawnEntity(item);
	}

	private static void spawn(WorldServer world, EntityLiving mob, BlockPos at) {
		mob.setLocationAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
		mob.enablePersistence();
		mob.onInitialSpawn(world.getDifficultyForLocation(at), null);
		world.spawnEntity(mob);
	}

	private static void fill(TileEntity te, int items) {
		if (!(te instanceof TileEntityChest)) return;
		TileEntityChest chest = (TileEntityChest) te;
		for (int slot = 0; slot < chest.getSizeInventory() && items > 0; slot++) {
			int n = Math.min(64, items);
			chest.setInventorySlotContents(slot, new ItemStack(Blocks.COBBLESTONE, n));
			items -= n;
		}
	}

	private static void checkGameRules(WorldServer world) {
		GameRules rules = world.getGameRules();
		boolean ok = true;
		rules.setOrCreateGameRule("abDevRule", "7");
		ok &= rules.getInt("abDevRule") == 7 && "7".equals(rules.getString("abDevRule"));
		rules.setOrCreateGameRule("abDevRule", "9");
		ok &= rules.getInt("abDevRule") == 9;
		boolean loot = rules.getBoolean("doMobLoot");
		rules.setOrCreateGameRule("doMobLoot", String.valueOf(!loot));
		ok &= rules.getBoolean("doMobLoot") == !loot;
		rules.setOrCreateGameRule("doMobLoot", String.valueOf(loot));
		ok &= rules.getBoolean("doMobLoot") == loot && rules.getInt("randomTickSpeed") == 3 && !rules.getBoolean("noSuchRule")
				&& "".equals(rules.getString("noSuchRule"));
		LOGGER.info("Dev lab: game rules check {}", ok ? "ok" : "FAILED");
	}

	private static void checkCompression() {
		int level = Math.max(1, Math.min(9, Integer.getInteger("afterburner.compressionLevel", 4)));
		boolean ours = !"false".equals(System.getProperty("afterburner.dev.expectFastCompression"));
		Random random = new Random(11);
		int good = 0, bad = 0;
		EmbeddedChannel encode = new EmbeddedChannel(new NettyCompressionEncoder(256));
		EmbeddedChannel decode = new EmbeddedChannel(new NettyCompressionDecoder(256));
		for (int i = 0; i < 200; i++) {
			int size = i % 5 == 0 ? random.nextInt(256) : 256 + random.nextInt(i % 7 == 0 ? 1_500_000 : 40_000);
			byte[] data = new byte[size];
			for (int j = 0; j < size; ) {
				int run = 1 + random.nextInt(50);
				byte b = (byte) random.nextInt(8);
				for (int k = 0; k < run && j < size; k++) data[j++] = b;
			}
			ByteBuf in = i % 2 == 0 ? Unpooled.wrappedBuffer(data) : Unpooled.directBuffer(size).writeBytes(data);
			if (i % 3 == 0 && in.hasArray()) {
				ByteBuf padded = Unpooled.buffer(size + 9).writeZero(9).writeBytes(data);
				padded.readerIndex(9);
				in = padded;
			}
			encode.writeOutbound(in);
			ByteBuf packed = encode.readOutbound();
			byte[] packedBytes = new byte[packed.readableBytes()];
			packed.getBytes(packed.readerIndex(), packedBytes);
			byte[] expected = expected(data, 256, ours ? level : Deflater.DEFAULT_COMPRESSION);
			decode.writeInbound(packed);
			ByteBuf unpacked = decode.readInbound();
			byte[] back = new byte[unpacked.readableBytes()];
			unpacked.readBytes(back);
			unpacked.release();
			if (Arrays.equals(expected, packedBytes) && Arrays.equals(data, back)) good++;
			else bad++;
		}
		encode.finishAndReleaseAll();
		decode.finishAndReleaseAll();
		LOGGER.info("Dev lab: compression check level {}: {} ok, {} bad", ours ? level : -1, good, bad);
	}

	private static byte[] expected(byte[] data, int threshold, int level) {
		ByteBuf out = Unpooled.buffer();
		PacketBuffer packet = new PacketBuffer(out);
		if (data.length < threshold) {
			packet.writeVarInt(0);
			packet.writeBytes(data);
		} else {
			packet.writeVarInt(data.length);
			Deflater deflater = new Deflater(level);
			deflater.setInput(data);
			deflater.finish();
			byte[] buffer = new byte[8192];
			while (!deflater.finished()) packet.writeBytes(buffer, 0, deflater.deflate(buffer));
			deflater.end();
		}
		byte[] bytes = new byte[out.readableBytes()];
		out.readBytes(bytes);
		return bytes;
	}

	@SuppressWarnings("unchecked")
	private void checkTemplates(MinecraftServer server, WorldServer world) {
		TemplateManager manager = world.getStructureTemplateManager();
		try {
			Map<String, Template> map = (Map<String, Template>) net.minecraftforge.fml.common.ObfuscationReflectionHelper
					.findField(TemplateManager.class, "field_186240_a").get(manager);
			boolean heldBefore = map.containsKey("igloo/igloo_top");
			manager.get(server, new ResourceLocation("igloo/igloo_bottom"));
			boolean heldAfter = map.containsKey("igloo/igloo_top");
			Template again = manager.getTemplate(server, new ResourceLocation("igloo/igloo_top"));
			LOGGER.info("Dev lab: templates check: igloo/igloo_top held {} -> {} after the sweep; read again: new object {}, same size {} ({})",
					heldBefore, heldAfter, again != firstIgloo, again.getSize().equals(firstIgloo.getSize()), again.getSize());
		} catch (ReflectiveOperationException e) {
			LOGGER.warn("Dev lab: templates check could not look", e);
		}
	}
}
