package dev.season.concerts;

import java.util.ArrayList;
import java.util.List;

/** Puts many single cells together into few boxes, so that the shape of a packed stage can be shown before it is unfolded. */
public final class Boxes {
	/** More would be slow to draw; then it is shown in steps of two blocks. */
	private static final int MOST = 500;

	private Boxes() {}

	/** @param full cells by {@code (y * d + z) * w + x} @return boxes as x, y, z, width, height, depth, one after the other */
	public static List<int[]> of(boolean[] full, int w, int h, int d) {
		List<int[]> fine = merge(full, w, h, d);
		if (fine.size() <= MOST) return fine;
		int W = (w + 1) / 2, H = (h + 1) / 2, D = (d + 1) / 2;
		boolean[] rough = new boolean[W * H * D];
		for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) if (full[(y * d + z) * w + x]) rough[(y / 2 * D + z / 2) * W + x / 2] = true;
		List<int[]> out = new ArrayList<>();
		for (int[] b : merge(rough, W, H, D)) out.add(new int[] {b[0] * 2, b[1] * 2, b[2] * 2, Math.min(w - b[0] * 2, b[3] * 2), Math.min(h - b[1] * 2, b[4] * 2), Math.min(d - b[2] * 2, b[5] * 2)});
		return out;
	}

	private static List<int[]> merge(boolean[] full, int w, int h, int d) {
		boolean[] left = full.clone();
		List<int[]> out = new ArrayList<>();
		for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
			if (!left[(y * d + z) * w + x]) continue;
			int bw = 1, bd = 1, bh = 1;
			while (x + bw < w && all(left, w, d, x + bw, y, z, 1, 1, 1)) bw++;
			while (z + bd < d && all(left, w, d, x, y, z + bd, bw, 1, 1)) bd++;
			while (y + bh < h && all(left, w, d, x, y + bh, z, bw, 1, bd)) bh++;
			for (int j = y; j < y + bh; j++) for (int k = z; k < z + bd; k++) for (int i = x; i < x + bw; i++) left[(j * d + k) * w + i] = false;
			out.add(new int[] {x, y, z, bw, bh, bd});
		}
		return out;
	}

	private static boolean all(boolean[] left, int w, int d, int x, int y, int z, int bw, int bh, int bd) {
		for (int j = y; j < y + bh; j++) for (int k = z; k < z + bd; k++) for (int i = x; i < x + bw; i++) if (!left[(j * d + k) * w + i]) return false;
		return true;
	}

	/** Boxes for the way to the client, six numbers each in one text, because no number is above 24. */
	public static int[] flat(List<int[]> boxes) {
		int[] out = new int[boxes.size() * 6];
		for (int i = 0; i < boxes.size(); i++) System.arraycopy(boxes.get(i), 0, out, i * 6, 6);
		return out;
	}
}
