package dev.season.client.races;

import dev.season.client.ui.Theme;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** The way of a track, drawn with ink on paper. From above, or from the side if it goes up more than it goes away, like on a tower. */
final class TrackMap {
	private TrackMap() {}

	/** @param way from the start to the end of a lap @param round it ends where it began @param chosen this plate is marked, or -1 */
	static void draw(GuiGraphics g, List<BlockPos> way, boolean round, boolean boats, int x, int y, int w, int h, int chosen) {
		Theme.paper(g, x, y, w, h);
		if (way.isEmpty()) return;
		int x0 = way.stream().mapToInt(BlockPos::getX).min().getAsInt(), x1 = way.stream().mapToInt(BlockPos::getX).max().getAsInt(), z0 = way.stream().mapToInt(BlockPos::getZ).min().getAsInt(), z1 = way.stream().mapToInt(BlockPos::getZ).max().getAsInt(),
			y0 = way.stream().mapToInt(BlockPos::getY).min().getAsInt(), y1 = way.stream().mapToInt(BlockPos::getY).max().getAsInt();
		boolean side = y1 - y0 > 1.2 * Math.max(x1 - x0, z1 - z0), alongX = x1 - x0 >= z1 - z0;
		double a0 = side && !alongX ? z0 : x0, a1 = side && !alongX ? z1 : x1, b0 = side ? -y1 : z0, b1 = side ? -y0 : z1;
		// Faint squares like on a map, every 16 blocks if there is room for them.
		double k = Math.min((w - 26) / Math.max(12, a1 - a0), (h - 30) / Math.max(12, b1 - b0)), ox = x + w / 2.0 - k * (a0 + a1) / 2, oy = y + h / 2.0 + 2 - k * (b0 + b1) / 2;
		int grid = k * 16 >= 7 ? 16 : 64;
		for (int i = Mth.floor((x - ox) / k / grid); i <= (x + w - ox) / k / grid; i++) { int at = (int) Math.round(ox + i * grid * k); if (at > x + 1 && at < x + w - 2) g.fill(at, y + 2, at + 1, y + h - 2, 0x18503010); }
		for (int i = Mth.floor((y - oy) / k / grid); i <= (y + h - oy) / k / grid; i++) { int at = (int) Math.round(oy + i * grid * k); if (at > y + 1 && at < y + h - 2) g.fill(x + 2, at, x + w - 2, at + 1, 0x18503010); }

		int n = way.size();
		int[][] at = new int[n][];
		for (int i = 0; i < n; i++) { BlockPos p = way.get(i); at[i] = new int[] { (int) Math.round(ox + k * (side && !alongX ? p.getZ() : p.getX())), (int) Math.round(oy + k * (side ? -p.getY() : p.getZ())) }; }
		int run = 0;
		for (int i = 0; i + 1 < n; i++) run = line(g, at[i], at[i + 1], run, boats ? 0xff3d6f96 : 0xff8a4a24);
		for (int i = n - 1; i >= 0; i--) {
			boolean first = i == 0, last = i == n - 1;
			int px = at[i][0], py = at[i][1];
			if (first && round && n > 1 || last && round) { if (first) flag(g, px, py, true); continue; }
			if (first || last && n > 1) { flag(g, px, py, last); continue; }
			String s = "" + i;
			int tw = Theme.font().width(s);
			// Many plates are only dots, or nobody could read anything.
			if (n > 14 && i != chosen + 1) { g.fill(px - 1, py - 1, px + 2, py + 2, Theme.INK); continue; }
			Theme.chip(g, px - tw / 2 - 3, py - 5, tw + 5, 11, i == chosen + 1 ? 0xffb0432e : 0xff2f5478);
			g.drawString(Theme.font(), s, px - tw / 2, py - 4, Theme.PAPER, false);
		}
		if (chosen == -1 || chosen == n - 2) { int[] c = at[chosen + 1]; Theme.outline(g, c[0] - 7, c[1] - 12, 15, 17, 0xffb0432e, 0xffb0432e, 0xffb0432e); }
		Theme.text(g, side ? "From the side" : "N", side ? x + 5 : x + w - 11, y + 4, w - 10, Theme.INK_SOFT);
		if (!side) { g.fill(x + w - 9, y + 14, x + w - 8, y + 20, Theme.INK_SOFT); g.fill(x + w - 10, y + 15, x + w - 7, y + 16, Theme.INK_SOFT); }
	}

	/** Dashes that go on from one leg to the next. */
	private static int line(GuiGraphics g, int[] a, int[] b, int run, int color) {
		int n = Math.max(1, Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1])));
		for (int i = 0; i < n; i++, run++) if (run % 6 < 4) { int px = Math.round(a[0] + (b[0] - a[0]) * (float) i / n), py = Math.round(a[1] + (b[1] - a[1]) * (float) i / n); g.fill(px, py, px + 2, py + 2, color); }
		return run;
	}

	/** Green for the start, chequered for the finish. */
	private static void flag(GuiGraphics g, int x, int y, boolean finish) {
		g.fill(x, y - 10, x + 1, y + 1, Theme.INK);
		g.fill(x - 1, y + 1, x + 2, y + 2, 0x60000000);
		if (!finish) { g.fill(x + 1, y - 10, x + 8, y - 5, 0xff4d8a3a); g.fill(x + 1, y - 10, x + 8, y - 9, 0xff74b058); return; }
		for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) g.fill(x + 1 + i * 2, y - 10 + j * 2, x + 3 + i * 2, y - 8 + j * 2, (i + j & 1) == 0 ? Theme.INK : 0xfffaf4e2);
	}
}
