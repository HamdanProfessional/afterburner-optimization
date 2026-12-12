package com.afterburner.client.network;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.LinkCodec;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;

public final class ChunkLinkClient {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final String MODE = System.getProperty("afterburner.chunkLinkMode", "");
	private static final boolean CACHE = MODE.isEmpty() && Features.CHUNK_CACHE.enabled();
	private static final String LETTER = MODE.equals("plain") ? "p" : MODE.equals("verify") ? "v" : CACHE ? "c" : "l";
	private static final ResourceLocation HELLO = Afterburner.id(ChunkLink.helloPrefix() + LETTER);
	private static final int MAX_FRAME = 1 << 20;

	public record Frame(ResourceLocation id, byte[] bytes) implements CustomPacketPayload {
		@Override
		public Type<Frame> type() {
			return new Type<>(id);
		}
	}

	public static StreamCodec<FriendlyByteBuf, Frame> codec(ResourceLocation id, int max) {
		return CustomPacketPayload.codec((frame, buffer) -> buffer.writeBytes(frame.bytes), buffer -> {
			int length = buffer.readableBytes();
			if (length > max) throw new IllegalArgumentException(id + " is " + length + " bytes, at most " + max);
			byte[] bytes = new byte[length];
			buffer.readBytes(bytes);
			return new Frame(id, bytes);
		});
	}

	public static boolean isFrame(ResourceLocation id) {
		return id.equals(ChunkLink.CHUNK) || id.equals(ChunkLink.REFERENCE);
	}

	private static final ClientboundLightUpdatePacketData NO_LIGHT = new ClientboundLightUpdatePacketData(
			new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[6])), 0, 0);
	private static ClientLevel manifestFor;

	private ChunkLinkClient() {
	}

	public static void init() {
		if (!Features.CHUNK_LINK.enabled()) return;
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<Frame>(ChunkLink.CHUNK), codec(ChunkLink.CHUNK, MAX_FRAME));
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<Frame>(ChunkLink.REFERENCE), codec(ChunkLink.REFERENCE, MAX_FRAME));
		PayloadTypeRegistry.playC2S().register(new CustomPacketPayload.Type<ChunkLink.Message>(HELLO), ChunkLink.codec(HELLO));
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> hello(client, listener.getConnection()));
		LightCompute.init();
		LOGGER.info("Chunk link is on, asking servers for chunks with hello {}{}", ChunkLink.helloPrefix(), LETTER);
	}

	private static void hello(Minecraft client, Connection connection) {
		if (client.isLocalServer()) return;
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		connection.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(HELLO, new byte[0])));
		LOGGER.info("Sent the chunk link hello");
		manifestFor = null;
		sendManifest(client);
	}

	public static void levelChanged(Minecraft client) {
		if (!client.isLocalServer() && client.getConnection() != null && !MixinFailures.failed(Features.CHUNK_LINK)) sendManifest(client);
	}

	private static void sendManifest(Minecraft client) {
		ClientLevel level = client.level;
		if (!CACHE || level == null || level == manifestFor) return;
		manifestFor = level;
		String server = client.getCurrentServer() != null ? client.getCurrentServer().ip : "unknown";
		ChunkCache.open(client, server, level.dimension().location().toString(), () -> {
			byte[] manifest = ChunkCache.manifest();
			client.execute(() -> {
				ClientPacketListener listener = client.getConnection();
				if (listener != null && client.level == level) {
					listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.MANIFEST, manifest)));
					LOGGER.info("Told the server of {} kept chunks", (manifest.length - 4) / 16);
				}
			});
		});
	}

	public static void handle(Minecraft client, Frame frame) {
		if (frame.id().equals(ChunkLink.CHUNK)) {
			receive(client, frame.bytes(), 0, false);
		} else if (frame.bytes().length == 16) {
			var buffer = Unpooled.wrappedBuffer(frame.bytes());
			reference(client, buffer.readInt(), buffer.readInt(), buffer.readLong());
		}
	}

	private static void reference(Minecraft client, int x, int z, long hash) {
		byte[] blob = ChunkCache.read(x, z, hash);
		if (blob == null || !receive(client, blob, hash, true)) {
			ClientPacketListener listener = client.getConnection();
			if (listener != null) {
				byte[] need = ByteBuffer.allocate(8).putInt(x).putInt(z).array();
				listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.NEED, need)));
			}
		}
	}

	private static boolean receive(Minecraft client, byte[] blob, long expected, boolean fromDisk) {
		ClientPacketListener listener = client.getConnection();
		if (listener == null || client.level == null) return true;
		if (blob.length > ChunkCache.MOST_BYTES) {
			LOGGER.warn("A chunk of the chunk link is {} bytes, ignored", blob.length);
			return !fromDisk;
		}
		try {
			LinkCodec.Unpacked unpacked = LinkCodec.unpack(blob);
			long hash = LinkCodec.hash(unpacked.bytes());
			if (fromDisk && hash != expected) return false;
			RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(unpacked.bytes()), listener.registryAccess());
			int x = buffer.readInt(), z = buffer.readInt();
			ClientboundLevelChunkPacketData chunk = new ClientboundLevelChunkPacketData(buffer, x, z);
			boolean noLight = (unpacked.flags() & LinkCodec.FLAG_NO_LIGHT) != 0, verify = (unpacked.flags() & LinkCodec.FLAG_VERIFY) != 0;
			ClientboundLightUpdatePacketData light = noLight ? NO_LIGHT : new ClientboundLightUpdatePacketData(buffer, x, z);
			ClientLevel level = client.level;
			if (verify) {
				LightCompute.expect(level, x, z, light);
				light = NO_LIGHT;
			}
			RegistryFriendlyByteBuf whole = new RegistryFriendlyByteBuf(Unpooled.buffer(unpacked.bytes().length + 16), listener.registryAccess());
			whole.writeInt(x);
			whole.writeInt(z);
			chunk.write(whole);
			light.write(whole);
			listener.handleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(whole));
			if (noLight || verify) LightCompute.chunkLoaded(level, x, z);
			if (CACHE && noLight && !fromDisk) ChunkCache.store(x, z, hash, blob);
			return true;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read a chunk of the chunk link", e);
			return !fromDisk;
		}
	}
}
