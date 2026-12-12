package com.afterburner.client.network;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.LinkCodec;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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

	private static final ClientboundLightUpdatePacketData NO_LIGHT = new ClientboundLightUpdatePacketData(
			new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[6])), 0, 0);
	private static final byte[] NO_LIGHT_BYTES = lightBytes(NO_LIGHT);
	private static ClientLevel manifestFor;

	private ChunkLinkClient() {
	}

	private static byte[] lightBytes(ClientboundLightUpdatePacketData light) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		light.write(buffer);
		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);
		return bytes;
	}

	public static void init() {
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<ChunkLink.Message>(ChunkLink.CHUNK), ChunkLink.codec(ChunkLink.CHUNK));
		PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<ChunkLink.Message>(ChunkLink.REFERENCE), ChunkLink.codec(ChunkLink.REFERENCE));
		ResourceLocation hello = Afterburner.id("hello/" + LinkCodec.VERSION + "/" + SharedConstants.getCurrentVersion().getProtocolVersion() + "/" + LETTER);
		PayloadTypeRegistry.playC2S().register(new CustomPacketPayload.Type<ChunkLink.Message>(hello), ChunkLink.codec(hello));
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			if (client.isLocalServer()) return;
			listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(hello, new byte[0])));
			LOGGER.info("Sent the chunk link hello");
			manifestFor = null;
			sendManifest(client);
		});
		LightCompute.init();
		LOGGER.info("Chunk link is on, asking servers for chunks with hello {}/{}", LinkCodec.VERSION, LETTER);
	}

	public static void levelChanged(Minecraft client) {
		if (!client.isLocalServer() && client.getConnection() != null) sendManifest(client);
	}

	public static void incoming(ChunkLink.Message message) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (message.id().equals(ChunkLink.CHUNK)) {
				receive(client, message.bytes(), 0, false);
			} else if (message.bytes().length == 16) {
				FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(message.bytes()));
				reference(client, buffer.readInt(), buffer.readInt(), buffer.readLong());
			}
		});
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

	private static void reference(Minecraft client, int x, int z, long hash) {
		byte[] blob = ChunkCache.read(x, z, hash);
		if (blob == null || !receive(client, blob, hash, true)) {
			ClientPacketListener listener = client.getConnection();
			if (listener != null) {
				FriendlyByteBuf need = new FriendlyByteBuf(Unpooled.buffer(8));
				need.writeInt(x).writeInt(z);
				byte[] bytes = new byte[8];
				need.readBytes(bytes);
				listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.NEED, bytes)));
			}
		}
	}

	private static ClientboundLevelChunkWithLightPacket decode(byte[] bytes, ClientPacketListener listener) {
		return ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), listener.registryAccess()));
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
			byte[] bytes = unpacked.bytes();
			if (bytes.length < 8) throw new IOException("short chunk");
			FriendlyByteBuf head = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
			int x = head.readInt(), z = head.readInt();
			boolean noLight = (unpacked.flags() & LinkCodec.FLAG_NO_LIGHT) != 0, verify = (unpacked.flags() & LinkCodec.FLAG_VERIFY) != 0;
			ClientLevel level = client.level;
			ClientboundLevelChunkWithLightPacket packet;
			if (noLight) {
				byte[] whole = Arrays.copyOf(bytes, bytes.length + NO_LIGHT_BYTES.length);
				System.arraycopy(NO_LIGHT_BYTES, 0, whole, bytes.length, NO_LIGHT_BYTES.length);
				packet = decode(whole, listener);
			} else if (verify) {
				ClientboundLevelChunkWithLightPacket full = decode(bytes, listener);
				LightCompute.expect(level, x, z, full.getLightData());
				byte[] whole = Arrays.copyOf(bytes, bytes.length - lightBytes(full.getLightData()).length + NO_LIGHT_BYTES.length);
				System.arraycopy(NO_LIGHT_BYTES, 0, whole, whole.length - NO_LIGHT_BYTES.length, NO_LIGHT_BYTES.length);
				packet = decode(whole, listener);
			} else {
				packet = decode(bytes, listener);
			}
			listener.handleLevelChunkWithLight(packet);
			if (noLight || verify) LightCompute.chunkLoaded(level, x, z);
			if (CACHE && noLight && !fromDisk) ChunkCache.store(x, z, hash, blob);
			return true;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read a chunk of the chunk link", e);
			return !fromDisk;
		}
	}
}
