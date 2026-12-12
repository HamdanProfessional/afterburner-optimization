package com.afterburner.client.gui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.jspecify.annotations.Nullable;

public final class TextMemo {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkTextCache");
	public static final int MAX_ENTRIES = 512;
	public static final int MAX_LENGTH = 200;

	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Afterburner");

	public static final class Seq implements FormattedCharSequence {
		private final FormattedCharSequence order;
		private final boolean stable;
		private Font.@Nullable PreparedText slot;
		private @Nullable Font slotFont;
		private int slotGeneration;
		private float slotX, slotY;
		private int slotColor, slotBackground;
		private boolean slotShadow, slotEmpty;

		Seq(FormattedCharSequence order, boolean stable) {
			this.order = order;
			this.stable = stable;
		}

		@Override
		public boolean accept(FormattedCharSink sink) {
			return this.order.accept(sink);
		}

		public boolean stable() {
			return this.stable;
		}
	}

	private static final Map<String, Seq> TABLE = new LinkedHashMap<>(768, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Seq> eldest) {
			return size() > MAX_ENTRIES;
		}
	};
	private static @Nullable Language language;
	private static int generation;
	private static long orderHits, orderMisses, layoutHits, layoutMisses, checked, different;
	private static boolean reported;

	private TextMemo() {
	}

	public static @Nullable Seq order(String text) {
		return order(Language.getInstance(), text);
	}

	public static @Nullable Seq order(Language lang, String text) {
		if (text.length() > MAX_LENGTH) return null;
		synchronized (TextMemo.class) {
			if (lang != language) {
				TABLE.clear();
				language = lang;
				generation++;
			}
			Seq seq = TABLE.get(text);
			if (seq != null) {
				orderHits++;
				return seq;
			}
			orderMisses++;
			seq = new Seq(lang.getVisualOrder(FormattedText.of(text)), !obfuscated(text));
			TABLE.put(text, seq);
			return seq;
		}
	}

	static boolean obfuscated(String text) {
		for (int i = text.indexOf('§'); i >= 0 && i + 1 < text.length(); i = text.indexOf('§', i + 1)) {
			char c = text.charAt(i + 1);
			if (c == 'k' || c == 'K') return true;
		}
		return false;
	}

	public static void fontsChanged() {
		synchronized (TextMemo.class) {
			generation++;
			TABLE.clear();
		}
	}

	public static Font.PreparedText prepare(Font font, Seq seq, float x, float y, int color, boolean shadow, boolean includeEmpty, int background,
			Supplier<Font.PreparedText> fresh) {
		synchronized (TextMemo.class) {
			if (seq.stable && seq.slot != null && seq.slotGeneration == generation && seq.slotFont == font && seq.slotX == x && seq.slotY == y
					&& seq.slotColor == color && seq.slotBackground == background && seq.slotShadow == shadow && seq.slotEmpty == includeEmpty) {
				layoutHits++;
				Font.PreparedText kept = seq.slot;
				if (CHECK) compare(kept, fresh.get());
				return kept;
			}
			layoutMisses++;
			Font.PreparedText made = fresh.get();
			if (seq.stable) {
				seq.slot = made;
				seq.slotFont = font;
				seq.slotGeneration = generation;
				seq.slotX = x;
				seq.slotY = y;
				seq.slotColor = color;
				seq.slotBackground = background;
				seq.slotShadow = shadow;
				seq.slotEmpty = includeEmpty;
			}
			return made;
		}
	}

	private static void compare(Font.PreparedText kept, Font.PreparedText fresh) {
		checked++;
		String problem = difference(kept, fresh);
		if (problem != null) {
			different++;
			if (!reported) {
				reported = true;
				LOG.error("[Afterburner] text cache check: first difference: {}", problem);
			}
		}
		if (checked % 20000 == 0 || (different == 1 && problem != null)) {
			LOG.info("[Afterburner] text cache check: {}", summary());
		}
	}

	public static @Nullable String difference(Font.PreparedText a, Font.PreparedText b) {
		List<Object> la = items(a);
		List<Object> lb = items(b);
		int n = Math.min(la.size(), lb.size());
		for (int i = 0; i < n; i++) {
			if (!la.get(i).equals(lb.get(i))) return "item " + i + " kept=" + la.get(i) + " fresh=" + lb.get(i);
		}
		if (la.size() != lb.size()) return "item count kept=" + la.size() + " fresh=" + lb.size();
		ScreenRectangle ba = a.bounds();
		ScreenRectangle bb = b.bounds();
		if (!Objects.equals(ba, bb)) return "bounds kept=" + ba + " fresh=" + bb;
		return null;
	}

	private static List<Object> items(Font.PreparedText text) {
		List<Object> out = new ArrayList<>();
		text.visit(new Font.GlyphVisitor() {
			@Override
			public void acceptGlyph(TextRenderable.Styled glyph) {
				out.add(glyph);
			}

			@Override
			public void acceptEffect(TextRenderable effect) {
				out.add(effect);
			}

			@Override
			public void acceptEmptyArea(EmptyArea empty) {
				out.add(empty);
			}
		});
		return out;
	}

	public static synchronized String summary() {
		return "visual order " + orderHits + " kept / " + orderMisses + " made; layouts " + layoutHits + " kept / " + layoutMisses + " made; "
				+ checked + " compared, " + different + " different";
	}

	public static synchronized long differences() {
		return different;
	}
}
