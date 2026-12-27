package dev.season.client.concerts;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.Season;
import dev.season.api.Money;
import dev.season.concerts.GateBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The three turning arms of a ticket gate and the sign above it. */
final class GateRenderer implements BlockEntityRenderer<GateBlockEntity, GateRenderer.S> {
	private static final RenderType ARM = RenderTypes.entityCutout(Season.id("textures/entity/concerts/gate_arm.png"));
	/** The axis leans so that one arm is level and bars the way while the other two hang down beside the case. */
	private static final float LEAN = (float) Math.acos(1 / Math.sqrt(3));

	static final class S extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		float angle;
		String name, price;
		boolean welcome;
	}

	@Override public S createRenderState() { return new S(); }
	@Override public void extractRenderState(GateBlockEntity be, S s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, cracks);
		s.facing = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
		s.angle = (float) Math.toRadians(Mth.lerp(partial, be.angleBefore, be.angle));
		s.name = be.name();
		s.welcome = be.price() > 0 && (be.free(Live.me()) || be.paid(Live.me()));
		s.price = be.price() == 0 ? "Free entry" : s.welcome ? "Welcome" : Money.text(be.price());
	}
	@Override public void submit(S s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		Draw.toFront(stack, s.facing);
		for (int i = 0; i < 3; i++) {
			stack.pushPose();
			stack.translate(5, 13.5f, 0);
			// First the arm lies level towards the other case, then it is turned around the leaning axis.
			stack.mulPose(new Quaternionf().rotationAxis(s.angle + (float) (2 * Math.PI / 3) * i, -(float) Math.cos(LEAN), -(float) Math.sin(LEAN), 0));
			stack.mulPose(new Quaternionf().rotationY((float) Math.PI));
			out.submitCustomGeometry(stack, ARM, (pose, v) -> Draw.bar(pose, v, 10.5f, .75f, s.lightCoords));
			stack.popPose();
		}
		// The dark strip of the sign is only this high, and the awning hides whatever stands out above it.
		for (int side = 0; side < 2; side++) {
			Draw.text(stack, out, side == 0 ? s.name : "Way out", side == 0 ? -2.6f : 0, 31.1f, 2.06f, 1.2f, 7.8f, 0xfff6ead0, s.lightCoords);
			if (side == 0) Draw.text(stack, out, s.price, 4.3f, 31.1f, 2.06f, 1.2f, 5, s.welcome ? 0xffa8e08a : 0xffffc85a, s.lightCoords);
			stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
		}
		stack.popPose();
	}
	@Override public int getViewDistance() { return 48; }
	/** The upper half can be in view while the lower one is not. */
	@Override public boolean shouldRenderOffScreen() { return true; }
}
