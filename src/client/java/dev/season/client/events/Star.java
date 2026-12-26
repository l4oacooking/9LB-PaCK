package dev.season.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.Season;
import dev.season.events.Events;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The light that falls from the sky with a tail of fire behind it. Everybody in the overworld can see it, however far away it comes down. */
final class Star {
	private static final RenderType GLOW = RenderTypes.entityTranslucentEmissive(Season.id("textures/entity/events/glow.png")), CORE = RenderTypes.entityTranslucentEmissive(Season.id("textures/entity/events/star.png"));
	private static final int TAIL = 34;

	private Star() {}

	/** Where it is, so many seconds before it lands: down, and across the sky. */
	private static Vec3 place(Vec3 at, double seconds, double way) { return at.add(Math.cos(way) * seconds * 10, seconds * 11 + seconds * seconds * .15, Math.sin(way) * seconds * 10); }

	static void draw(WorldRenderContext c) {
		Minecraft mc = Minecraft.getInstance();
		Events.Now now = Current.now;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), falls = Current.falls(partial);
		if (falls <= 0 || !now.kind().equals("crash") || mc.level == null || mc.level.dimension() != Level.OVERWORLD) return;
		Vec3 cam = c.worldState().cameraRenderState.pos, at = Vec3.atBottomCenterOf(now.at());
		Quaternionf face = c.worldState().cameraRenderState.orientation;
		double way = (now.at().getX() * 31 + now.at().getZ() * 17) % 360 * Math.PI / 180, seconds = falls / 20.0;
		// What is farther away than the land is drawn nearer and smaller, or the fog would swallow it.
		double most = mc.options.getEffectiveRenderDistance() * 16 * .72;
		for (int i = TAIL; i >= 0; i--) {
			double t = i / (double) TAIL, flicker = 1 + .16 * Math.sin((falls * 1.7 + i * 5.3)) + .1 * Math.sin(falls * .9 + i * 2.1);
			Vec3 to = place(at, seconds + t * 5, way).subtract(cam);
			double far = to.length(), near = Math.min(1, most / Math.max(1, far)), size = Math.max(3.4, far * .026) * (1 - t * .78) * flicker * near;
			int alpha = (int) (215 * Math.pow(1 - t, 1.5)), g = (int) (225 - 165 * Math.min(1, t * 1.7)), b = (int) (150 * Math.pow(1 - t, 5) + 35 * t);
			if (alpha < 6) continue;
			quad(c, GLOW, to.scale(near), face, size, alpha << 24 | 0xff0000 | g << 8 | b, 0);
		}
		Vec3 to = place(at, seconds, way).subtract(cam);
		double far = to.length(), near = Math.min(1, most / Math.max(1, far)), size = Math.max(4.5, far * .04) * near;
		quad(c, GLOW, to.scale(near * .998), face, size * 1.9, 0x70ffc070, 0);
		quad(c, CORE, to.scale(near * .995), face, size * (1 + .08 * Math.sin(falls * 2.3)), 0xffffffff, falls * .05f);
	}

	private static void quad(WorldRenderContext c, RenderType type, Vec3 at, Quaternionf face, double size, int color, float spin) {
		PoseStack pose = c.matrices();
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		pose.mulPose(face);
		pose.mulPose(new Quaternionf().rotationZ(spin));
		float s = (float) size;
		c.commandQueue().submitCustomGeometry(pose, type, (p, v) -> {
			for (int i = 0; i < 4; i++) {
				int x = i == 1 || i == 2 ? 1 : 0, y = i / 2;
				v.addVertex(p, (x * 2 - 1) * s, (y * 2 - 1) * s, 0).setColor(color).setUv(x, 1 - y).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0).setNormal(p, 0, 1, 0);
			}
		});
		pose.popPose();
	}
}
