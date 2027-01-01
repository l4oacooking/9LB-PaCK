package dev.season.client.cars;

import dev.season.Season;
import dev.season.cars.Model;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** What a car looks like, out of {@code assets/season/cars/<car>.bin}. In it +x is left, +y up, +z ahead, in blocks; 0 is the ground under the middle of the wheels. */
final class Shape {
	static final int BODY = 0, WHEEL = 1, STEERING = 2, CABIN = 3;
	static final int PLAIN = 0, HEAD = 1, TAIL = 2, BLINK = 3, REVERSE = 4, GLASS = 5;
	private static final int MAGIC = 0x39434152;

	/** @param shine how much of the sky it mirrors when one looks straight at it @param metal how much the mirrored sky takes the colour of the thing */
	record Material(int r, int g, int b, int a, float shine, float metal, RenderType type, boolean picture, int role) {}
	/** @param at x y z of every vertex @param n the same for the normals @param uv two each @param quads four numbers of vertices each */
	record Piece(int part, Material look, float[] at, float[] n, float[] uv, int[] quads) {}

	final Piece[][] levels;
	final float[][] wheels = new float[4][];
	final float[] head, tail, pivot, axis;
	final float radius;

	private Shape(DataInputStream in) throws IOException {
		if (in.readInt() != MAGIC) throw new IOException("not a car");
		Identifier[] pictures = new Identifier[in.readUnsignedByte()];
		for (int i = 0; i < pictures.length; i++) pictures[i] = Season.id("textures/entity/cars/" + in.readUTF() + ".png");
		Material[] looks = new Material[in.readUnsignedByte()];
		for (int i = 0; i < looks.length; i++) {
			int r = in.readUnsignedByte(), g = in.readUnsignedByte(), b = in.readUnsignedByte(), a = in.readUnsignedByte();
			float shine = in.readUnsignedByte() / 255f, metal = in.readUnsignedByte() / 255f;
			int picture = in.readByte(), role = in.readUnsignedByte();
			Identifier t = picture < 0 ? WHITE : pictures[picture];
			looks[i] = new Material(r, g, b, a, shine, metal, role == GLASS ? RenderTypes.entityTranslucent(t) : picture < 0 ? RenderTypes.entityCutoutNoCull(t) : RenderTypes.entityCutout(t), picture >= 0, role);
		}
		head = three(in); tail = three(in);
		for (int i = 0; i < 4; i++) wheels[i] = three(in);
		radius = in.readFloat();
		pivot = three(in); axis = three(in);
		levels = new Piece[in.readUnsignedByte()][];
		for (int l = 0; l < levels.length; l++) {
			levels[l] = new Piece[in.readUnsignedByte()];
			for (int p = 0; p < levels[l].length; p++) {
				int part = in.readUnsignedByte();
				Material look = looks[in.readUnsignedByte()];
				int nv = in.readInt(), nq = in.readInt();
				float[] at = new float[nv * 3], n = new float[nv * 3], uv = new float[nv * 2];
				for (int i = 0; i < nv; i++) {
					for (int k = 0; k < 3; k++) at[i * 3 + k] = in.readShort() / 4000f;
					float x = in.readByte(), y = in.readByte(), z = in.readByte(), len = (float) Math.sqrt(x * x + y * y + z * z);
					if (len < 1) { y = len = 1; x = z = 0; }
					n[i * 3] = x / len; n[i * 3 + 1] = y / len; n[i * 3 + 2] = z / len;
					uv[i * 2] = in.readUnsignedShort() / 65535f; uv[i * 2 + 1] = in.readUnsignedShort() / 65535f;
				}
				int[] quads = new int[nq * 4];
				for (int i = 0; i < quads.length; i++) quads[i] = in.readUnsignedShort();
				levels[l][p] = new Piece(part, look, at, n, uv, quads);
			}
		}
	}

	private static float[] three(DataInputStream in) throws IOException { return new float[] { in.readFloat(), in.readFloat(), in.readFloat() }; }

	static final Identifier WHITE = Season.id("textures/entity/cars/white.png");
	private static final Map<Model, Shape> ALL = new EnumMap<>(Model.class);
	private static final Map<Model, Boolean> MISSING = new EnumMap<>(Model.class);

	/** Read when it is needed for the first time. Null if there is no such file. */
	static Shape of(Model m) {
		Shape s = ALL.get(m);
		if (s != null || MISSING.containsKey(m)) return s;
		Identifier file = Season.id("cars/" + m.name().toLowerCase(Locale.ROOT) + ".bin");
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(file); DataInputStream data = new DataInputStream(new java.io.BufferedInputStream(in, 1 << 16))) {
			ALL.put(m, s = new Shape(data));
		} catch (IOException e) {
			MISSING.put(m, true);
			Season.LOG.warn("No shape for the car {}", m, e);
		}
		return s;
	}
}
