package com.afterburner.client.network;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.LinkCodec;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Arrays;

public final class ChunkLinkClient {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final String MODE = System.getProperty("afterburner.chunkLinkMode", "");
	private static final boolean CACHE = MODE.isEmpty() && Features.CHUNK_CACHE.enabled();
	private static final String LETTER = MODE.equals("plain") ? "p" : MODE.equals("verify") ? "v" : CACHE ? "c" : "l";
	private static final ResourceLocation HELLO = Afterburner.id(ChunkLink.helloPrefix() + LETTER);
	private static final byte[] NO_LIGHT = new byte[6];
	private static ClientLevel manifestFor;

	public record Incoming(ResourceLocation id, byte[] bytes) implements CustomPacketPayload {
		@Override
		public Type<Incoming> type() {
			return new Type<>(id);
		}

		public static StreamCodec<FriendlyByteBuf, Incoming> codec(ResourceLocation id, int most) {
			return CustomPacketPayload.codec((message, buffer) -> buffer.writeBytes(message.bytes), buffer -> {
				int length = buffer.readableBytes();
				if (length > most) throw new IllegalArgumentException(id + " is " + length + " bytes, at most " + most);
				byte[] bytes = new byte[length];
				buffer.readBytes(bytes);
				return new Incoming(id, bytes);
			});
		}
	}

	private ChunkLinkClient() {
	}

	public static void init() {
		if (!Features.CHUNK_LINK.enabled()) return;
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<Incoming>(ChunkLink.CHUNK), Incoming.codec(ChunkLink.CHUNK, 1 << 20));
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<Incoming>(ChunkLink.REFERENCE), Incoming.codec(ChunkLink.REFERENCE, 1 << 20));
		LightCompute.init();
		LOGGER.info("Chunk link is on, asking servers for chunks with hello {}", HELLO);
	}

	public static boolean isIncoming(ResourceLocation id) {
		return id.equals(ChunkLink.CHUNK) || id.equals(ChunkLink.REFERENCE);
	}

	public static void joined(Minecraft client, ClientPacketListener listener) {
		if (client.isLocalServer()) return;
		listener.send(new ServerboundCustomPayloadPacket(new DiscardedPayload(HELLO)));
		LOGGER.info("Sent the chunk link hello");
		manifestFor = null;
		sendManifest(client);
	}

	public static void levelChanged(Minecraft client) {
		if (!client.isLocalServer() && client.getConnection() != null) sendManifest(client);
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

	public static void received(Minecraft client, Incoming message) {
		if (message.id().equals(ChunkLink.CHUNK)) {
			receive(client, message.bytes(), 0, false);
		} else if (message.bytes().length == 16) {
			var buffer = Unpooled.wrappedBuffer(message.bytes());
			reference(client, buffer.readInt(), buffer.readInt(), buffer.readLong());
		}
	}

	private static void reference(Minecraft client, int x, int z, long hash) {
		byte[] blob = ChunkCache.read(x, z, hash);
		if (blob == null || !receive(client, blob, hash, true)) {
			ClientPacketListener listener = client.getConnection();
			if (listener != null) {
				byte[] need = new byte[8];
				var buffer = Unpooled.wrappedBuffer(need);
				buffer.clear();
				buffer.writeInt(x).writeInt(z);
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
			boolean noLight = (unpacked.flags() & LinkCodec.FLAG_NO_LIGHT) != 0, verify = (unpacked.flags() & LinkCodec.FLAG_VERIFY) != 0;
			byte[] bytes = unpacked.bytes();
			ClientLevel level = client.level;
			if (verify) {
				RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), listener.registryAccess());
				int x = buffer.readInt(), z = buffer.readInt();
				new ClientboundLevelChunkPacketData(buffer, x, z);
				int end = buffer.readerIndex();
				LightCompute.expect(level, x, z, new ClientboundLightUpdatePacketData(buffer, x, z));
				bytes = Arrays.copyOf(bytes, end + NO_LIGHT.length);
			} else if (noLight) {
				bytes = Arrays.copyOf(bytes, bytes.length + NO_LIGHT.length);
			}
			RegistryFriendlyByteBuf whole = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), listener.registryAccess());
			ClientboundLevelChunkWithLightPacket packet = ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(whole);
			listener.handleLevelChunkWithLight(packet);
			if (noLight || verify) LightCompute.chunkLoaded(level, packet.getX(), packet.getZ());
			if (CACHE && noLight && !fromDisk) ChunkCache.store(packet.getX(), packet.getZ(), hash, blob);
			return true;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read a chunk of the chunk link", e);
			return !fromDisk;
		}
	}
}
