package dev.season.client.museum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import dev.season.museum.Kinds;
import dev.season.museum.StandBlock;
import dev.season.museum.StandEntity;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Puts the exhibit on its stand and engraves the brass plate. Numbers are pixels of the models in tools/art/museum.cjs. */
final class StandRenderer implements BlockEntityRenderer<StandEntity, StandRenderer.State> {
	/** Where a plate is: its middle, its front, and the room inside its edge and screws. */
	private record Place(float y, float z, float w, float h) {}
	private static final Place PEDESTAL = new Place(8, 2.5f, 7, 4.6f), CASE = new Place(2.5f, .1f, 8.6f, 2.3f), FRAME = new Place(1.5f, 13.1f, 7, 1.9f);
	/** Cut into the brass, so dark. */
	private static final int CUT = 0xff33210c, CUT_SOFT = 0xff5d431a;

	private record Line(FormattedCharSequence text, float y, float scale, int color) {}

	static final class State extends BlockEntityRenderState {
		private final ItemStackRenderState item = new ItemStackRenderState();
		private StandBlock.Look look = StandBlock.Look.PEDESTAL;
		private int turn;
		private List<Line> lines = List.of();
	}

	private final ItemModelResolver items;
	private final Font font;

	StandRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); font = context.font(); }

	@Override public State createRenderState() { return new State(); }

	@Override public void extractRenderState(StandEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, crumbling);
		s.look = ((StandBlock) be.getBlockState().getBlock()).look;
		s.turn = be.turn();
		s.item.clear();
		if (!be.item().isEmpty()) items.updateForTopItem(s.item, be.item(), ItemDisplayContext.ON_SHELF, be.getLevel(), null, (int) be.getBlockPos().asLong());
		StandEntity.Plate plate = be.plate();
		// Nobody can read it from further away.
		if (plate.kind().isEmpty() || camera.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > 12 * 12) { s.lines = List.of(); return; }
		String name = Kinds.name(plate.kind());
		s.lines = s.look == StandBlock.Look.PEDESTAL ? lines(PEDESTAL, name, (plate.first() ? "Found by " : "Shown by ") + plate.who(), plate.first() ? "Day " + plate.day() : "") : lines(place(s.look), name, plate.line());
	}
	private static Place place(StandBlock.Look look) { return switch (look) { case PEDESTAL -> PEDESTAL; case CASE -> CASE; case FRAME -> FRAME; }; }

	/** Every line as large as the plate allows, but the first is never smaller than the others. */
	private List<Line> lines(Place p, String... texts) {
		List<String> all = java.util.Arrays.stream(texts).filter(t -> !t.isEmpty()).toList();
		float step = p.h / 16 / all.size(), most = Math.min(.0088f, step / 9.4f);
		List<Line> out = new java.util.ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			float room = p.w / 16, scale = Math.min(i == 0 ? most : most * .86f, room / Math.max(1, font.width(all.get(i))));
			// Better cut a very long name than write it too small to read.
			scale = Math.max(scale, .0042f);
			out.add(new Line(Theme.fit(all.get(i), (int) (room / scale)), p.h / 32 - step * (i + .5f) + scale * 4, scale, i == 0 ? CUT : CUT_SOFT));
		}
		return out;
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (!(s.blockState.getBlock() instanceof StandBlock)) return;
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(180 - s.blockState.getValue(StandBlock.FACING).toYRot()));
		stack.translate(-.5f, 0, -.5f);
		// From here on north is the front, as in the models.
		if (!s.item.isEmpty()) {
			stack.pushPose();
			item(s, stack);
			s.item.submit(stack, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			stack.popPose();
		}
		Place p = place(s.look);
		for (Line l : s.lines) {
			stack.pushPose();
			stack.translate(.5f, p.y / 16 + l.y, p.z / 16 - .002f);
			stack.mulPose(Axis.YP.rotationDegrees(180));
			stack.scale(l.scale, -l.scale, l.scale);
			out.submitText(stack, -font.width(l.text) / 2f, 0, l.text, false, Font.DisplayMode.POLYGON_OFFSET, s.lightCoords, l.color, 0, 0);
			stack.popPose();
		}
		stack.popPose();
	}

	/** Makes the thing as large as its place allows, whatever size its model has. */
	private static void item(State s, PoseStack stack) {
		AABB box = s.item.getModelBoundingBox();
		double w = Math.max(.01, box.getXsize()), h = Math.max(.01, box.getYsize()), d = Math.max(.01, box.getZsize());
		if (s.look == StandBlock.Look.FRAME) {
			float scale = (float) Math.min(9.2 / 16 / Math.max(w, h), 5.0 / 16 / d);
			stack.translate(.5f, .5f, 14.9f / 16);
			// Seen from the front it turns to the right, like in an item frame.
			stack.mulPose(Axis.ZP.rotationDegrees(s.turn * 45));
			stack.mulPose(Axis.YP.rotationDegrees(180));
			stack.scale(scale, scale, scale);
			stack.translate(-box.getCenter().x, -box.getCenter().y, -box.minZ);
			return;
		}
		boolean glass = s.look == StandBlock.Look.CASE;
		// Turning must not push it through the glass, so its diagonal counts.
		float scale = (float) Math.min((glass ? 11.4 : 13) / 16 / Math.hypot(w, d), (glass ? 8.4 : 12) / 16 / h);
		stack.translate(.5f, (glass ? 6 : 16) / 16f, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(180 - s.turn * 45));
		stack.scale(scale, scale, scale);
		stack.translate(-box.getCenter().x, -box.minY, -box.getCenter().z);
	}
}
