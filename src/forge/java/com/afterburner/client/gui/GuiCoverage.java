package com.afterburner.client.gui;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.ScreenArea;

import java.util.ArrayList;

public final class GuiCoverage<E extends ScreenArea> extends ArrayList<E> {
	private long cells;

	private static long cellsOf(ScreenRectangle r) {
		int left = cell(r.left()), right = cell(r.right()), top = cell(r.top()), bottom = cell(r.bottom());
		long row = (0xFFL >>> (7 - right + left)) << left;
		long mask = 0;
		for (int y = top; y <= bottom; y++) mask |= row << (y * 8);
		return mask;
	}

	private static int cell(int position) {
		return Math.clamp(position >> 6, 0, 7);
	}

	@Override
	public boolean add(E element) {
		ScreenRectangle bounds = element.bounds();
		if (bounds != null) cells |= cellsOf(bounds);
		return super.add(element);
	}

	public boolean mayOverlap(ScreenRectangle bounds) {
		return (cells & cellsOf(bounds)) != 0;
	}
}
