package dev.season.client.races;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import dev.season.races.BoardBlock;
import dev.season.races.BoardEntity;
import dev.season.races.Time;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

/** The chalk on a board: the name of the track on the walnut at the top, and below it the best times. */
final class BoardRenderer implements BlockEntityRenderer<BoardEntity, BoardRenderer.State> {
	private static final int ENGRAVED = 0xff3b260c, CHALK = 0xfff0e8d2, SOFT = 0xff9fb0a4;
	/** The first and the last pixel one can write on, from the left edge of the board. */
	private static final float LEFT = 3.2f, RIGHT = 28.8f;

	/** @param x and y in pixels from the lower left corner of the whole board, y is the middle of the letters @param side -1 begins there, 0 in the middle, 1 ends there @param raised pixels in front of the slate */
	private record Line(FormattedCharSequence text, float x, float y, float scale, int side, float raised, int color) {}

	static final class State extends BlockEntityRenderState {
		private List<Line> lines = List.of();
		private float turn, front;
	}

	@Override public State createRenderState() { return new State(); }
	@Override public int getViewDistance() { return 48; }
	/** The writing goes far beyond the one block it belongs to. */
	@Override public boolean shouldRenderOffScreen() { return true; }

	private static Line line(String s, float x, float y, float most, float wide, int side, int color) {
		FormattedCharSequence text = Theme.fit(s, 200);
		return new Line(text, x, y, Math.min(most, wide / Math.max(1, Theme.font().width(text))), side, 0, color);
	}

	@Override public void extractRenderState(BoardEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, crumbling);
		s.turn = -be.getBlockState().getValue(BoardBlock.FACING).toYRot();
		// Where the slate is in a block that looks north: the board on posts stands in the middle of it.
		s.front = be.getBlockState().getValue(BoardBlock.WALL) ? 14 : 7;
		BoardEntity.Text t = be.text();
		List<Line> all = new ArrayList<>();
		// The brass plate stands out from the slate, by 14 - 12.75 in tools/art/races.cjs.
		Line title = line(t.name().isEmpty() ? "RACE TRACK" : t.name(), 16, 27.5f, .32f, 23, 0, ENGRAVED);
		all.add(new Line(title.text, title.x, title.y, title.scale, 0, 1.27f, title.color));
		if (t.name().isEmpty()) { all.add(line("Right-click this board", 16, 16, .22f, 24, 0, SOFT)); all.add(line("with a track book", 16, 13, .22f, 24, 0, SOFT)); }
		else if (t.rows().isEmpty()) { all.add(line(t.below(), 16, 22, .19f, 25, 0, SOFT)); all.add(line("No times yet.", 16, 14.5f, .26f, 24, 0, CHALK)); all.add(line("Be the first one!", 16, 11.3f, .22f, 24, 0, SOFT)); }
		else {
			all.add(line(t.below(), 16, 22.4f, .19f, 25, 0, SOFT));
			for (int i = 0; i < t.rows().size(); i++) {
				float y = 19.2f - i * 2.75f, k = .27f;
				Line time = line(Time.text(t.rows().get(i).ticks()), RIGHT, y, k, 12, 1, CHALK);
				all.add(line(i + 1 + "", LEFT, y, k, 4, -1, RaceHud.medal(i) == Theme.FAINT ? SOFT : RaceHud.medal(i)));
				all.add(line(t.rows().get(i).name(), LEFT + 2.8f, y, k, RIGHT - LEFT - 3.8f - Theme.font().width(time.text) * time.scale, -1, i == 0 ? 0xffffe2a0 : CHALK));
				all.add(time);
			}
		}
		s.lines = all;
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		Font font = Theme.font();
		stack.pushPose();
		// From here on the front of the block looks to +z, like letters do, and the board goes on to the right.
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(s.turn));
		stack.translate(-.5f, 0, 0);
		for (Line l : s.lines) {
			stack.pushPose();
			stack.translate(l.x / 16, l.y / 16, (8 - s.front + l.raised) / 16 + .002f);
			float k = l.scale / 16;
			stack.scale(k, -k, k);
			out.submitText(stack, -font.width(l.text) * (l.side + 1) / 2f, -4, l.text, false, Font.DisplayMode.POLYGON_OFFSET, s.lightCoords, l.color, 0, 0);
			stack.popPose();
		}
		stack.popPose();
	}
}
