package dev.season.client.workers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.season.Season;
import dev.season.client.ui.Theme;
import dev.season.workers.Box;
import dev.season.workers.MarkingStick;
import dev.season.workers.Plan;
import dev.season.workers.Workers;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What glows in the world: the marked hole while its stick is in the hand, and ores that were left for this player. Also the words beside the stick. */
final class Marks {
	private static final RenderType GLOW = RenderTypes.entityTranslucentEmissive(Season.id("textures/entity/workers/glow.png"));
	private static final int FULL_LIGHT = 0xf000f0;
	/** Farther away the glow is smaller than a pixel. */
	private static final double FAR = 56;

	/** One side of an ore that can be seen. */
	private record Face(BlockPos pos, Direction side) {}

	private static List<GlobalPos> ores = List.of();
	private static List<Face> faces = List.of();
	private static String hint = "";
	private static long hintUntil;

	private Marks() {}

	static void ores(List<GlobalPos> list) { ores = list; look(Minecraft.getInstance()); }
	static void hint(String text) { hint = text; hintUntil = Util.getMillis() + 4500; }
	static void forget() { ores = List.of(); faces = List.of(); hint = ""; }

	static ItemStack stick(Player p) {
		for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).is(Workers.STICK)) return p.getItemInHand(h);
		return ItemStack.EMPTY;
	}

	/** Twice a second: which sides of the ores are open to the air. */
	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || ores.isEmpty()) return;
		if (mc.player.tickCount % 10 == 0) look(mc);
		if (faces.isEmpty() || mc.isPaused() || mc.level.random.nextInt(5) != 0) return;
		Face f = faces.get(mc.level.random.nextInt(faces.size()));
		if (f.pos.distToCenterSqr(mc.player.position()) > 20 * 20) return;
		double a = mc.level.random.nextDouble() - 0.5, b = mc.level.random.nextDouble() - 0.5;
		Vec3 at = Vec3.atCenterOf(f.pos).add(f.side.getStepX() * 0.55 + (f.side.getStepX() == 0 ? a : 0), f.side.getStepY() * 0.55 + (f.side.getStepY() == 0 ? b : 0), f.side.getStepZ() * 0.55 + (f.side.getStepZ() == 0 ? f.side.getStepX() == 0 && f.side.getStepY() == 0 ? 0 : b : 0));
		mc.level.addParticle(ParticleTypes.WAX_ON, at.x, at.y, at.z, 0, 0.02, 0);
	}

	private static void look(Minecraft mc) {
		if (mc.level == null || mc.player == null) { faces = List.of(); return; }
		List<Face> all = new ArrayList<>();
		for (GlobalPos g : ores) {
			if (g.dimension() != mc.level.dimension() || g.pos().distToCenterSqr(mc.player.position()) > FAR * FAR || mc.level.getBlockState(g.pos()).isAir()) continue;
			for (Direction d : Direction.values()) if (!mc.level.getBlockState(g.pos().relative(d)).isSolidRender()) all.add(new Face(g.pos(), d));
		}
		faces = all;
	}

	/** The glow on the ores: a warm light that breathes slowly, every ore at its own pace. */
	static void draw(WorldRenderContext context) {
		if (faces.isEmpty()) return;
		Vec3 eye = context.worldState().cameraRenderState.pos;
		PoseStack stack = context.matrices();
		double time = Util.getMillis() / 1000.0;
		stack.pushPose();
		stack.translate(-eye.x, -eye.y, -eye.z);
		List<Face> now = faces;
		context.commandQueue().submitCustomGeometry(stack, GLOW, (pose, out) -> {
			for (Face f : now) {
				double beat = Math.sin(time * 1.9 + Math.floorMod(f.pos.hashCode(), 63) / 10.0);
				face(pose, out, f, (int) (185 + 60 * beat));
			}
		});
		stack.popPose();
	}

	private static void face(PoseStack.Pose pose, VertexConsumer out, Face f, int alpha) {
		// Two directions along the side, and a hair in front of the ore.
		Direction d = f.side, u = d.getAxis() == Direction.Axis.Y ? Direction.EAST : d.getClockWise(), v = d.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
		float x = f.pos.getX() + 0.5f + d.getStepX() * 0.506f, y = f.pos.getY() + 0.5f + d.getStepY() * 0.506f, z = f.pos.getZ() + 0.5f + d.getStepZ() * 0.506f, h = 0.5f;
		for (int i = 0; i < 4; i++) {
			float a = i == 0 || i == 3 ? -h : h, b = i < 2 ? -h : h;
			out.addVertex(pose, x + u.getStepX() * a + v.getStepX() * b, y + u.getStepY() * a + v.getStepY() * b, z + u.getStepZ() * a + v.getStepZ() * b).setColor(alpha << 24 | 0xffffff)
				.setUv(a + h, h - b).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_LIGHT).setNormal(pose, 0, 1, 0);
		}
	}

	/** The box of the stick in the hand. Drawn by the game's own helper for lines and boxes, which needs no pictures. */
	static void box() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.options.hideGui) return;
		ItemStack stick = stick(mc.player);
		if (stick.isEmpty()) return;
		Plan plan = MarkingStick.plan(stick);
		if (plan.dim().isEmpty() || plan.dim().get() != mc.level.dimension()) return;
		float beat = (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 450.0));
		plan.chest().ifPresent(c -> Gizmos.cuboid(new AABB(c).inflate(0.02), GizmoStyle.strokeAndFill(0xff8fc46a, 3, (int) (24 + 26 * beat) << 24 | 0x8fc46a)));
		plan.a().ifPresent(a -> corner(a, beat));
		plan.b().ifPresent(b -> corner(b, beat));
		Box b = plan.box(mc.level).orElse(null);
		if (b == null) return;
		AABB all = new AABB(b.x0(), b.y0(), b.z0(), b.x1() + 1, b.y1() + 1, b.z1() + 1).inflate(0.012);
		Gizmos.cuboid(all, GizmoStyle.strokeAndFill(0xffffd37a, 3.5f, (int) (28 + 20 * beat) << 24 | 0xffb347));
		// Most of a hole is still inside the ground, so its edges can be seen through it, only fainter.
		Gizmos.cuboid(all, GizmoStyle.stroke(0x70ffb347, 2)).setAlwaysOnTop();
	}

	private static void corner(BlockPos pos, float beat) { Gizmos.cuboid(new AABB(pos).inflate(0.03), GizmoStyle.strokeAndFill(0xfffff0c0, 3, (int) (50 + 40 * beat) << 24 | 0xffe2a0)); }

	/** One or two short lines above the hotbar: what the stick does next. */
	static void hud(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
		boolean said = Util.getMillis() < hintUntil;
		ItemStack stick = stick(mc.player);
		if (stick.isEmpty() && !said) return;
		Plan plan = MarkingStick.plan(stick);
		String line, more = "";
		if (said) line = hint;
		else if (plan.dim().isPresent() && plan.dim().get() != mc.level.dimension() && (plan.a().isPresent() || plan.chest().isPresent())) { line = "The marks are in another world"; more = "Mark here to start over"; }
		else if (plan.a().isEmpty()) { line = "Right-click the first corner of the hole"; more = plan.chest().isPresent() ? "" : "Right-click a chest: things go there"; }
		else if (plan.b().isEmpty()) line = "Now the corner across from it";
		else {
			Box b = plan.box(mc.level).orElseThrow();
			line = b.w() + " x " + b.h() + " x " + b.d() + " marked" + (plan.chest().isPresent() ? "" : ", no chest yet");
			more = plan.name().isEmpty() ? "Talk to somebody who digs" : "Talk to " + plan.name() + ", or right-click the sky to call";
		}
		int most = g.guiWidth() - 24, w = Math.min(most, Math.max(Theme.font().width(line), Theme.font().width(more)) + 14), h = more.isEmpty() ? 16 : 26, x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 74 - h;
		Theme.chip(g, x, y, w, h, 0xb817110d);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, Theme.BRASS_DARK);
		Theme.textCenter(g, line, x + w / 2, y + 4, w - 8, Theme.TEXT);
		if (!more.isEmpty()) Theme.textCenter(g, more, x + w / 2, y + 15, w - 8, Theme.DIM);
	}
}
