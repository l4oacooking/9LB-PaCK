package dev.season.client.contests;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.contests.ScreenBlock;
import dev.season.contests.ScreenBlockEntity;
import dev.season.contests.Slide;
import dev.season.contests.Wall;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A whole wall of panels: a golden frame with lamps around it, and the slide inside. Only the panel in the lower left corner draws. */
final class ScreenRenderer implements BlockEntityRenderer<ScreenBlockEntity, ScreenRenderer.State> {
	/** The frame, in pixels: how wide it is and how far it stands out. Lamps are {@link #LAMP} large. */
	private static final float EDGE = 2.5f, OUT = 2.2f, ROSE = 3.5f, LAMP = 1.5f;
	private static final double SEEN = 128;

	static final class State extends BlockEntityRenderState {
		private Direction front = Direction.NORTH;
		private int wide = 1, high = 1;
		private Slide slide;
		private double now;
		private final ItemStackRenderState thing = new ItemStackRenderState();
		private List<ItemStackRenderState> rows = List.of();
	}

	private final ItemModelResolver items;

	ScreenRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); }

	@Override public State createRenderState() { return new State(); }
	@Override public boolean shouldRenderOffScreen() { return true; }
	@Override public int getViewDistance() { return (int) SEEN; }
	@Override public boolean shouldRender(ScreenBlockEntity be, Vec3 camera) { return be.getBlockPos().getCenter().closerThan(camera, SEEN) && be.area().corner(); }

	@Override public void extractRenderState(ScreenBlockEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, cracks);
		Wall.Area a = be.area();
		s.front = be.getBlockState().getValue(ScreenBlock.FACING);
		s.wide = a.width();
		s.high = a.height();
		s.slide = be.shown();
		s.now = be.getLevel().getGameTime() + (double) partial;
		if (s.slide == null) return;
		resolve(items, s.thing, s.slide.thing(), be.getLevel());
		s.rows = s.slide.rows().stream().map(r -> { ItemStackRenderState i = new ItemStackRenderState(); resolve(items, i, r.thing(), be.getLevel()); return i; }).toList();
	}

	/** Blocks are shown as in a slot, so that one sees three sides. Flat things and photos hang like in a frame: that way a photo also shows what is written on it. */
	static void resolve(ItemModelResolver items, ItemStackRenderState to, ItemStack stack, Level level) {
		items.updateForTopItem(to, stack, ItemDisplayContext.GUI, level, null, 0);
		if (!to.isEmpty() && !to.usesBlockLight()) items.updateForTopItem(to, stack, ItemDisplayContext.FIXED, level, null, 0);
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		float w = s.wide * 16, h = s.high * 16;
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(-s.front.toYRot()));
		stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
		// Now +x is to the right and +z comes out of the glass, which is 4 pixels thick.
		stack.translate(-8, 0, -3.97f);
		if (s.slide != null) {
			stack.pushPose();
			stack.translate(EDGE, EDGE, 0);
			Scene.paint(new WallCanvas(stack, out, h - 2 * EDGE, s.thing, s.rows), s.slide, w - 2 * EDGE, h - 2 * EDGE, s.now);
			stack.popPose();
		}
		frame(stack, out, s, w, h);
		stack.popPose();
	}

	private static void quad(PoseStack.Pose p, VertexConsumer v, float[] a, float[] b, float[] c, float[] d, float u0, float v0, float u1, float v1, int light, float nx, float ny, float nz) {
		float[][] q = {a, b, c, d};
		float[] us = {u0, u1, u1, u0}, vs = {v1, v1, v0, v0};
		for (int i = 0; i < 4; i++) v.addVertex(p, q[i][0], q[i][1], q[i][2]).setColor(-1).setUv(us[i], vs[i]).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	/** One bar of the frame along +x from 0, its outer edge at y = 0 and its inner one at y = EDGE. The picture of it is one block long. */
	private static void bar(PoseStack.Pose p, VertexConsumer v, int blocks, int light) {
		for (int i = 0; i < blocks; i++) {
			float a = i * 16, b = a + 16;
			quad(p, v, new float[] {a, 0, OUT}, new float[] {b, 0, OUT}, new float[] {b, EDGE, OUT}, new float[] {a, EDGE, OUT}, 0, 0, 1, .625f, light, 0, 0, 1);
			quad(p, v, new float[] {b, EDGE, 0}, new float[] {a, EDGE, 0}, new float[] {a, EDGE, OUT}, new float[] {b, EDGE, OUT}, 0, .65f, 1, .8f, light, 0, 1, 0);
			quad(p, v, new float[] {a, 0, 0}, new float[] {b, 0, 0}, new float[] {b, 0, OUT}, new float[] {a, 0, OUT}, 0, .82f, 1, 1, light, 0, -1, 0);
		}
	}

	private static void frame(PoseStack stack, SubmitNodeCollector out, State s, float w, float h) {
		int light = s.lightCoords;
		// The bars at the bottom, on the right, at the top and on the left, each one a quarter turn further.
		float[][] at = {{0, 0, 0}, {w, 0, 90}, {w, h, 180}, {0, h, 270}};
		for (int i = 0; i < 4; i++) {
			stack.pushPose();
			stack.translate(at[i][0], at[i][1], 0);
			stack.mulPose(Axis.ZP.rotationDegrees(at[i][2]));
			int blocks = i % 2 == 0 ? s.wide : s.high;
			out.submitCustomGeometry(stack, RenderTypes.entityCutout(WallCanvas.texture("frame")), (p, v) -> bar(p, v, blocks, light));
			// A carved rose on the corner hides where two bars meet.
			out.submitCustomGeometry(stack, RenderTypes.entityCutout(WallCanvas.texture("rose")), (p, v) -> {
				float z = OUT + .35f, r = ROSE, e = .12f;
				quad(p, v, new float[] {0, 0, z}, new float[] {r, 0, z}, new float[] {r, r, z}, new float[] {0, r, z}, 0, 0, 1, 1, light, 0, 0, 1);
				quad(p, v, new float[] {r, 0, z}, new float[] {r, 0, 0}, new float[] {r, r, 0}, new float[] {r, r, z}, 1 - e, 0, 1, 1, light, 1, 0, 0);
				quad(p, v, new float[] {r, r, 0}, new float[] {0, r, 0}, new float[] {0, r, z}, new float[] {r, r, z}, 0, 0, 1, e, light, 0, 1, 0);
			});
			stack.popPose();
		}
		// Four lamps for each panel. In a show they run around the frame, for a picture they simply shine.
		boolean run = s.slide != null && s.slide.look() != Slide.Look.STILL;
		int beat = (int) (s.now / 5), all = (s.wide + s.high) * 8;
		out.submitCustomGeometry(stack, RenderTypes.entityCutout(WallCanvas.texture("lamps")), (p, v) -> {
			for (int i = 0; i < all; i++) {
				float t = i * 4 + 2, x, y;
				if (t < w) { x = t; y = EDGE / 2; } else if (t < w + h) { x = w - EDGE / 2; y = t - w; } else if (t < 2 * w + h) { x = 2 * w + h - t; y = h - EDGE / 2; } else { x = EDGE / 2; y = 2 * (w + h) - t; }
				// None below the roses.
				if ((x < ROSE || x > w - ROSE) && (y < ROSE || y > h - ROSE)) continue;
				boolean on = s.slide != null && (!run || Math.floorMod(i - beat, 3) != 0);
				float r = LAMP / 2, z = OUT + .3f, tu = on ? 0 : .5f;
				int shine = on ? WallCanvas.BRIGHT : light;
				WallCanvas.corner(p, v, x - r, y - r, z, tu, 1, -1, shine); WallCanvas.corner(p, v, x + r, y - r, z, tu + .5f, 1, -1, shine);
				WallCanvas.corner(p, v, x + r, y + r, z, tu + .5f, 0, -1, shine); WallCanvas.corner(p, v, x - r, y + r, z, tu, 0, -1, shine);
			}
		});
	}
}
