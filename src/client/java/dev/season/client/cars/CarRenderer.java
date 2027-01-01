package dev.season.client.cars;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.Season;
import dev.season.cars.Car;
import dev.season.cars.Model;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Draws a car: fewer pieces the farther away it is, wheels that roll and steer, and the sky mirrored in paint and glass, worked out for every corner, so it also works without shaders. */
final class CarRenderer extends EntityRenderer<Car, CarRenderer.State> {
	static final class State extends EntityRenderState {
		Model model = Model.ACCENT;
		float yaw, pitch, lean, rolled, steer, sunX, sunY, sun;
		int shows, level;
		/** The player looks out of it. */
		boolean inside;
	}

	private static final int FULL = 0xf000f0;
	private static final RenderType GLOW = RenderTypes.entityTranslucentEmissive(Season.id("textures/entity/cars/glow.png"));
	private static final RenderType GLOSS = RenderTypes.entityTranslucent(Shape.WHITE);
	/** Cars in full detail are dear: only the nearest ones, counted anew for every picture. */
	private static final int MOST_FULL = 3;
	private static long picture;
	private static int full;

	CarRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius = 1.7f; shadowStrength = .8f; }

	@Override public State createRenderState() { return new State(); }
	@Override protected AABB getBoundingBoxForCulling(Car e) { return e.getBoundingBox().inflate(2.2); }

	@Override public void extractRenderState(Car e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.model = e.model();
		s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
		s.pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
		s.lean = Mth.lerp(partial, e.leanO, e.lean);
		s.rolled = Mth.lerp(partial, e.rolledO, e.rolled);
		s.steer = Mth.lerp(partial, e.steerO, e.steer);
		s.shows = e.mine() ? e.doing : e.shows();
		Minecraft mc = Minecraft.getInstance();
		s.inside = mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == e;
		long now = mc.level.getGameTime() * 1000 + (long) (partial * 999);
		if (now != picture) { picture = now; full = 0; }
		double far = s.distanceToCameraSq;
		s.level = s.inside || far < 16 * 16 && full < MOST_FULL ? 0 : far < 48 * 48 ? 1 : 2;
		if (s.level == 0) full++;
		// Where the sun stands, for the glint on the paint.
		double a = (Math.floorMod(mc.level.getDayTime(), 24000L) / 24000.0 - .25) * Math.PI * 2;
		s.sunX = (float) -Math.sin(a); s.sunY = (float) Math.cos(a);
		float open = Math.clamp((e.level().getBrightness(LightLayer.SKY, e.blockPosition().above()) - 9) / 6f, 0, 1);
		s.sun = s.sunY < .03f ? 0 : open * (1 - mc.level.getRainLevel(partial)) * Math.min(1, s.sunY * 5);
	}

	@Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		Shape shape = Shape.of(s.model);
		if (shape == null) { super.submit(s, pose, out, camera); return; }
		pose.pushPose();
		// In here +z is ahead and +x is left.
		pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
		pose.mulPose(Axis.ZP.rotationDegrees(s.lean));
		for (Shape.Piece p : shape.levels[Math.min(s.level, shape.levels.length - 1)]) {
			switch (p.part()) {
				case Shape.WHEEL -> { for (int i = 0; i < 4; i++) { pose.pushPose(); wheel(pose, shape, s, i); piece(s, p, pose, out); pose.popPose(); } }
				case Shape.STEERING -> {
					pose.pushPose();
					pose.translate(shape.pivot[0], shape.pivot[1], shape.pivot[2]);
					// Seen from the seat, turning right is clockwise; the axis points at the driver.
					pose.mulPose(new Quaternionf().rotationAxis(-s.steer * 7, shape.axis[0], shape.axis[1], shape.axis[2]));
					piece(s, p, pose, out);
					pose.popPose();
				}
				case Shape.CABIN -> { if (s.inside) piece(s, p, pose, out); }
				default -> piece(s, p, pose, out);
			}
		}
		lamps(s, shape, pose, out, camera);
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	private static void wheel(PoseStack pose, Shape shape, State s, int i) {
		float[] at = shape.wheels[i];
		pose.translate(at[0], at[1], at[2]);
		if (i < 2) pose.mulPose(Axis.YP.rotation(-s.steer));
		pose.mulPose(Axis.XP.rotation(s.rolled / shape.radius));
		// The file has the left one; the right one is the same wheel turned round.
		if (i % 2 == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
	}

	private static void piece(State s, Shape.Piece p, PoseStack pose, SubmitNodeCollector out) {
		Shape.Material m = p.look();
		boolean lit = switch (m.role()) {
			case Shape.HEAD -> on(s, Car.LIGHTS);
			case Shape.TAIL -> on(s, Car.LIGHTS | Car.BRAKE);
			case Shape.REVERSE -> on(s, Car.BACK);
			default -> false;
		};
		out.submitCustomGeometry(pose, m.type(), (at, v) -> draw(s, p, at.pose(), at.normal(), v, lit, false));
		// A picture cannot get brighter by its colour, so what such paint mirrors lies over it as a thin second coat.
		if (m.picture() && m.shine() > .04f && s.level == 0 && !s.inside) out.submitCustomGeometry(pose, GLOSS, (at, v) -> draw(s, p, at.pose(), at.normal(), v, false, true));
	}

	private static boolean on(State s, int what) { return (s.shows & what) != 0; }

	private static void draw(State s, Shape.Piece p, Matrix4f m, Matrix3f t, VertexConsumer v, boolean lit, boolean coat) {
		Shape.Material look = p.look();
		float[] at = p.at(), n = p.n(), uv = p.uv();
		int count = at.length / 3, light = lit ? FULL : s.lightCoords;
		float[] x = new float[count], y = new float[count], z = new float[count], nx = new float[count], ny = new float[count], nz = new float[count];
		int[] color = new int[count];
		boolean shines = look.shine() > 0 && !lit;
		for (int i = 0, k = 0; i < count; i++, k += 3) {
			float a = at[k], b = at[k + 1], c = at[k + 2], e = n[k], f = n[k + 1], g = n[k + 2];
			x[i] = m.m00() * a + m.m10() * b + m.m20() * c + m.m30();
			y[i] = m.m01() * a + m.m11() * b + m.m21() * c + m.m31();
			z[i] = m.m02() * a + m.m12() * b + m.m22() * c + m.m32();
			nx[i] = t.m00() * e + t.m10() * f + t.m20() * g;
			ny[i] = t.m01() * e + t.m11() * f + t.m21() * g;
			nz[i] = t.m02() * e + t.m12() * f + t.m22() * g;
			color[i] = lit ? glowing(look) : shines ? mirror(s, look, x[i], y[i], z[i], nx[i], ny[i], nz[i], coat) : look.a() << 24 | look.r() << 16 | look.g() << 8 | look.b();
		}
		int[] quads = p.quads();
		for (int q = 0; q < quads.length; q += 4) {
			if (coat && (color[quads[q]] >>> 24) + (color[quads[q + 1]] >>> 24) + (color[quads[q + 2]] >>> 24) + (color[quads[q + 3]] >>> 24) < 28) continue;
			for (int c = 0; c < 4; c++) {
				int i = quads[q + c];
				v.addVertex(x[i], y[i], z[i], color[i], uv[i * 2], uv[i * 2 + 1], OverlayTexture.NO_OVERLAY, light, nx[i], ny[i], nz[i]);
			}
		}
	}

	private static int glowing(Shape.Material look) { return look.role() == Shape.TAIL ? 0xffff2a22 : 0xfffffbef; }

	/** The colour of this spot with what it mirrors: bright sky above, a light line at the horizon, dark ground below, and the sun. */
	private static int mirror(State s, Shape.Material look, float x, float y, float z, float nx, float ny, float nz, boolean coat) {
		float far = 1 / (float) Math.sqrt(x * x + y * y + z * z + 1e-6f), dx = x * far, dy = y * far, dz = z * far, d = dx * nx + dy * ny + dz * nz;
		float rx = dx - 2 * d * nx, ry = dy - 2 * d * ny, rz = dz - 2 * d * nz, turned = 1 - Math.min(1, Math.abs(d)), edge = turned * turned;
		edge = edge * edge * turned;
		float much = Math.min(1, look.shine() + (1 - look.shine()) * edge * .55f);
		float er, eg, eb;
		if (ry > 0) { float up = Math.min(1, ry * 1.6f); er = 1 - .42f * up; eg = 1 - .25f * up; eb = 1 - .04f * up; }
		else { float down = Math.min(1, -ry * 5); er = 1 - .72f * down; eg = 1 - .70f * down; eb = 1 - .72f * down; }
		float glint = 0;
		if (s.sun > 0) { float h = rx * s.sunX + ry * s.sunY; if (h > .93f) { float g = (h - .93f) / .07f; glint = g * g * g * s.sun * Math.min(1, .35f + look.shine() * 2); } }
		if (coat) {
			float alpha = Math.min(1, much * (ry > 0 ? 1 : .35f) + glint);
			return (int) (alpha * 255) << 24 | part(er) << 16 | part(eg) << 8 | part(eb);
		}
		float metal = look.metal(), r = look.r() / 255f, g = look.g() / 255f, b = look.b() / 255f;
		float or = r * (1 - much) + er * much * (1 - metal + metal * r) + glint, og = g * (1 - much) + eg * much * (1 - metal + metal * g) + glint, ob = b * (1 - much) + eb * much * (1 - metal + metal * b) + glint;
		int alpha = look.a() == 255 ? 255 : Math.min(255, look.a() + (int) (much * 150 + glint * 255));
		return alpha << 24 | part(or) << 16 | part(og) << 8 | part(ob);
	}

	private static int part(float v) { return v <= 0 ? 0 : v >= 1 ? 255 : (int) (v * 255); }

	/** Light around the lamps. */
	private static void lamps(State s, Shape shape, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		boolean front = on(s, Car.LIGHTS), brake = on(s, Car.BRAKE | Car.HAND);
		if (!front && !brake || s.inside) return;
		for (int side = -1; side <= 1; side += 2) {
			if (front) glow(pose, out, camera, side * shape.head[0], shape.head[1], shape.head[2] + .1f, .62f, 0xe0fff6dc);
			glow(pose, out, camera, side * shape.tail[0], shape.tail[1], shape.tail[2] - .1f, brake ? .55f : .34f, brake ? 0xf0ff2a1c : 0xa0e01810);
		}
	}

	private static void glow(PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, float x, float y, float z, float size, int color) {
		pose.pushPose();
		pose.translate(x, y, z);
		// Seen only from the side on which the lamp is, and turned towards whoever looks.
		Matrix4f m = pose.last().pose();
		Vec3 to = new Vec3(-m.m30(), -m.m31(), -m.m32()).normalize();
		float facing = (float) (m.m20() * to.x + m.m21() * to.y + m.m22() * to.z) * Math.signum(z);
		if (facing > .05f) {
			Matrix4f flat = new Matrix4f().translation(m.m30() + (float) to.x * .12f, m.m31() + (float) to.y * .12f, m.m32() + (float) to.z * .12f).rotate(camera.orientation);
			int a = (int) ((color >>> 24) * Math.min(1, facing * 2)), c = a << 24 | color & 0xffffff;
			out.submitCustomGeometry(pose, GLOW, (at, v) -> {
				for (int i = 0; i < 4; i++) {
					int u = i == 1 || i == 2 ? 1 : 0, w = i / 2;
					v.addVertex(flat, (u * 2 - 1) * size, (w * 2 - 1) * size, 0).setColor(c).setUv(u, 1 - w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(0, 1, 0);
				}
			});
		}
		pose.popPose();
	}
}
