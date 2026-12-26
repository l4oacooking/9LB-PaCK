package dev.season.client.jobs;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.api.Money;
import dev.season.jobs.Jobs;
import dev.season.jobs.Trophy;
import dev.season.jobs.TrophyBlock;
import dev.season.jobs.TrophyBlockEntity;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.phys.Vec3;

/** The head on the board and the engraving on the brass plate. Board, plinth and plate are ordinary block models. */
final class TrophyRenderer implements BlockEntityRenderer<TrophyBlockEntity, TrophyRenderer.State> {
	private static final double READ = 16 * 16;
	private static final int ENGRAVED = 0xff3b2608, ENGRAVED_SOFT = 0xff5c4012;
	private final PlayerSkinRenderCache skins;
	private final SkullModelBase head;

	TrophyRenderer(BlockEntityRendererProvider.Context context) {
		skins = context.playerSkinRenderCache();
		head = SkullBlockRenderer.createModel(context.entityModelSet(), SkullBlock.Types.PLAYER);
	}

	static final class State extends BlockEntityRenderState {
		private RenderType skin;
		private Trophy story;
	}

	@Override public State createRenderState() { return new State(); }

	@Override public void extractRenderState(TrophyBlockEntity be, State s, float partialTick, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, crumbling);
		ResolvableProfile profile = be.stack().get(DataComponents.PROFILE);
		s.skin = profile == null ? PlayerSkinRenderCache.DEFAULT_PLAYER_SKIN_RENDER_TYPE : skins.getOrDefault(profile).renderType();
		s.story = be.getBlockPos().getCenter().distanceToSqr(camera) < READ ? be.stack().get(Jobs.TROPHY_STORY) : null;
	}

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		boolean wall = s.blockState.getValue(TrophyBlock.WALL);
		Direction facing = s.blockState.getValue(TrophyBlock.FACING);
		stack.pushPose();
		if (wall) stack.translate(-facing.getStepX() * 2 / 16f, 6 / 16f, -facing.getStepZ() * 2 / 16f); else stack.translate(0, 5 / 16f, 0);
		SkullBlockRenderer.submitSkull(null, facing.getOpposite().toYRot(), 0, stack, out, s.lightCoords, head, s.skin, 0, s.breakProgress);
		stack.popPose();
		if (s.story == null) return;
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		// One unit is a sixteenth of a block, y goes down from the middle of the plate, z comes towards the reader.
		stack.scale(1 / 16f, -1 / 16f, 1 / 16f);
		stack.translate(0, wall ? -3.1f : -2.7f, wall ? -5.6f : 4.7f);
		PosterRenderer.line(out, stack, s.story.name(), 0, -.65f, 1.05f, 6.6f, ENGRAVED, 0, s.lightCoords);
		PosterRenderer.line(out, stack, Money.text(s.story.sum()), 0, .75f, .85f, 6.6f, ENGRAVED_SOFT, 0, s.lightCoords);
		stack.popPose();
	}
}
