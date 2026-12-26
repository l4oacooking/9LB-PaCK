package dev.season.client.concerts;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;

/** Boxes, pictures and text on blocks. Lengths are pixels, 16 to a block. */
final class Draw {
	private Draw() {}

	/** From here on: pixels, x and z from the middle of the block, +z out of its front, so +x is to the right for somebody who looks at it. */
	static void toFront(PoseStack stack, Direction facing) {
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
	}

	private static void corner(PoseStack.Pose p, VertexConsumer out, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light) {
		out.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	/** A picture that faces the front, lower left corner at x, y. */
	static void picture(PoseStack.Pose p, VertexConsumer out, float x, float y, float z, float w, float h, int light) {
		corner(p, out, x, y, z, 0, 1, 0, 0, 1, light); corner(p, out, x + w, y, z, 1, 1, 0, 0, 1, light); corner(p, out, x + w, y + h, z, 1, 0, 0, 0, 1, light); corner(p, out, x, y + h, z, 0, 0, 0, 0, 1, light);
	}

	/** A round bar along +x, eight sides, with a cap at the far end. The texture runs once along it. */
	static void bar(PoseStack.Pose p, VertexConsumer out, float length, float radius, int light) {
		int n = 8;
		for (int i = 0; i < n; i++) {
			double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n, m = (a + b) / 2;
			float ay = radius * (float) Math.cos(a), az = radius * (float) Math.sin(a), by = radius * (float) Math.cos(b), bz = radius * (float) Math.sin(b), ny = (float) Math.cos(m), nz = (float) Math.sin(m);
			corner(p, out, 0, ay, az, 0, i / 8f, 0, ny, nz, light); corner(p, out, 0, by, bz, 0, (i + 1) / 8f, 0, ny, nz, light);
			corner(p, out, length, by, bz, 1, (i + 1) / 8f, 0, ny, nz, light); corner(p, out, length, ay, az, 1, i / 8f, 0, ny, nz, light);
			corner(p, out, length, ay, az, .9f, .4f, 1, 0, 0, light); corner(p, out, length, by, bz, .9f, .5f, 1, 0, 0, light); corner(p, out, length, 0, 0, 1, .5f, 1, 0, 0, light); corner(p, out, length, 0, 0, 1, .4f, 1, 0, 0, light);
		}
	}

	/** One line of text facing the front with its middle at x and its top at y, smaller if it would be wider than {@code max}. */
	static void text(PoseStack stack, SubmitNodeCollector out, String s, float x, float y, float z, float height, float max, int color, int light) {
		var line = Theme.fit(s, 10000);
		int w = Theme.font().width(line);
		float full = height / 8, k = Math.min(full, max / Math.max(1, w));
		stack.pushPose();
		stack.translate(x, y - (full - k) * 4, z);
		stack.scale(k, -k, k);
		out.submitText(stack, -w / 2f, 0, line, false, Font.DisplayMode.POLYGON_OFFSET, light, color, 0, 0);
		stack.popPose();
	}
}
