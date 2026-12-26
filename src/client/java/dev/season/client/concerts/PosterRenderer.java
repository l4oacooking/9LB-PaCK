package dev.season.client.concerts;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.concerts.PosterBlockEntity;
import dev.season.concerts.Tour;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

/** The picture and the date on a poster at a wall. */
final class PosterRenderer implements BlockEntityRenderer<PosterBlockEntity, PosterRenderer.S> {
	static final class S extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		int design;
		String title, by, name, when, price;
	}

	@Override public S createRenderState() { return new S(); }
	@Override public void extractRenderState(PosterBlockEntity be, S s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, cracks);
		s.facing = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
		Live.Show show = Live.next(be.tour());
		s.design = show == null ? 0 : Math.floorMod(show.tour().design(), Tour.DESIGNS);
		s.title = show == null ? "Coming soon" : show.tour().name();
		s.by = show == null ? "" : "by " + show.tour().hostName();
		s.name = show == null ? "" : show.stop().name();
		s.when = show == null ? "" : Live.when(show.stop());
		s.price = show == null ? "" : Live.price(show.stop().price());
	}
	@Override public void submit(S s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		Draw.toFront(stack, s.facing);
		// The paper is 14 by 28 pixels, in the middle of the two blocks.
		out.submitCustomGeometry(stack, RenderTypes.entityCutout(Paper.poster(s.design)), (pose, v) -> Draw.picture(pose, v, -7, 2, -7.35f, 14, 28, s.lightCoords));
		float z = -7.3f;
		int title = Paper.TITLE[s.design], small = Paper.SMALL[s.design];
		Draw.text(stack, out, s.title, 0, 11.6f, z, s.by.isEmpty() ? 2 : 1.9f, 12.6f, title, s.lightCoords);
		Draw.text(stack, out, s.by, 0, 9.5f, z, 1.1f, 12, small, s.lightCoords);
		Draw.text(stack, out, s.name, 0, 7.9f, z, 1.4f, 12.6f, title, s.lightCoords);
		Draw.text(stack, out, s.when, 0, 6, z, 1.4f, 12.6f, small, s.lightCoords);
		Draw.text(stack, out, s.price, 0, 4.2f, z, 1.6f, 12.6f, title, s.lightCoords);
		stack.popPose();
	}
	@Override public int getViewDistance() { return 48; }
	/** The upper half can be in view while the lower one is not. */
	@Override public boolean shouldRenderOffScreen() { return true; }
}
