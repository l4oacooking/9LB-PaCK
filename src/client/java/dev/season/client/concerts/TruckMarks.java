package dev.season.client.concerts;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.concerts.Area;
import dev.season.concerts.Concerts;
import dev.season.concerts.Msg;
import dev.season.concerts.TruckItem;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What one sees with a tour truck in the hand: the marked area in brass, or the stage as a glowing shape where it would unfold. */
final class TruckMarks {
	/** Corners can be marked from a distance, or one would have to climb onto the roof. */
	private static final double FAR = 40;
	private static final int BRASS = 0xffffc85a, GOOD = 0xff9be07a, BAD = 0xffff5a46;

	/** Two corners for packing. */
	static BlockPos a, b;
	/** For unfolding: quarter turns, and where it was put down to look at it closely. */
	static int turns;
	static BlockPos pinned;
	static Msg.Report report;
	private static Msg.Shape shape;
	private static UUID asked;
	private static int askedAt, ticks, usedAt = -10;

	private TruckMarks() {}

	static void init() { HudElementRegistry.addLast(Season.id("concerts_truck"), (g, delta) -> hint(g)); }
	static void clear() { a = b = pinned = null; report = null; shape = null; asked = null; turns = 0; }

	private static ItemStack truck() { LocalPlayer p = Minecraft.getInstance().player; return p != null && p.getMainHandItem().is(Concerts.TRUCK) ? p.getMainHandItem() : ItemStack.EMPTY; }
	static TruckItem.Cargo cargo() { return truck().get(Concerts.CARGO); }
	static Area area() { return a == null || b == null ? null : Area.of(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()); }

