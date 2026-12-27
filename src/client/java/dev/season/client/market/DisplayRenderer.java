package dev.season.client.market;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.season.Season;
import dev.season.api.Money;
import dev.season.client.ui.Theme;
import dev.season.market.Deal;
import dev.season.market.DisplayBlock;
import dev.season.market.Fit;
import dev.season.market.Goods;
import dev.season.market.Market;
import dev.season.market.StallEntity;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * Draws what a shop item sells and nothing else, or its price tag while it is empty. A label with the price hangs in front of the one somebody looks at.
 * A shop may have hundreds of them, so everything that does not change every frame is kept in the {@link StallEntity}: the model, how big it is and its outline.
 */
final class DisplayRenderer implements BlockEntityRenderer<StallEntity, DisplayRenderer.State> {
	private static final int FAR = 48;
	/** After so many ticks it looks again: a clock goes on, and the block below may be another one. */
	private static final int AGAIN = 20;
	/** Something that is sold out: how much of it one sees, and how white a model is that cannot be made see-through. */
	private static final float PALE = .38f, WHITE = .75f;
	private static final int GOLD = 0xffffd98a;

	/** Sides of a model and how it is turned. */
	private record Part(PoseStack.Pose pose, int[] tints, List<BakedQuad> quads) {}
	private record Line(FormattedCharSequence text, float scale, int color) {}

	/** Everything about one shop item that stays the same for a while. Never changed, only replaced, because frames in the making still use it. */
	private static final class Kept implements StallEntity.Seen {
		private DisplayRenderer by;
		private ItemStack kind;
		private BlockState state;
		private long until;
		private final ItemStackRenderState item = new ItemStackRenderState();
		private List<Part> parts;
		private boolean stood;
		private Fit fit;
		private VoxelShape outline;
		/** Only made when somebody looks at it. */
		private List<Line> lines;
		@Override public VoxelShape outline() { return outline; }
	}

	static final class State extends BlockEntityRenderState {
		private Kept kept;
		private boolean pale;
		private List<Line> lines = List.of();
	}

	private final ItemModelResolver items;
	private final Font font;
	private final ItemStack tag = new ItemStack(Market.DISPLAY);

	DisplayRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); font = context.font(); }

	@Override public State createRenderState() { return new State(); }
	@Override public int getViewDistance() { return FAR; }

	@Override public void extractRenderState(StallEntity be, State s, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		BlockEntityRenderer.super.extractRenderState(be, s, partial, camera, crumbling);
		long now = be.getLevel().getGameTime();
		// Every message of the server brings a new stack, so "the same stack" also means "nothing has changed".
		Kept k = (Kept) be.seen;
		if (k == null || k.by != this || k.kind != be.kind() || k.state != be.getBlockState() || now >= k.until || now < k.until - 2 * AGAIN) be.seen = k = keep(be, now);
		s.kept = k;
		Deal deal = be.deal();
		s.pale = !be.kind().isEmpty() && (deal.set() ? deal.packs(be.count()) : be.count()) == 0;
		s.lines = List.of();
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen == null && Minecraft.renderNames() && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(be.getBlockPos())) {
			if (k.lines == null) k.lines = lines(be);
			s.lines = k.lines;
		}
	}

	// ---- what is kept ----

	private Kept keep(StallEntity be, long now) {
		Kept k = new Kept();
		BlockPos pos = be.getBlockPos();
		k.by = this;
		k.kind = be.kind();
		k.state = be.getBlockState();
		// Not all of them in the same frame.
		k.until = now + AGAIN + Math.floorMod(pos.hashCode(), AGAIN);
		Fit.On on = Fit.On.valueOf(k.state.getValue(DisplayBlock.FACE).name());
		ItemStack what = k.kind.isEmpty() ? tag : k.kind;
		// As in an item frame. Only beds would stand on their end there, which looks right at a wall and nowhere else.
		items.updateForTopItem(k.item, what, on != Fit.On.WALL && what.is(ItemTags.BEDS) ? ItemDisplayContext.GROUND : ItemDisplayContext.FIXED, be.getLevel(), null, (int) pos.asLong());
		AABB all = k.item.getModelBoundingBox();
		Fit.Box whole = new Fit.Box(all.minX, all.minY, all.minZ, all.maxX, all.maxY, all.maxZ);
		k.parts = parts(k.item);
		Fit.Box seen = k.parts.isEmpty() ? whole : seen(k.parts, whole);
		// A carpet at a wall shows its pattern and not its edge.
		k.stood = on == Fit.On.WALL && whole.lies();
		if (k.stood) { whole = whole.stood(); seen = seen.stood(); }
		k.fit = Fit.of(seen, whole, on, on == Fit.On.FLOOR ? sink(be.getLevel(), pos.below()) : 0);
		Fit.Box o = k.fit.outline(on, DisplayBlock.yaw(k.state));
		k.outline = Shapes.create(o.x0(), o.y0(), o.z0(), o.x1(), o.y1(), o.z1());
		return k;
	}

	private static double sink(Level level, BlockPos below) {
		VoxelShape shape = level.getBlockState(below).getShape(level, below);
		return shape.isEmpty() ? 0 : Fit.sink(shape.max(Direction.Axis.Y, .5, .5));
	}

	/** The sides a model consists of, or none if it is one of those that the game draws with code of their own, like chests. */
	private static List<Part> parts(ItemStackRenderState item) {
		Scan scan = new Scan();
		try {
			item.submit(new PoseStack(), (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(), new Class<?>[] { SubmitNodeCollector.class }, scan), 0, OverlayTexture.NO_OVERLAY, 0);
		} catch (RuntimeException | LinkageError e) {
			// Another mod draws items in its own way. Then the size is a bit less exact, nothing more.
			if (!Scan.failed) Season.LOG.info("Shop items cannot look into this model", e);
			Scan.failed = true;
			return List.of();
		}
		return scan.other ? List.of() : List.copyOf(scan.parts);
	}

	/** Takes the place of the drawing and writes down what would be drawn. It goes by the kinds of the arguments, so it also understands the longer variants that Fabric adds. */
	private static final class Scan implements InvocationHandler {
		private static boolean failed;
		private final List<Part> parts = new ArrayList<>();
		private boolean other;

		@Override @SuppressWarnings("unchecked") public Object invoke(Object proxy, Method method, Object[] args) {
			if (method.getDeclaringClass() == Object.class) return switch (method.getName()) { case "equals" -> proxy == args[0]; case "hashCode" -> System.identityHashCode(proxy); default -> "Scan"; };
			if (method.getReturnType().isInstance(proxy)) return proxy;
			PoseStack at = null;
			int[] tints = null;
			List<BakedQuad> quads = List.of();
			if (args != null) for (Object a : args) {
				if (a instanceof PoseStack p) at = p;
				else if (a instanceof int[] t) tints = t;
				else if (a instanceof List<?> l && !l.isEmpty() && l.getFirst() instanceof BakedQuad) quads = (List<BakedQuad>) l;
			}
			if (at != null && tints != null && !quads.isEmpty()) parts.add(new Part(at.last().copy(), tints.clone(), List.copyOf(quads))); else other = true;
			return null;
		}
	}

	/** The box around the pixels that are not empty. Of a picture only the thin edge around the pixels says where they are; its front and back are always 16 x 16. */
	private static Fit.Box seen(List<Part> parts, Fit.Box whole) {
		double[] b = { 99, 99, 99, -99, -99, -99 };
		Vector3f v = new Vector3f();
		for (Part p : parts) for (BakedQuad q : p.quads) {
			if (whole.flat() && q.direction().getAxis() == Direction.Axis.Z) continue;
			for (int i = 0; i < 4; i++) {
				p.pose.pose().transformPosition(q.position(i), v);
				for (int a = 0; a < 3; a++) { b[a] = Math.min(b[a], v.get(a)); b[a + 3] = Math.max(b[a + 3], v.get(a)); }
			}
		}
		return b[0] > b[3] ? whole : new Fit.Box(b[0], b[1], whole.flat() ? whole.z0() : b[2], b[3], b[4], whole.flat() ? whole.z1() : b[5]);
	}

	// ---- the label ----

	private static Line line(String text, float scale, int color) { return new Line(Theme.fit(text, (int) (140 / scale)), scale, color); }

	private static List<Line> lines(StallEntity be) {
		boolean mine = be.mine(Minecraft.getInstance().player);
		ItemStack kind = be.kind();
		List<Line> out = new ArrayList<>();
		if (kind.isEmpty()) {
			out.add(line(mine ? "Empty" : "Nothing here yet", 1, Theme.TEXT));
			if (mine) out.add(line("Right-click to fill it", 1, Theme.DIM)); else if (!be.ownerName().isEmpty()) out.add(line("by " + be.ownerName(), 1, Theme.DIM));
			return out;
		}
		Deal deal = be.deal();
		int packs = deal.packs(be.count());
		out.add(line(Goods.name(kind), 1, Theme.TEXT));
		List<String> details = MarketData.details(kind);
		if (!details.isEmpty()) out.add(line(String.join(", ", details), 1, Theme.DIM));
		if (be.missing().isPresent()) {
			out.add(line(mine ? "Nobody can buy it yet" : "Closed", 1.3f, Theme.AMBER));
			if (mine) out.add(line("Licence needed: " + be.missing().get().title, 1, Theme.DIM));
		} else if (!deal.set()) {
			out.add(line("No price yet", 1.3f, Theme.AMBER));
			if (mine) out.add(line("Right-click to set one", 1, Theme.DIM));
		} else if (packs == 0) {
			out.add(line("Sold out", 1.4f, Theme.RED));
			if (mine) out.add(line("Right-click to fill it up", 1, Theme.DIM));
		} else {
			out.add(line(Money.text(deal.price()) + (deal.amount() == 1 ? "" : " for " + deal.amount()), 1.4f, GOLD));
			out.add(line(MarketData.left(deal, packs), 1, Theme.GREEN));
		}
		return out;
	}

	private void label(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		float w = 0, h = 0;
		for (Line l : s.lines) { w = Math.max(w, font.width(l.text) * l.scale); h += 10 * l.scale; }
		w = w / 2 + 5;
		h = h / 2 + 3;
		Fit.Box box = s.kept.fit.box();
		double far = camera.pos.distanceTo(Vec3.atCenterOf(s.blockPos));
		// About as large on the screen from near and from far.
		float size = (float) Math.clamp(far * .0036, .0065, .012), up = h * size + .06f;
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		if (s.blockState.getValue(DisplayBlock.FACE) == AttachFace.WALL) {
			// Flat in front of the wall, or a corner of it would stick in there.
			stack.mulPose(Axis.YP.rotationDegrees(-DisplayBlock.yaw(s.blockState)));
			stack.translate(0, box.y1() + up, -box.z0() + .06);
		} else {
			// Turned to the eye, and nearer to it than the thing, so that it is not lost in the shelf above.
			boolean hangs = s.blockState.getValue(DisplayBlock.FACE) == AttachFace.CEILING;
			stack.translate(0, hangs ? box.y0() : box.y1(), 0);
			stack.mulPose(camera.orientation);
			stack.translate(0, hangs ? -up : up, Math.min(.45, far * .3));
		}
		stack.scale(size, -size, size);
		float x = w, y = h;
		out.submitCustomGeometry(stack, RenderTypes.textBackground(), (p, v) -> {
			rect(p, v, -x, -y, x, y, 0xd817110d);
			rect(p, v, -x, -y - 1, x, -y, Theme.BRASS);
			rect(p, v, -x, y, x, y + 1, Theme.BRASS_DARK);
		});
		float at = 3 - h;
		for (Line l : s.lines) {
			stack.pushPose();
			stack.translate(0, at, 0);
			stack.scale(l.scale, l.scale, 1);
			out.order(1).submitText(stack, -font.width(l.text) / 2f, 1, l.text, false, Font.DisplayMode.POLYGON_OFFSET, LightTexture.FULL_BRIGHT, l.color, 0, 0);
			stack.popPose();
			at += 10 * l.scale;
		}
		stack.popPose();
	}

	private static void rect(PoseStack.Pose p, VertexConsumer v, float x0, float y0, float x1, float y1, int color) {
		v.addVertex(p, x0, y0, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
		v.addVertex(p, x0, y1, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
		v.addVertex(p, x1, y1, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
		v.addVertex(p, x1, y0, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
	}

	// ---- drawing ----

	@Override public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		Kept k = s.kept;
		float size = (float) k.fit.scale();
		stack.pushPose();
		stack.translate(.5f, 0, .5f);
		stack.mulPose(Axis.YP.rotationDegrees(180 - DisplayBlock.yaw(s.blockState)));
		stack.translate(k.fit.x(), k.fit.y(), k.fit.z());
		stack.scale(size, size, size);
		if (k.stood) stack.mulPose(Axis.XP.rotationDegrees(-90));
		if (!s.pale) k.item.submit(stack, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		else if (k.parts.isEmpty()) k.item.submit(stack, out, s.lightCoords, OverlayTexture.pack(WHITE, false), 0);
		else for (Part p : k.parts) pale(p, stack, out, s.lightCoords);
		stack.popPose();
		if (!s.lines.isEmpty()) label(s, stack, out, camera);
	}

	private static void pale(Part part, PoseStack stack, SubmitNodeCollector out, int light) {
		stack.pushPose();
		stack.mulPose(part.pose.pose());
		boolean picture = part.quads.getFirst().sprite().atlasLocation().equals(TextureAtlas.LOCATION_ITEMS);
		out.submitCustomGeometry(stack, picture ? Sheets.translucentItemSheet() : Sheets.translucentBlockItemSheet(), (p, v) -> {
			for (BakedQuad q : part.quads) {
				int c = q.tintIndex() >= 0 && q.tintIndex() < part.tints.length ? part.tints[q.tintIndex()] : -1;
				v.putBulkData(p, q, ARGB.redFloat(c), ARGB.greenFloat(c), ARGB.blueFloat(c), PALE, light, OverlayTexture.NO_OVERLAY);
			}
		});
		stack.popPose();
	}
}
