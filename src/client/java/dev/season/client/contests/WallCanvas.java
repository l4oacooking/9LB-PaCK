package dev.season.client.contests;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.contests.Layout;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/** The front of a wall of panels. The origin is the lower left corner, +z comes towards the people. Everything glows. */
final class WallCanvas extends Canvas {
	/** Far away the graphics card cannot tell thinner layers apart. */
	private static final float LAYER = .28f, FLAT = 2, SOLID = 5;
	static final int BRIGHT = LightTexture.FULL_BRIGHT;
	/** Turns the front of a flat thing towards the sky, where the game's light is full: otherwise walls to the east would be darker than walls to the south. */
	private static final Matrix3f FLAT_LIGHT = new Matrix3f().rotateX((float) Math.toRadians(-90)).rotateY((float) Math.PI);
	/** Undoes the turn of a block in a slot, so that its sides are lit as if it stood in the world. */
	private static final Matrix3f SOLID_LIGHT = new Matrix3f().rotation(new Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0)).transpose();

	private final PoseStack stack;
	private final SubmitNodeCollector out;
	private final float h;
	private final ItemStackRenderState thing;
	private final List<ItemStackRenderState> rows;

	WallCanvas(PoseStack stack, SubmitNodeCollector out, float h, ItemStackRenderState thing, List<ItemStackRenderState> rows) { this.stack = stack; this.out = out; this.h = h; this.thing = thing; this.rows = rows; }

	static Identifier texture(String name) { return Season.id("textures/entity/contests/" + name + ".png"); }

	static void corner(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, float tu, float tv, int color, int light) {
		v.addVertex(p, x, y, z).setColor(color).setUv(tu, tv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
	}

	@Override void image(String name, float x, float y, float w, float ih, float u0, float v0, float u1, float v1, int color, int layer) {
		float z = layer * LAYER, top = h - y, bottom = top - ih;
		out.submitCustomGeometry(stack, color >>> 24 == 255 ? RenderTypes.entityCutout(texture(name)) : RenderTypes.entityTranslucent(texture(name)), (p, v) -> {
			corner(p, v, x, bottom, z, u0, v1, color, BRIGHT); corner(p, v, x + w, bottom, z, u1, v1, color, BRIGHT); corner(p, v, x + w, top, z, u1, v0, color, BRIGHT); corner(p, v, x, top, z, u0, v0, color, BRIGHT);
		});
	}

	@Override void spun(String name, Layout.Box b, float angle, int color, int layer) {
		// The corners of the box reach the rim of the round picture.
		float z = layer * LAYER, half = (float) Math.hypot(b.w(), b.h()), cos = (float) Math.cos(angle) / half, sin = (float) Math.sin(angle) / half;
		float[][] c = {{b.x(), b.bottom()}, {b.right(), b.bottom()}, {b.right(), b.y()}, {b.x(), b.y()}};
		out.submitCustomGeometry(stack, RenderTypes.entityCutout(texture(name)), (p, v) -> {
			for (float[] q : c) { float dx = q[0] - b.middleX(), dy = q[1] - b.middleY(); corner(p, v, q[0], h - q[1], z, .5f + dx * cos - dy * sin, .5f + dx * sin + dy * cos, color, BRIGHT); }
		});
	}

	@Override void line(String s, float x, float y, float height, int color, int layer) {
		var line = Theme.fit(s, 9999);
		float k = height / 8;
		stack.pushPose();
		stack.translate(x, h - y, layer * LAYER);
		stack.scale(k, -k, k);
		out.submitText(stack, -Theme.font().width(line) / 2f, 0, line, false, Font.DisplayMode.POLYGON_OFFSET, BRIGHT, color, 0, 0);
		stack.popPose();
	}

	@Override void item(int which, float x, float y, float size, int layer) {
		ItemStackRenderState s = which < 0 ? thing : which < rows.size() ? rows.get(which) : null;
		if (s == null || s.isEmpty()) return;
		boolean solid = s.usesBlockLight();
		AABB box = s.getModelBoundingBox();
		float k = (float) (size / Math.max(.05, Math.max(box.getXsize(), box.getYsize())));
		// Pressed flat like a picture, but not so much that its parts fight for the same place.
		float deep = (float) Math.min(1, (solid ? SOLID : FLAT) / Math.max(.001, box.getZsize() * k));
		stack.pushPose();
		stack.translate(x, h - y, layer * LAYER + (float) box.getZsize() * k * deep / 2);
		stack.scale(k, k, k * deep);
		if (!solid) stack.mulPose(Axis.YP.rotationDegrees(180));
		stack.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
		stack.last().normal().set(solid ? SOLID_LIGHT : FLAT_LIGHT);
		s.submit(stack, out, BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		stack.popPose();
	}

	@Override void tilted(float x, float y, float degrees, Runnable what) {
		stack.pushPose();
		stack.translate(x, h - y, 0);
		stack.mulPose(Axis.ZP.rotationDegrees(-degrees));
		stack.translate(-x, y - h, 0);
		what.run();
		stack.popPose();
	}
}
