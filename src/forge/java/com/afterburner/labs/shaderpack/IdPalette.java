package com.afterburner.labs.shaderpack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class IdPalette {
	public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.drawIds"));
	public static final boolean MOVING = ENABLED && "true".equalsIgnoreCase(System.getProperty("afterburner.labs.movingBlockIds"));
	public static final String LIGHT_OVERLAY = "ab_lightOverlay";
	public static final IdPalette NONE = new IdPalette(new int[0], 0, new int[0], 0);
	public static final int BITS = 12, MAX = (1 << BITS) - 1;

	public final int[] main;
	public final int entities;
	public final int[] items;
	public final int dropped;

	private IdPalette(int[] main, int entities, int[] items, int dropped) {
		this.main = main;
		this.entities = entities;
		this.items = items;
		this.dropped = dropped;
	}

	public static IdPalette of(Iterable<Integer> entityIds, Iterable<Integer> blockIds, Iterable<Integer> itemIds) {
		if (!ENABLED) return NONE;
		TreeSet<Integer> e = new TreeSet<>();
		for (int v : entityIds) e.add(v);
		TreeSet<Integer> b = new TreeSet<>();
		for (int v : blockIds) b.add(v);
		TreeSet<Integer> i = new TreeSet<>();
		for (int v : itemIds) i.add(v);
		int dropped = 0;
		while (e.size() + b.size() > MAX && !b.isEmpty()) {
			b.pollLast();
			dropped++;
		}
		while (e.size() > MAX) {
			e.pollLast();
			dropped++;
		}
		while (i.size() > MAX) {
			i.pollLast();
			dropped++;
		}
		int[] main = new int[e.size() + b.size()];
		int n = 0;
		for (int v : e) main[n++] = v;
		for (int v : b) main[n++] = v;
		int[] items = new int[i.size()];
		n = 0;
		for (int v : i) items[n++] = v;
		return new IdPalette(main, e.size(), items, dropped);
	}

	public static IdPalette of(PackIdMaps ids, BlockIdRules rules) {
		List<Integer> blocks = new ArrayList<>();
		for (BlockIdRules.Rule r : rules.rules) blocks.add(r.id());
		return of(ids.entities.values(), blocks, ids.items.values());
	}

	public boolean isEmpty() {
		return this.main.length == 0 && this.items.length == 0;
	}

	public int entityField(int number) {
		for (int k = 0; k < this.entities; k++) if (this.main[k] == number) return k + 1;
		return 0;
	}

	public int blockField(int number) {
		for (int k = this.entities; k < this.main.length; k++) if (this.main[k] == number) return k + 1;
		return 0;
	}

	public int itemField(int number) {
		int at = Arrays.binarySearch(this.items, number);
		return at < 0 ? 0 : at + 1;
	}

	public static int field(int main, int item) {
		return (main & MAX) | (item & MAX) << BITS;
	}

	public static int withField(int overlay, int field) {
		return (overlay & 0x000F000F) | (field & MAX) << 4 | (field >>> BITS & MAX) << 20;
	}

	public static int lightWithField(int light, int field) {
		return (light & 0x00FF00FF) | (field & 127) << 8 | (field >>> 7 & 31) << 24;
	}

	public static int lightFieldOf(int u, int v) {
		return (u >> 8 & 127) | (v >> 8 & 31) << 7;
	}

	public static int lightOf(int u, int v) {
		return u & 255 | (v & 255) << 16;
	}

	public static int fieldOf(int u, int v) {
		return (u >> 4 & MAX) | (v >> 4 & MAX) << BITS;
	}

	public int[] decode(int field) {
		int m = field & MAX, it = field >>> BITS & MAX;
		int entity = -1, block = -1, item = -1;
		if (m >= 1 && m <= this.main.length) {
			if (m <= this.entities) entity = this.main[m - 1];
			else block = this.main[m - 1];
		}
		if (it >= 1 && it <= this.items.length) item = this.items[it - 1];
		return new int[] {entity, block, item};
	}

	public static float[] entityColor(int u, int v) {
		u &= 15;
		v &= 15;
		if (v < 8) return new float[] {1.0F, 0.0F, 0.0F, 1.0F - 178.0F / 255.0F};
		int a = (int) ((1.0F - u / 15.0F * 0.75F) * 255.0F);
		return new float[] {1.0F, 1.0F, 1.0F, 1.0F - a / 255.0F};
	}

	public String glsl(Set<String> wanted) {
		StringBuilder s = new StringBuilder();
		if (MOVING && wanted.contains(LIGHT_OVERLAY)) s.append("ivec2 ab_lightOverlay(ivec2 l) { return ivec2((((l.x >> 8) & 127) | (((l.y >> 8) & 31) << 7)) << 4, 10); }\n");
		boolean entity = wanted.contains("entityId"), block = wanted.contains("blockEntityId"), item = wanted.contains("currentRenderedItemId");
		if (entity) {
			table(s, "ab_idEnt", this.main, 0, this.entities);
			s.append("int ab_decEntityId(ivec2 o) { int m = (o.x >> 4) & ").append(MAX).append("; return m >= 1 && m <= ").append(this.entities)
				.append(" ? ab_idEnt[m - 1] : -1; }\n");
		}
		if (block) {
			table(s, "ab_idBlk", this.main, this.entities, this.main.length);
			s.append("int ab_decBlockEntityId(ivec2 o) { int m = (o.x >> 4) & ").append(MAX).append("; return m > ").append(this.entities)
				.append(" && m <= ").append(this.main.length).append(" ? ab_idBlk[m - 1 - ").append(this.entities).append("] : -1; }\n");
		}
		if (item) {
			table(s, "ab_idItems", this.items, 0, this.items.length);
			s.append("int ab_decItemId(ivec2 o) { int m = (o.y >> 4) & ").append(MAX).append("; return m >= 1 && m <= ").append(this.items.length)
				.append(" ? ab_idItems[m - 1] : -1; }\n");
		}
		if (wanted.contains("entityColor")) {
			s.append("vec4 ab_decEntityColor(ivec2 o) { int u = o.x & 15; int v = o.y & 15; if (v < 8) return vec4(1.0, 0.0, 0.0, ")
				.append(1.0F - 178.0F / 255.0F).append("); float a = floor((1.0 - float(u) / 15.0 * 0.75) * 255.0) / 255.0; return vec4(1.0, 1.0, 1.0, 1.0 - a); }\n");
		}
		return s.toString();
	}

	private static void table(StringBuilder s, String name, int[] values, int from, int to) {
		int n = Math.max(1, to - from);
		s.append("const int ").append(name).append('[').append(n).append("] = int[").append(n).append("](");
		if (to <= from) s.append('0');
		for (int k = from; k < to; k++) s.append(k > from ? ", " : "").append(values[k]);
		s.append(");\n");
	}
}
