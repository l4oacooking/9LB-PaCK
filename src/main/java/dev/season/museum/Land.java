package dev.season.museum;

import java.io.ByteArrayOutputStream;
import java.util.function.IntBinaryOperator;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** A piece of land as a treasure map knows it: for every little square what is there and how high it is. North is up. Without Minecraft, so that it can be tested. */
public final class Land {
	public enum Ground {
		UNKNOWN, GRASS, WATER, DEEP, SAND, TREE, PINE, ROCK, SNOW, ICE, MARSH, FIELD, PATH, HOUSE, LAVA, CACTUS;
		private static final Ground[] ALL = values();
		public boolean wet() { return this == WATER || this == DEEP; }
	}

	/** Squares on each side, and how many blocks one is wide: 240 blocks in all. That is what is loaded around a player who stands at the chest. */
	public static final int SIZE = 80, STEP = 3;
	private static final int BYTES = SIZE * SIZE * 2;
	private final byte[] data;

	private Land(byte[] data) { this.data = data; }

	/** @param ground gives the {@link Ground} of a square as its number @param height in blocks; only the differences count */
	public static Land of(IntBinaryOperator ground, IntBinaryOperator height) {
		byte[] data = new byte[BYTES];
		int[] high = new int[SIZE * SIZE];
		int low = Integer.MAX_VALUE;
		for (int i = 0; i < high.length; i++) {
			int g = ground.applyAsInt(i % SIZE, i / SIZE);
			data[i] = (byte) g;
			if (g == Ground.UNKNOWN.ordinal()) { high[i] = Integer.MIN_VALUE; continue; }
			low = Math.min(low, high[i] = height.applyAsInt(i % SIZE, i / SIZE));
		}
		for (int i = 0; i < high.length; i++) data[high.length + i] = (byte) (high[i] == Integer.MIN_VALUE ? 0 : Math.min(255, high[i] - low));
		return new Land(data);
	}

	private static int at(int x, int y) { return Math.clamp(y, 0, SIZE - 1) * SIZE + Math.clamp(x, 0, SIZE - 1); }
	/** Squares outside are like the nearest one inside. */
	public Ground ground(int x, int y) { return Ground.ALL[data[at(x, y)]]; }
	/** Blocks above the lowest square. */
	public int height(int x, int y) { return data[SIZE * SIZE + at(x, y)] & 255; }

	/** How much of it was loaded when it was drawn, 0 to 1. */
	public double known() { int n = 0; for (int i = 0; i < SIZE * SIZE; i++) if (data[i] != 0) n++; return n / (double) (SIZE * SIZE); }

	/** Small enough to keep and to send: 13 KB become 1 to 3. */
	public byte[] pack() {
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
		d.setInput(data);
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] part = new byte[2048];
		while (!d.finished()) out.write(part, 0, d.deflate(part));
		d.end();
		return out.toByteArray();
	}

	/** An empty land if the bytes are not one. */
	public static Land unpack(byte[] packed) {
		byte[] data = new byte[BYTES];
		Inflater i = new Inflater();
		try {
			i.setInput(packed);
			int n = 0;
			while (n < BYTES) { int more = i.inflate(data, n, BYTES - n); if (more <= 0) break; n += more; }
			boolean good = n == BYTES;
			for (int k = 0; good && k < SIZE * SIZE; k++) good = data[k] >= 0 && data[k] < Ground.ALL.length;
			return new Land(good ? data : new byte[BYTES]);
		} catch (DataFormatException e) { return new Land(new byte[BYTES]); } finally { i.end(); }
	}
}
