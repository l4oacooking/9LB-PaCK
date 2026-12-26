package dev.season.client.market;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.market.Deal;
import dev.season.market.Goods;
import dev.season.market.StallBlock;
import dev.season.market.StallEntity;
import java.util.ArrayList;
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

/** Lays the goods into the slanted tray of a stall, one for each pack that is left, and writes the slate below it. Numbers are pixels of the model in tools/art/market.cjs. */
final class StallRenderer implements BlockEntityRenderer<StallEntity, StallRenderer.State> {
	/** The tray: its front edge, how steep it is, and the middle of its six places. */
	private static final float TRAY_Y = 14, TRAY_Z = 3, SLOPE = 22.5f, FLOOR = .55f, SIZE = 3.9f;
	private static final float[][] PLACES = { { 8, 2.6f }, { 3.65f, 2.6f }, { 12.35f, 2.6f }, { 8, 8.55f }, { 3.65f, 8.55f }, { 12.35f, 8.55f } };
	/** The slate: middle, front, width. */
	private static final float SLATE_Y = 7.1f, SLATE_Z = .72f, SLATE_W = 11;
	private static final int CHALK = 0xffefe8d6, CHALK_DIM = 0xffa9ab9c, CHALK_RED = 0xffff9c86, CHALK_GOLD = 0xffffd98a;

	private record Line(FormattedCharSequence text, float y, float scale, int color) {}

	static final class State extends BlockEntityRenderState {
		private final ItemStackRenderState item = new ItemStackRenderState();
		private int shown;
		private long seed;
		private List<Line> lines = List.of();
	}

	private final ItemModelResolver items;
	private final Font font;

	StallRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); font = context.font(); }

	@Override public State createRenderState() { return new State(); }

	@Override public void extractRenderState(StallEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, crumbling);
		Deal deal = be.deal();
		int count = be.count();
		s.seed = be.getBlockPos().asLong();
		// Before there is a price the owner already sees what is in it.
		s.shown = be.kind().isEmpty() ? 0 : deal.set() ? deal.shown(count, PLACES.length) : Math.min(count, 1);
		s.item.clear();
		if (s.shown > 0) items.updateForTopItem(s.item, be.kind(), ItemDisplayContext.ON_SHELF, be.getLevel(), null, (int) s.seed);
		s.lines = camera.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) < 24 * 24 ? lines(be, deal, count) : List.of();
	}

	private List<Line> lines(StallEntity be, Deal deal, int count) {
		if (be.kind().isEmpty()) return List.of(line(be.owner() == null ? "" : be.ownerName(), -9, 1, CHALK), line("opens soon", 3, 1, CHALK_DIM));
		List<Line> out = new ArrayList<>();
		boolean open = be.missing().isEmpty() && deal.set() && deal.packs(count) > 0;
		out.add(line(Goods.name(be.kind()), -20, 1, CHALK));
		if (be.missing().isPresent()) out.add(line("Closed", -7, 1.6f, CHALK_RED));
		else if (!deal.set()) out.add(line("No price yet", -5, 1.2f, CHALK_DIM));
		else if (!open) out.add(line("Sold out", -7, 1.6f, CHALK_RED));
		else out.add(line(Money.text(deal.price()), -8, 1.9f, CHALK_GOLD));
		out.add(line(open ? deal.amount() == 1 ? "each" : "for " + deal.amount() : "by " + be.ownerName(), 11, 1, CHALK_DIM));
		return out;
	}

	/** Made smaller if it is too wide, and cut only if that would make it too small to read. */
	private Line line(String text, float y, float scale, int color) {
		float room = SLATE_W / 16 / LETTER, wide = font.width(text) * scale;
		if (wide <= room) return new Line(Theme.fit(text, 9999), y, scale, color);
		float small = Math.max(.7f, scale * room / wide);
		return new Line(Theme.fit(text, (int) (room / small)), y + 4 * (scale - small), small, color);
	}
	/** Size of one pixel of the font, in blocks. */
	private static final float LETTER = .0092f;

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(180 - s.blockState.getValue(StallBlock.FACING).toYRot()));
		stack.translate(-.5f, 0, -.5f);
		// From here on north is the front, as in the model.
		if (s.shown > 0) {
			AABB box = s.item.getModelBoundingBox();
			double widest = Math.max(.01, Math.max(box.getXsize(), box.getYsize()));
			// Flat things lie back in the straw, so that a customer sees them from above; blocks stand on it.
			boolean flat = box.getZsize() < widest * .35;
			float scale = (float) ((flat ? SIZE : SIZE * .88f) / 16 / Math.max(widest, box.getZsize()));
			for (int i = 0; i < s.shown; i++) {
				long r = s.seed * 31 + i * 0x9e3779b97f4a7c15L;
				float turn = ((r >>> 40) % 100 / 100f - .5f) * 16;
				stack.pushPose();
				stack.translate(0, TRAY_Y / 16, TRAY_Z / 16);
				stack.mulPose(Axis.XP.rotationDegrees(-SLOPE));
				stack.translate(PLACES[i][0] / 16, FLOOR / 16, PLACES[i][1] / 16);
				stack.mulPose(Axis.YP.rotationDegrees(turn));
				if (flat) { stack.translate(0, 0, -1.6f / 16); stack.mulPose(Axis.XP.rotationDegrees(45 + SLOPE)); }
				stack.mulPose(Axis.YP.rotationDegrees(180));
				stack.scale(scale, scale, scale);
				stack.translate(-box.getCenter().x, -box.minY, -box.getCenter().z);
				s.item.submit(stack, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
				stack.popPose();
			}
		}
		if (!s.lines.isEmpty()) {
			stack.translate(.5f, SLATE_Y / 16, SLATE_Z / 16 - .002f);
			stack.mulPose(Axis.YP.rotationDegrees(180));
			stack.scale(LETTER, -LETTER, LETTER);
			for (Line l : s.lines) {
				stack.pushPose();
				stack.translate(0, l.y, 0);
				stack.scale(l.scale, l.scale, 1);
				out.submitText(stack, -font.width(l.text) / 2f, 0, l.text, false, Font.DisplayMode.POLYGON_OFFSET, s.lightCoords, l.color, 0, 0);
				stack.popPose();
			}
		}
		stack.popPose();
	}
}
