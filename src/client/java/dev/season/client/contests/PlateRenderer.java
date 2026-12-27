package dev.season.client.contests;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.client.ui.Theme;
import dev.season.contests.Contests;
import dev.season.contests.Engraving;
import dev.season.contests.StageBlockEntity;
import dev.season.contests.TrophyBlockEntity;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** What is engraved in the brass of stage plates and trophies. The places are those of the models in tools/art/contests.cjs. */
final class PlateRenderer<T extends BlockEntity> implements BlockEntityRenderer<T, PlateRenderer.State> {
	private static final int ENGRAVED = 0xff3b2608, SOFT = 0xff6b4c17;

	/** @param y the middle of the letters, in pixels of the block, or for a plate on the floor how far it is from the middle to the reader @param height of a letter */
	private record Line(String text, float y, float height, float wide, int color) {}

	static final class State extends BlockEntityRenderState {
		private List<Line> lines = List.of();
		private float turn;
		private boolean floor;
	}

	@Override public State createRenderState() { return new State(); }
	@Override public int getViewDistance() { return 24; }

	@Override public void extractRenderState(T be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, cracks);
		s.turn = -be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot();
		if (be instanceof StageBlockEntity stage) { s.floor = true; s.lines = List.of(new Line(stage.name(), 6.05f, 1.5f, 10.4f, ENGRAVED)); }
		else if (be instanceof TrophyBlockEntity trophy) {
			Engraving e = trophy.stack().get(Contests.ENGRAVING);
			s.floor = false;
			s.lines = e == null ? List.of() : List.of(new Line(e.award(), 3.1f, 1.05f, 6.3f, ENGRAVED), new Line(e.winner(), 1.95f, 1.15f, 6.3f, ENGRAVED));
		}
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.lines.isEmpty()) return;
		Font font = Theme.font();
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(s.turn));
		stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
		// On the floor the letters lie on their backs, with their feet towards the reader.
		if (s.floor) { stack.translate(0, 1.02f, 0); stack.mulPose(Axis.XP.rotationDegrees(-90)); } else stack.translate(0, 0, 4.33f);
		for (Line l : s.lines) {
			var text = Theme.fit(l.text, 220);
			float k = Math.min(l.height / 8, l.wide / Math.max(1, font.width(text)));
			stack.pushPose();
			stack.translate(0, s.floor ? -l.y : l.y, 0);
			stack.scale(k, -k, k);
			out.submitText(stack, -font.width(text) / 2f, -4, text, false, Font.DisplayMode.POLYGON_OFFSET, s.lightCoords, l.color, 0, 0);
			stack.popPose();
		}
		stack.popPose();
	}
}
