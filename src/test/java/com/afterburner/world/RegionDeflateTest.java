package com.afterburner.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Random;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import org.junit.jupiter.api.Test;

class RegionDeflateTest {
	private static byte[] payload(Random random) {
		int size = random.nextInt(4) == 0 ? random.nextInt(64) : 1000 + random.nextInt(200_000);
		byte[] data = new byte[size];
		for (int i = 0; i < size; ) {
			int run = 1 + random.nextInt(random.nextBoolean() ? 4 : 400);
			byte b = (byte) random.nextInt(random.nextBoolean() ? 4 : 256);
			for (int j = 0; j < run && i < size; j++) data[i++] = b;
		}
		return data;
	}

	private static byte[] game(byte[] data) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		write(new DeflaterOutputStream(out), data);
		return out.toByteArray();
	}

	private static byte[] reused(byte[] data) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		write(RegionDeflate.stream(out, Deflater.DEFAULT_COMPRESSION), data);
		return out.toByteArray();
	}

	private static void write(OutputStream stream, byte[] data) throws IOException {
		try (DataOutputStream wrapped = new DataOutputStream(new BufferedOutputStream(stream))) {
			Random split = new Random(data.length);
			for (int i = 0; i < data.length; ) {
				int n = Math.min(data.length - i, 1 + split.nextInt(3000));
				if (n == 1) wrapped.writeByte(data[i]);
				else wrapped.write(data, i, n);
				i += n;
			}
		}
	}

	@Test
	void sameBytesInARow() throws IOException {
		Random random = new Random(42);
		for (int i = 0; i < 60; i++) {
			byte[] data = payload(random);
			assertArrayEquals(game(data), reused(data), "chunk " + i);
		}
	}

	@Test
	void secondStreamWhileOneIsOpen() throws IOException {
		Random random = new Random(7);
		byte[] first = payload(random);
		byte[] second = payload(random);
		ByteArrayOutputStream a = new ByteArrayOutputStream();
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		DeflaterOutputStream outer = RegionDeflate.stream(a, Deflater.DEFAULT_COMPRESSION);
		outer.write(first, 0, first.length / 2);
		write(RegionDeflate.stream(b, Deflater.DEFAULT_COMPRESSION), second);
		outer.write(first, first.length / 2, first.length - first.length / 2);
		outer.close();
		outer.close();
		assertArrayEquals(game(first), a.toByteArray());
		assertArrayEquals(game(second), b.toByteArray());
		assertArrayEquals(game(second), reused(second));
	}
}
