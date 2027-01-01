package dev.season.client.cars;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.cars.Car;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The black lines a sliding tyre leaves. Only a picture in this game: no block changes, and they fade away. */
final class Marks {
	private record Mark(Vec3 a, Vec3 b, Vec3 c, Vec3 d, long born, int light) {}

	private static final RenderType TYPE = RenderTypes.entityTranslucent(Shape.WHITE);
	private static final int MOST = 900, LIFE = 600;
	private static final double HALF = .11;
	private static final Deque<Mark> ALL = new ArrayDeque<>();
	/** The last edge of each wheel's line: car number * 2 + wheel. */
	private static final Map<Integer, Vec3[]> LAST = new HashMap<>();

	private Marks() {}

	static void forget() { ALL.clear(); LAST.clear(); }

	/** @param at where the tyre touches the ground, null when it does not slide */
	static void at(Car car, int wheel, Vec3 at, double yaw) {
		int key = car.getId() * 2 + wheel;
		if (at == null) { LAST.remove(key); return; }
		Minecraft mc = Minecraft.getInstance();
		Vec3 side = new Vec3(Math.cos(yaw) * HALF, 0, Math.sin(yaw) * HALF), up = at.add(0, .015, 0);
		Vec3[] now = { up.add(side), up.subtract(side) }, was = LAST.put(key, now);
		if (was == null || was[0].distanceToSqr(now[0]) > 9 || Math.abs(was[0].y - now[0].y) > .2) return;
		ALL.addLast(new Mark(was[0], was[1], now[1], now[0], mc.level.getGameTime(), LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.x, at.y + .3, at.z))));
		while (ALL.size() > MOST) ALL.removeFirst();
	}

	static void draw(WorldRenderContext c) {
		Minecraft mc = Minecraft.getInstance();
		if (ALL.isEmpty() || mc.level == null) return;
		long now = mc.level.getGameTime();
		while (!ALL.isEmpty() && (now - ALL.peekFirst().born > LIFE || now < ALL.peekFirst().born)) ALL.removeFirst();
		if (ALL.isEmpty()) return;
		Vec3 cam = c.worldState().cameraRenderState.pos;
		Mark[] marks = ALL.toArray(Mark[]::new);
		PoseStack pose = c.matrices();
		c.commandQueue().submitCustomGeometry(pose, TYPE, (p, v) -> {
			for (Mark m : marks) {
				if (m.a.distanceToSqr(cam) > 96 * 96) continue;
				int color = (int) (150 * Math.min(1, (LIFE - (now - m.born)) / 200f)) << 24 | 0x0c0c0e;
				for (Vec3 q : new Vec3[] { m.a, m.b, m.c, m.d }) v.addVertex(p, (float) (q.x - cam.x), (float) (q.y - cam.y), (float) (q.z - cam.z)).setColor(color).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(m.light).setNormal(p, 0, 1, 0);
			}
		});
	}
}