	/** The block one looks at, also far away, or null. */
	private static BlockHitResult aimed() {
		return Minecraft.getInstance().player.pick(FAR, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
	}
	/** Where the lowest corner of the load comes if it stands on the block one looks at, or null. */
	private static BlockPos corner(TruckItem.Cargo c) {
		BlockHitResult hit = aimed();
		if (hit == null) return null;
		Minecraft mc = Minecraft.getInstance();
		BlockPos at = mc.level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
		int[] xz = Area.ahead(at.getX(), at.getZ(), mc.player.getDirection().get2DDataValue(), c.w(), c.d(), turns);
		return new BlockPos(xz[0], at.getY(), xz[1]);
	}

	private static void click(float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, .4f)); }

	/** A right-click with the truck. */
	static void use() {
		// While the button is held down the game clicks again and again.
		boolean held = ticks - usedAt < 6;
		usedAt = ticks;
		if (held) return;
		Minecraft mc = Minecraft.getInstance();
		TruckItem.Cargo c = cargo();
		boolean sneaking = mc.player.isShiftKeyDown();
		if (c != null) {
			if (sneaking) { turns = turns + 1 & 3; click(1.4f); return; }
			BlockPos at = corner(c);
			if (at == null) { Live.say("Look at the ground where it should stand", true); return; }
			pinned = at;
			report = null;
			mc.setScreen(new UnfoldScreen(c));
			return;
		}
		if (sneaking) { a = b = null; report = null; click(.8f); return; }
		if (a != null && b != null) { mc.setScreen(new PackScreen()); return; }
		BlockHitResult hit = aimed();
		if (hit == null) { Live.say("Look at a block at the corner of your stage", true); return; }
		click(a == null ? 1.2f : 1.5f);
		if (a == null) a = hit.getBlockPos().immutable();
		else { b = hit.getBlockPos().immutable(); report = null; mc.setScreen(new PackScreen()); }
	}

	static void on(Msg.Shape s) { shape = s; }
	static void on(Msg.Report r) {
		if (r.done()) {
			if (r.pack()) a = b = null; else { pinned = null; turns = 0; }
			report = null;
			if (Minecraft.getInstance().screen instanceof TruckScreen s) s.onClose();
			Live.say(r.pack() ? "Packed " + r.blocks() + " blocks. Right-click the ground to unfold it again." : "Unfolded " + r.blocks() + " blocks.", false);
			return;
		}
		report = r;
		if (Minecraft.getInstance().screen instanceof TruckScreen s) s.changed();
		else if (!r.problems().isEmpty()) Live.say(r.problems().getFirst(), true);
	}

	/** Every tick: what is drawn in the world until the next one. */
	static void tick() {
		ticks++;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || truck().isEmpty()) { pinned = null; return; }
		TruckItem.Cargo c = cargo();
		if (c == null) { pinned = null; marking(mc); }
		else {
			if ((shape == null || !shape.load().equals(c.id())) && (!c.id().equals(asked) || ticks - askedAt > 40)) { asked = c.id(); askedAt = ticks; ClientNet.send(new Msg.LoadAsk(c.id(), false)); }
			BlockPos at = pinned != null ? pinned : corner(c);
			if (at != null) ghost(c, at);
		}
		if (report != null && mc.screen instanceof TruckScreen) for (BlockPos p : report.marks()) Gizmos.cuboid(new AABB(p).inflate(.02), GizmoStyle.strokeAndFill(BAD, 2, 0x55ff5a46)).setAlwaysOnTop();
	}

	private static AABB box(Area r) { return new AABB(r.x0(), r.y0(), r.z0(), r.x1() + 1, r.y1() + 1, r.z1() + 1); }

	private static void marking(Minecraft mc) {
		BlockHitResult hit = a == null || b == null ? aimed() : null;
		if (a == null) { if (hit != null) Gizmos.cuboid(new AABB(hit.getBlockPos()).inflate(.01), GizmoStyle.strokeAndFill(BRASS, 2, 0x30ffc85a)); return; }
		BlockPos to = b != null ? b : hit != null ? hit.getBlockPos() : a;
		Area r = Area.of(a.getX(), a.getY(), a.getZ(), to.getX(), to.getY(), to.getZ());
		int line = !r.fits() || report != null && !report.problems().isEmpty() ? BAD : BRASS;
		Gizmos.cuboid(box(r).inflate(.02), GizmoStyle.strokeAndFill(line, 3, line & 0xffffff | 0x22000000));
		Gizmos.cuboid(new AABB(a).inflate(.03), GizmoStyle.strokeAndFill(0xffffffff, 2, 0x40ffffff));
	}

	private static void ghost(TruckItem.Cargo c, BlockPos at) {
		int line = report == null || !(Minecraft.getInstance().screen instanceof TruckScreen) ? BRASS : report.problems().isEmpty() ? GOOD : BAD, fill = line & 0xffffff | 0x38000000;
		Area r = Area.placed(at.getX(), at.getY(), at.getZ(), c.w(), c.h(), c.d(), turns);
		Gizmos.cuboid(box(r).inflate(.02), GizmoStyle.stroke(line, 3));
		if (shape == null || !shape.load().equals(c.id())) return;
		List<Integer> n = shape.boxes();
		for (int i = 0; i + 5 < n.size(); i += 6) {
			double x0 = n.get(i), y0 = n.get(i + 1), z0 = n.get(i + 2), x1 = x0 + n.get(i + 3), y1 = y0 + n.get(i + 4), z1 = z0 + n.get(i + 5);
			Vec3 p = new Vec3(Area.turnX(x0, z0, c.w(), c.d(), turns), y0, Area.turnZ(x0, z0, c.w(), c.d(), turns)), q = new Vec3(Area.turnX(x1, z1, c.w(), c.d(), turns), y1, Area.turnZ(x1, z1, c.w(), c.d(), turns));
			// A little smaller than the blocks, so neighbours do not flicker into each other.
			Gizmos.cuboid(new AABB(p, q).move(at.getX(), at.getY(), at.getZ()).deflate(.02), GizmoStyle.fill(fill));
		}
	}

	private static void hint(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null || mc.options.hideGui || truck().isEmpty()) return;
		TruckItem.Cargo c = cargo();
		String first, second;
		if (c != null) { first = "Right-click the ground: unfold \"" + c.name() + "\""; second = "Sneak + right-click: turn it"; }
		else if (a == null) { first = "Right-click a corner of your stage"; second = "Works from a distance, too"; }
		else if (b == null) {
			BlockHitResult hit = aimed();
			Area r = hit == null ? null : Area.of(a.getX(), a.getY(), a.getZ(), hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ());
			first = "Right-click the opposite corner" + (r == null ? "" : ": " + r.size() + (r.fits() ? "" : ", too big"));
			second = "Sneak + right-click: start over";
		} else { first = "Right-click: pack this stage"; second = "Sneak + right-click: start over"; }
		int w = Math.max(Theme.font().width(first), Theme.font().width(second)) + 16, x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 92;
		Theme.chip(g, x, y, w, 24, 0xc017110d);
		g.fill(x + 1, y, x + w - 1, y + 1, Theme.BRASS_DARK);
		Theme.textCenter(g, first, x + w / 2, y + 4, w, Theme.TEXT);
		Theme.textCenter(g, second, x + w / 2, y + 14, w, Theme.DIM);
	}
}
