package dev.season.client.jobs;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import dev.season.jobs.PosterBlock;
import dev.season.jobs.PosterBlockEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Prints face, name, sum and time onto the paper, which is an ordinary block model. */
final class PosterRenderer implements BlockEntityRenderer<PosterBlockEntity, PosterRenderer.State> {
	/** How far away the small print can still be read, squared. */
	private static final double READ = 20 * 20;

	static final class State extends BlockEntityRenderState {
		private PosterBlockEntity.Face face;
		private Identifier skin;
		private boolean near;
	}

	@Override public State createRenderState() { return new State(); }

	@Override public void extractRenderState(PosterBlockEntity be, State s, float partialTick, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, crumbling);
		s.face = be.face();
		s.skin = s.face.who().map(Faces::skin).orElse(null);
		s.near = be.getBlockPos().getCenter().distanceToSqr(camera) < READ;
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.face == null) return;
		PosterBlockEntity.Face f = s.face;
		stack.pushPose();
		stack.translate(.5f, .5f, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(-s.blockState.getValue(PosterBlock.FACING).toYRot()));
		// From here on one unit is one pixel of the 64 pixels wide picture, the origin is the upper left corner of the paper, and y goes down.
		stack.scale(1 / 64f, -1 / 64f, 1 / 64f);
		stack.translate(Posters.LEFT - 32, Posters.TOP - 32, -32 + 2.4f);
		if (s.skin != null) {
			int tint = f.over() ? 0xffa8957a : Posters.OLD;
			out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(s.skin), (p, v) -> {
				face(p, v, 8, .02f, tint, s.lightCoords);
				face(p, v, 40, .15f, tint, s.lightCoords);
			});
		} else line(out, stack, "?", Posters.W / 2f, Posters.FACE_Y + Posters.FACE / 2f, Posters.FACE * .7f, Posters.FACE, Posters.SOFT, 0, s.lightCoords);
		line(out, stack, Posters.sum(f), Posters.W / 2f, Posters.SUM_Y, Posters.SUM, Posters.WIDTH, f.over() ? Posters.SOFT : Posters.MONEY, 0, s.lightCoords);
		if (s.near) {
			line(out, stack, Posters.name(f), Posters.W / 2f, Posters.NAME_Y, Posters.NAME, Posters.WIDTH, Posters.INK, 0, s.lightCoords);
			line(out, stack, Posters.time(f), Posters.W / 2f, Posters.TIME_Y, Posters.TIME, Posters.WIDTH, Posters.INK, 0, s.lightCoords);
		}
		if (!Posters.stamp(f).isEmpty()) {
			stack.translate(Posters.W / 2f, Posters.FACE_Y + Posters.FACE / 2f, .5f);
			stack.mulPose(Axis.ZP.rotationDegrees(-13));
			line(out, stack, Posters.stamp(f), 0, 0, 7, 38, Posters.STAMP, Posters.FADED, s.lightCoords);
		}
		stack.popPose();
	}

	/** The front of a head out of the skin. @param u 8 for the face, 40 for the layer above it */
	private static void face(PoseStack.Pose p, VertexConsumer v, int u, float z, int tint, int light) {
		float x0 = Posters.FACE_X, y0 = Posters.FACE_Y, x1 = x0 + Posters.FACE, y1 = y0 + Posters.FACE, u0 = u / 64f, u1 = (u + 8) / 64f, v0 = 8 / 64f, v1 = 16 / 64f;
		vertex(p, v, x0, y1, z, u0, v1, tint, light);
		vertex(p, v, x1, y1, z, u1, v1, tint, light);
		vertex(p, v, x1, y0, z, u1, v0, tint, light);
		vertex(p, v, x0, y0, z, u0, v0, tint, light);
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer out, float x, float y, float z, float u, float v, int color, int light) {
		out.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, 1);
	}

	/** One line of text around its middle. Needs a stack where y goes down. @param behind the colour behind the letters, 0 = nothing */
	static void line(SubmitNodeCollector out, PoseStack stack, String s, float x, float y, float high, float wide, int color, int behind, int light) {
		int w = Theme.font().width(s);
		if (w == 0) return;
		float scale = Math.min(high / 7, wide / w);
		stack.pushPose();
		stack.translate(x, y - 3.5f * scale, .15f);
		stack.scale(scale, scale, scale);
		out.submitText(stack, -w / 2f, 0, Theme.fit(s, 10_000), false, Font.DisplayMode.POLYGON_OFFSET, light, color, behind, 0);
		stack.popPose();
	}
}
