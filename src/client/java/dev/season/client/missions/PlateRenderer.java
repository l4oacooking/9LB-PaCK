package dev.season.client.missions;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import dev.season.missions.HomeSignBlock;
import dev.season.missions.Missions;
import dev.season.missions.PlateBlockEntity;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

/** The words engraved on home signs and town stones. */
final class PlateRenderer implements BlockEntityRenderer<PlateBlockEntity, PlateRenderer.State> {
	private static final int ENGRAVED = 0xff3b260c, FADED = 0xff8a6b33, PAINTED = 0xffe9d9ae;

	/** @param y the middle of the letters and @param z the front they are on, in pixels of a block that looks north @param scale pixels of the block for one pixel of the letters */
	private record Line(FormattedCharSequence text, float y, float z, float scale, int color) {}

	static final class State extends BlockEntityRenderState {
		private List<Line> lines = List.of();
		private float turn;
	}

	@Override public State createRenderState() { return new State(); }
	@Override public int getViewDistance() { return 32; }

	private static Line line(String s, float y, float z, float most, float wide, int color) {
		FormattedCharSequence text = Theme.fit(s, 200);
		return new Line(text, y, z, Math.min(most, wide / Math.max(1, Theme.font().width(text))), color);
	}

	@Override public void extractRenderState(PlateBlockEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, crumbling);
		s.turn = -be.getBlockState().getValue(HomeSignBlock.FACING).toYRot();
		String title = be.title(), line = be.line();
		if (be.getBlockState().is(Missions.HOME_SIGN)) {
			// The post stands in the middle of its block, the other one hangs at the back of it.
			float front = be.getBlockState().getValue(HomeSignBlock.WALL) ? 14.2f : 7.2f;
			if (title.isEmpty()) s.lines = List.of();
			else if (!be.current()) s.lines = List.of(line("MOVED AWAY", 8.3f, front, .06f, 9.5f, FADED), line(title, 6.2f, front, .11f, 9.5f, FADED));
			else s.lines = List.of(line(title, 7, front, .17f, 9.6f, ENGRAVED), line(line.isEmpty() ? "HOME OF" : line, 10.6f, front + .5f, .1f, 10.6f, PAINTED));
			return;
		}
		if (!be.current()) { s.lines = List.of(line("TOWN STONE", 8.6f, 3.1f, .06f, 6.4f, FADED), line("not in use", 7.2f, 3.1f, .06f, 6.4f, FADED)); return; }
		// A long name takes two lines, as far as its words allow.
		List<FormattedCharSequence> parts = Theme.font().split(FormattedText.of(title.isEmpty() ? "Town" : title), Math.max(48, Theme.font().width(title) * 3 / 5));
		List<Line> all = new java.util.ArrayList<>();
		int n = Math.min(3, parts.size());
		float widest = 1, high = Math.min(2.4f, 5.2f / n);
		for (int i = 0; i < n; i++) widest = Math.max(widest, Theme.font().width(parts.get(i)));
		for (int i = 0; i < n; i++) all.add(new Line(parts.get(i), 8.3f + ((n - 1) / 2f - i) * high, 3.1f, Math.min(high / 10, 6.6f / widest), ENGRAVED));
		all.add(line("EVERYBODY WAKES UP HERE", 5.5f, 3.1f, .05f, 6.4f, FADED));
		s.lines = all;
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.lines.isEmpty()) return;
		Font font = Theme.font();
		stack.pushPose();
		// From here on the front of the block looks to +z, like letters do.
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(s.turn));
		for (Line l : s.lines) {
			stack.pushPose();
			stack.translate(0, l.y / 16, (8 - l.z) / 16 + .002f);
			float k = l.scale / 16;
			stack.scale(k, -k, k);
			out.submitText(stack, -font.width(l.text) / 2f, -4, l.text, false, Font.DisplayMode.POLYGON_OFFSET, s.lightCoords, l.color, 0, 0);
			stack.popPose();
		}
		stack.popPose();
	}
}
