package dev.season.test.show;

import dev.season.api.Money;
import dev.season.arena.Arena;
import dev.season.arena.Tournament;
import dev.season.games.HideAndSeek;
import dev.season.games.Hunt;
import dev.season.games.ItemRace;
import dev.season.games.Kits;
import dev.season.games.RaceListItem;
import dev.season.games.Seek;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** The matches that are played on land: last one alive, hunger games, hide and seek, manhunt and item race. */
abstract class CupsLand extends CupsBase {
	/** The bell of the village that is everybody's home. */
	protected BlockPos bell;
	/** Pieces of wild land with a good view, found by the scene "scout"; -1 = look for one. */
	protected int fightLand = -1, hungerLand = -1, huntLand = -1, raceLand = -1;

	abstract void gear();
	protected void swing() { t.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND)); }
	private int land(int known, int radius) { return known >= 0 ? known : ask(s -> { Land l = lands(wild(s), radius, 150).getFirst(); note("land for " + radius + ": " + l); return l.n(); }); }
	protected Stage middle(double up) { return ask(s -> new Stage(now().level(), Vec3.atBottomCenterOf(now().center()).add(0, up, 0), new Vec3(1, 0, 0), 0)); }
	private static boolean kill(ServerPlayer by, ServerPlayer who) { who.invulnerableTime = 0; who.stopUsingItem(); return who.hurtServer(who.level(), by == null ? who.level().damageSources().generic() : who.level().damageSources().playerAttack(by), 1000); }
	private static void put(Actor a, Vec3 at, float yaw) { a.each = null; a.at(at.x, at.y, at.z, yaw); }

	/** Photos right after a hit of these two. kinds: see CupsDuel. */
	private void hits(String name, CupsDuel d, int n, Integer... kinds) {
		hud(false);
		for (int i = 1; i <= n; i++) {
			int h = d.hits;
			for (int w = 0; w < 160 && (d.hits == h || !List.of(kinds).contains(d.kind)); w++) { if (d.hits != h) h = d.hits; t.waitTick(); }
			view(name + "-" + i);
		}
	}

	// ---- last one alive

	protected void last() {
		gear();
		nextLand(land(fightLand, 112));
		ask("last_alive", true, false, 100, nora);
		Actor[] who = { nora, milo, zed, ivy, rex, luna, finn, kai };
		answers(false, who);
		inside();
		begins();
		server(s -> clock(299));
		watch();
		Stage f = ask(s -> { Stage g = find(now().level(), now().center(), 42, 7, true); note("fight " + g); trim(g, -7, 3, 5); trim(g, 3, 9, 6); return g; });
		CupsDuel[] d = new CupsDuel[3];
		server(s -> {
			d[0] = new CupsDuel(nora, f.at(.6, -1.15), rex, f.at(-.35, 1.15), 0);
			d[1] = new CupsDuel(milo, f.at(4.6, 5.6), finn, f.at(4.2, 3.2), 25);
			d[2] = new CupsDuel(zed, f.at(5.2, -5.4), luna, f.at(5.6, -3), 50);
			Vec3 a = f.at(10, .8), b = f.at(2.6, 6.6);
			put(ivy, a, f.yaw(180)); ivy.each = new CupsHero(a, 1.5, () -> List.of(rex.p, luna.p));
			put(kai, b, f.yaw(-60)); kai.each = new CupsHero(b, 3, () -> List.of(finn.p));
		});
		fov(50);
		camera(f, -5.2, 1.2, .5, 0, 1.95, .1);
		drawn();
		hits("last-main", d[0], 6, 0, 3, 1);
		fov(62);
		camera(f, -3.5, .8, 2.2, .3, 1.35, -.4);
		hits("last-close", d[0], 5, 0, 3, 2);
		fov(45);
		camera(f, -9.5, 2.3, -2.4, 1.5, 1.7, .4);
		hits("last-wide", d[0], 4, 0, 3);
		fov(52);
		camera(f, 1.2, 1.3, 8.2, 4.8, 1.4, 3.6);
		hits("last-second", d[1], 4, 0, 3, 1);
		camera(f, .8, 1.2, -7.6, 5.5, 1.3, -4);
		hits("last-third", d[2], 4, 0, 3, 1);
		// The end: the others fall one after the other, and one is left.
		server(s -> {
			for (Actor a : who) { a.each = null; a.stop(); a.p.stopUsingItem(); }
			for (Actor a : List.of(milo, zed, ivy, luna, finn, kai, rex)) kill(nora.p, a.p);
		});
		until("somebody has won", 40, s -> is(Tournament.Phase.END));
		server(s -> {
			double[][] ring = { { 3.4, -3.4 }, { 4.6, -1.6 }, { 5, .4 }, { 4.4, 2.4 }, { 3.2, 4 }, { 2, 5 }, { 2.2, -5 } };
			int i = 0;
			put(nora, f.at(0, 0), f.yaw(170));
			nora.holds(new ItemStack(Items.DIAMOND_SWORD));
			for (Actor a : who) if (a != nora) { Vec3 at = f.at(ring[i][0], ring[i][1]); i++; put(a, at, 0); a.watch(nora.p); int k = i; a.each = x -> { if ((s.getTickCount() + k * 5) % 14 == 0) { x.jump(); x.swing(); } }; }
			nora.each = x -> { if (s.getTickCount() % 12 == 0) x.jump(); if (s.getTickCount() % 6 == 0) x.swing(); };
		});
		fov(68);
		camera(f, -4.4, .9, .3, 0, 3.1, 0);
		wait(14);
		for (int i = 1; i <= 5; i++) { hud(true); seen("last-winner-hud-" + i); hud(false); view("last-winner-" + i); wait(9); }
	}

	// ---- in the copy of the town

	/** The place in front of the well: level ground where the friends meet, with the mountain behind it. d: the way one looks, far: blocks in front of the bell. Made anew every time. */
	protected Stage plaza(Vec3 d, double far) {
		return ask(s -> {
			ServerLevel l = s.overworld();
			load(l, bell, 5);
			double y = floor(l, bell.getX() + 3, bell.getZ() + 3) - 1;
			Vec3 o = new Vec3(Mth.floor(bell.getX() + .5 - d.x * far) + .5, y, Mth.floor(bell.getZ() + .5 - d.z * far) + .5);
			java.util.Random n = new java.util.Random(3);
			for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
				double r = Math.hypot(x, z) + n.nextDouble() * .7;
				BlockPos p = BlockPos.containing(o).offset(x, 0, z);
				boolean well = p.distSqr(bell.atY(p.getY())) < 20;
				if (well || r > 14) continue;
				for (int h = 16; h >= 0; h--) { BlockState b = l.getBlockState(p.above(h)); if (r < 9.3 || b.is(net.minecraft.tags.BlockTags.LEAVES) || b.is(net.minecraft.tags.BlockTags.LOGS)) if (!b.isAir()) l.setBlock(p.above(h), of(Blocks.AIR), 18); }
				if (r > 9.3) continue;
				double w = r + n.nextDouble() * 1.6;
				l.setBlock(p.below(), of(w < 4.6 ? (n.nextInt(4) == 0 ? Blocks.COARSE_DIRT : n.nextInt(5) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH) : r > 8.4 ? (n.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE) : Blocks.GRASS_BLOCK), 18);
				for (int h = 2; h < 20; h++) { BlockPos b = p.below(h); if (h > 3 && l.getBlockState(b).isSolidRender()) break; l.setBlock(b, of(r > 8.2 ? (n.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE) : Blocks.DIRT), 18); }
				if (w > 5.2 && r < 8.2 && n.nextInt(9) == 0) l.setBlock(p, of(new Block[] { Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS }[n.nextInt(5)]), 18);
			}
			note("plaza " + o);
			return new Stage(l, o, d, 0);
		});
	}
	/** A market stall, flags, hay and lanterns around the place, so that it looks lived in. */
	protected void fair(Stage g) {
		server(s -> {
			BlockPos stall = BlockPos.containing(g.up(6, 0, -5.4));
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				boolean corner = x != 0 && z != 0;
				g.level().setBlock(stall.offset(x, 0, z), of(corner ? Blocks.SPRUCE_FENCE : x == 0 && z == 0 ? Blocks.AIR : Blocks.BARREL), 3);
				for (int y = 1; y <= 2; y++) g.level().setBlock(stall.offset(x, y, z), of(corner ? Blocks.SPRUCE_FENCE : Blocks.AIR), 3);
				g.level().setBlock(stall.offset(x, 3, z), of((x + z & 1) == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL), 3);
			}
			g.level().setBlock(stall.offset(0, 1, -1), of(Blocks.POTTED_CORNFLOWER), 3);
			g.level().setBlock(stall.offset(1, 1, 0), of(Blocks.LANTERN), 3);
			BlockPos hay = BlockPos.containing(g.up(6.4, 0, 5.2));
			int[][] bales = { { 0, 0, 0 }, { 1, 0, 0 }, { 0, 0, 1 }, { 1, 0, 1 }, { 0, 1, 0 }, { -1, 0, 1 } };
			for (int i = 0; i < bales.length; i++) g.level().setBlock(hay.offset(bales[i][0], bales[i][1], bales[i][2]), of(Blocks.HAY_BLOCK).setValue(BlockStateProperties.AXIS, i % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z), 3);
			for (double[] p : new double[][] { { 8, -2.4 }, { 8, 2.6 }, { 1.5, -8 }, { 1.5, 8 } }) {
				BlockPos b = BlockPos.containing(g.up(p[0], 0, p[1]));
				for (int y = 0; y < 3; y++) g.level().setBlock(b.above(y), of(Blocks.SPRUCE_FENCE), 3);
				g.level().setBlock(b.above(3), of(Blocks.LANTERN), 3);
			}
			for (double[] p : new double[][] { { 7.6, -.6, 0 }, { 7.6, 1.0, 1 } }) g.level().setBlock(BlockPos.containing(g.up(p[0], 0, p[1])), of(p[2] == 0 ? Blocks.RED_BANNER : Blocks.YELLOW_BANNER).setValue(BlockStateProperties.ROTATION_16, Math.floorMod(Math.round(g.yaw(180) / 22.5f), 16)), 3);
		});
		wait(3);
	}
	private static final Vec3 PEAKS = new Vec3(-Math.sqrt(.5), 0, Math.sqrt(.5));

	/** The big photo: everybody fights in the copy of their own town. */
	protected void square() {
		gear();
		Stage home = plaza(PEAKS, 11);
		fair(home);
		ask("last_alive", true, true, 100, nora);
		Actor[] who = { nora, milo, zed, ivy, rex, luna, finn, kai };
		answers(false, who);
		inside();
		begins();
		Vec3 by = copied();
		Stage f = new Stage(ask(s -> now().level()), home.o().add(by), home.d(), 0);
		server(s -> { clock(299); now().border(200, 0); });
		watch();
		CupsDuel[] d = new CupsDuel[3];
		Vec3 hay = f.up(6.9, 2, 5.7);
		server(s -> {
			d[0] = new CupsDuel(nora, f.at(.6, -1.15), rex, f.at(-.35, 1.15), 0);
			d[1] = new CupsDuel(milo, f.at(3.7, 5.2), finn, f.at(3.3, 3.0), 25);
			d[2] = new CupsDuel(zed, f.at(3.6, -5.0), luna, f.at(4.4, -2.9), 50);
			Vec3 a = f.at(6.8, .6), b = f.at(5.6, 2.0);
			put(ivy, a, f.yaw(180)); ivy.each = new CupsHero(a, 1.2, () -> List.of(rex.p, luna.p));
			put(kai, b, f.yaw(200)); kai.each = new CupsHero(b, 1.6, () -> List.of(finn.p, luna.p));
		});
		fov(50);
		camera(f, -4.6, 1.05, .4, 0, 1.95, .1);
		drawn();
		hits("fight-main", d[0], 8, 0, 3, 1);
		camera(f, -4.4, 1.3, -1.6, 1, 1.75, .3);
		hits("fight-left", d[0], 5, 0, 3);
		fov(58);
		camera(f, -3.1, .75, 1.5, .4, 1.65, -.3);
		hits("fight-close", d[0], 5, 0, 3, 2);
		fov(46);
		camera(f, -8.2, 2.4, 1.0, 1.5, 1.9, .2);
		hits("fight-wide", d[0], 5, 0, 3);
		fov(52);
		camera(f, -.6, 1.2, 6.6, 3.6, 1.6, 3.6);
		hits("fight-right", d[1], 4, 0, 3, 1);
		camera(f, .2, 1.2, -6.8, 4.2, 1.6, -3.6);
		hits("fight-luna", d[2], 4, 0, 3, 1);
		// The end: the others fall one after the other, and one is left.
		server(s -> { for (Actor a : who) { a.each = null; a.stop(); a.p.stopUsingItem(); } });
		for (Actor a : List.of(milo, zed, ivy, luna, finn, kai, rex)) { server(s -> kill(nora.p, a.p)); wait(a == kai ? 24 : 3); }
		until("somebody has won", 40, s -> is(Tournament.Phase.END));
		tidy();
		server(s -> {
			double[][] ring = { { 2.6, -3.6 }, { 3.6, -2.2 }, { 4.2, -.8 }, { 4.2, .9 }, { 3.5, 2.3 }, { 2.4, 3.6 }, { 5.6, 0 } };
			int i = 0;
			put(nora, f.at(.2, 0), f.yaw(170));
			Vec3 l = f.up(-5, 2.6, .5); nora.look(l.x, l.y, l.z);
			nora.holds(new ItemStack(Items.DIAMOND_SWORD));
			for (Actor a : who) if (a != nora) { Vec3 at = f.at(ring[i][0], ring[i][1]); i++; put(a, at, 0); a.watch(nora.p); int k = i; a.each = x -> { if ((s.getTickCount() + k * 5) % 14 == 0) { x.jump(); x.swing(); } }; }
			nora.each = x -> { if (s.getTickCount() % 16 == 0) x.jump(); if (s.getTickCount() % 6 == 0) x.swing(); };
		});
		fov(56);
		camera(f, -5.2, 1.15, .3, 0, 2.5, 0);
		wait(6);
		for (int i = 1; i <= 6; i++) { hud(true); seen("fight-winner-hud-" + i); hud(false); view("fight-winner-" + i); wait(7); }
	}

	/** From a place at home to the same one in the copy. */
	private Vec3 copied() { return ask(s -> { Object p = get(now(), "place"); BlockPos m = (BlockPos) get(p, "middle"), o = (BlockPos) get(p, "source"); return new Vec3(m.getX() - o.getX(), 0, m.getZ() - o.getZ()); }); }
	/** A free place near the bell, looking at the houses, along the blocks. */
	protected Stage square(int from, int to, int size) {
		return ask(s -> {
			ServerLevel l = s.overworld();
			Stage best = null;
			for (int x = -to; x <= to; x += 2) for (int z = -to; z <= to; z += 2) {
				double away = Math.hypot(x, z);
				if (away < from || away > to) continue;
				int px = bell.getX() + x, pz = bell.getZ() + z, y = floor(l, px, pz);
				double bad = Math.abs(y - bell.getY()) * .5;
				for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
					int h = floor(l, px + dx, pz + dz), top = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, px + dx, pz + dz);
					bad += Math.abs(h - y) + (top > h ? 1 : 0) + (l.getFluidState(new BlockPos(px + dx, h - 1, pz + dz)).isEmpty() ? 0 : 3);
				}
				Vec3 d = Math.abs(x) > Math.abs(z) ? new Vec3(-Math.signum(x), 0, 0) : new Vec3(0, 0, -Math.signum(z));
				if (best == null || -bad > best.score()) best = new Stage(l, new Vec3(px + .5, y, pz + .5), d, -bad);
			}
			note("square " + best);
			return best;
		});
	}

	protected void town() {
		gear();
		Stage home = plaza(PEAKS, 11);
		fair(home);
		ask("last_alive", true, true, 100, nora);
		Actor[] who = { nora, milo, rex, luna, finn, kai };
		answers(true, who);
		inside();
		begins();
		Vec3 by = copied();
		Stage f = new Stage(ask(s -> now().level()), home.o().add(by), home.d(), 0);
		server(s -> clock(299));
		CupsDuel[] d = new CupsDuel[2];
		server(s -> {
			now().place(me(s), f.at(-2.2, 0), f.yaw(0));
			d[0] = new CupsDuel(luna, f.at(3.6, -3.4), milo, f.at(4.6, -1.4), 5);
			d[1] = new CupsDuel(finn, f.at(4.4, 4.6), nora, f.at(3.4, 2.5), 30);
			put(kai, f.at(9, 0), f.yaw(180));
			put(rex, f.at(.3, .3), f.yaw(180));
			int[] n = { 0 };
			rex.each = a -> {
				CupsDuel.fresh(a); a.watch(me(s));
				int k = n[0]++ % 22;
				Vec3 near = f.at(-.1, .3), far = f.at(.8, .3);
				if (k == 0) a.walk(near.x, near.z);
				if (k == 2) a.jump();
				if (k == 9) { me(s).setHealth(11); me(s).invulnerableTime = 0; a.hit(me(s)); }
				if (k == 13) a.walk(far.x, far.z);
			};
		});
		fov(70);
		drawn();
		look(f.up(.3, 1.4, .1));
		wait(40);
		for (int i = 1; i <= 6; i++) {
			server(s -> { me(s).invulnerableTime = 0; now().place(me(s), f.at(-2.2, 0), me(s).getYRot()); });
			look(f.up(.3, 1.35, .15));
			wait(3 + i);
			swing();
			server(s -> { rex.p.invulnerableTime = 0; me(s).attack(rex.p); });
			seen("town-play-" + i);
		}
		server(s -> kill(me(s), milo.p));
		wait(9);
		look(f.up(.3, 1.35, .15));
		seen("town-caught");
		server(s -> { for (Actor a : who) { a.each = null; a.stop(); a.p.stopUsingItem(); } });
		for (Actor a : List.of(nora, luna, finn, kai, rex)) { server(s -> kill(me(s), a.p)); wait(3); }
		tidy();
		until("I have won", 40, s -> is(Tournament.Phase.END));
		server(s -> {
			int i = 0;
			for (Actor a : who) { double r = (i - 2.5) * 1.7; Vec3 at = f.at(3.4 - Math.abs(r) * .35, r); int k = i++; put(a, at, 0); a.watch(me(s)); a.each = x -> { if ((s.getTickCount() + k * 5) % 14 == 0) { x.jump(); x.swing(); } }; }
		});
		look(f.up(3.4, 2.9, 0));
		wait(12);
		for (int i = 1; i <= 4; i++) { hud(true); seen("town-win-" + i); wait(10); }
		t.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		look(f.up(-9, 1.0, 0));
		wait(3);
		for (int i = 1; i <= 3; i++) { swing(); seen("town-selfie-" + i); wait(8); }
		t.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
	}

	// ---- hunger games

	@SuppressWarnings("unchecked") protected void hunger() {
		nextLand(land(hungerLand, 160));
		ask("hunger_games", false, false, 50, kai);
		Actor[] who = { nora, milo, zed, ivy, rex, luna, finn, kai };
		answers(true, who);
		inside();
		Stage c = middle(1);
		fov(70);
		look(c.up(0, 2.2, 0));
		// The clock stands still until the land is drawn.
		for (int i = 0; i < 12; i++) { server(s -> clock(10)); wait(10); }
		drawn();
		look(c.up(0, 2.2, 0));
		server(s -> clock(200 - 155));
		wait(6);
		seen("hunger-ready");
		server(s -> clock(200 - 56));
		wait(4);
		seen("hunger-count");
		begins();
		List<BlockPos> chests = ask(s -> List.copyOf((List<BlockPos>) get(round(), "chests")).subList(0, 8));
		Vec3 mine = ask(s -> me(s).position());
		server(s -> race(chests, c, who));
		wait(10);
		seen("hunger-go");
		wait(12);
		seen("hunger-go-2");
		// One chest is mine.
		server(s -> {
			BlockPos near = chests.stream().min(java.util.Comparator.comparingDouble(b -> b.distToCenterSqr(mine))).orElseThrow();
			Vec3 to = Vec3.atBottomCenterOf(near), from = to.add(mine.subtract(to).multiply(1, 0, 1).normalize().scale(1.8));
			now().place(me(s), from, me(s).getYRot());
			put(kai, c.up(0, 0, 0).add(0, 4, 0), 0);
		});
		look(c.up(0, .4, 0));
		wait(4);
		seen("hunger-chest-front");
		server(s -> { BlockPos near = chests.stream().min(java.util.Comparator.comparingDouble(b -> b.distToCenterSqr(mine))).orElseThrow(); me(s).openMenu(now().level().getBlockState(near).getMenuProvider(now().level(), near)); });
		wait(12);
		seen("hunger-chest-open");
		server(s -> me(s).closeContainer());
		server(s -> { clock(601); kill(rex.p, me(s)); });
		wait(12);
		seen("hunger-out");
		server(s -> clock(40));

		// The race to the middle again, from three sides.
		double[] turn = { 0, 120, 240 };
		fov(58);
		for (int i = 0; i < 3; i++) {
			Stage v = c.turned(turn[i] + 22);
			server(s -> { int n = 0; for (Actor a : who) { double w = Math.toRadians(n * 45 + 10), r = n % 2 == 0 ? 13 : 15; n++; put(a, c.at(Math.cos(w) * r, Math.sin(w) * r), 0); a.p.getInventory().clearContent(); } race(chests, c, who); });
			camera(v, -9.5, 1.7, 3.2, 0, 1.5, 0);
			if (i == 0) drawn();
			wait(i == 0 ? 0 : 10);
			burst("hunger-race-" + (i + 1), 4, 5);
			wait(16);
			camera(v, -7.2, 1.6, -1.2, 0, 1.2, .4);
			burst("hunger-chests-" + (i + 1), 2, 6);
		}
		// All at once past the camera to the chests, with the lake behind.
		for (int k = 0; k < 2; k++) {
			Stage v = c.turned(k == 0 ? 22 : 8);
			double off = k == 0 ? 1.4 : -1.2;
			server(s -> {
				double[][] lanes = { { -8.2, -1.9 }, { -7.4, 1.3 }, { -9.2, 3.6 }, { -9.0, -4.2 }, { -11.0, -.4 }, { -10.8, 2.4 }, { 9, -6 }, { 10, 6 } };
				for (int i = 0; i < 8; i++) { put(who[i], v.at(lanes[i][0], lanes[i][1]), 0); who[i].p.getInventory().clearContent(); }
				trim(v, -17, -5, 10);
				race(chests, c, who);
				for (int i = 0; i < 6; i++) { int o = i; var then = who[i].each; who[i].each = a -> { if (a.p.level().getGameTime() % 17 == o * 3) a.jump(); then.accept(a); }; }
			});
			fov(56);
			double eye = ask(s -> v.at(-13.2, off).y - v.o().y);
			camera(v, -13.2, eye + 1.75, off, 0, 1.9, 0);
			if (k == 0) wait(2);
			burst("hunger-rush-" + (k + 1), 9, 1);
			wait(20);
		}

		// Later: they have found things, and the border comes.
		server(s -> {
			clock(11 * 1200 - 1340);
			now().border(16, 0);
			Item[][] kit = { { Items.LEATHER_HELMET, Items.IRON_CHESTPLATE, null, Items.GOLDEN_BOOTS, Items.IRON_SWORD, Items.SHIELD }, { Items.IRON_HELMET, Items.LEATHER_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, null, Items.STONE_AXE, Items.SHIELD },
				{ null, Items.CHAINMAIL_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.IRON_BOOTS, Items.IRON_AXE, Items.SHIELD }, { Items.GOLDEN_HELMET, Items.LEATHER_CHESTPLATE, null, Items.LEATHER_BOOTS, Items.BOW, null } };
			for (int i = 0; i < 8; i++) { Item[] k = kit[i % 4]; who[i].wears(k[0], k[1], k[2], k[3]).holds(k[4]); if (k[5] != null) who[i].offHand(k[5]); who[i].p.getInventory().add(new ItemStack(Items.ARROW, 32)); }
		});
		CupsDuel[] d = new CupsDuel[2];
		Stage b = c.turned(22);
		server(s -> {
			d[0] = new CupsDuel(nora, b.up(6.2, 0, -1.2), zed, b.up(5.4, 0, 1.1), 0);
			d[1] = new CupsDuel(milo, b.up(3.6, 0, 7.4), rex, b.up(5, 0, 5.8), 20);
			put(luna, b.at(9.5, -5), 0); put(finn, b.at(10.5, 4), 0);
			luna.each = x -> { if (x.there()) { Vec3 to = b.at(3.2, -5), from = b.at(10.5, -5); if (x.p.position().distanceTo(to) < 1.5) x.at(from.x, from.y, from.z, 0); x.run(to.x, to.z); } };
			finn.each = x -> { if (x.there()) { Vec3 to = b.at(4.6, 4.4), from = b.at(11, 4); if (x.p.position().distanceTo(to) < 1.5) x.at(from.x, from.y, from.z, 0); x.run(to.x, to.z); } };
			put(ivy, b.up(-1.2, 1, 0), 0); ivy.each = new CupsHero(b.up(-1.2, 1, 0), 1, () -> List.of(rex.p));
			put(kai, b.at(-4, 4), 0);
			now().border(11.5, 700);
		});
		fov(56);
		tidy();
		camera(b, 1.3, 1.9, .1, 6, 1.75, 0);
		wait(20);
		hits("hunger-border", d[0], 5, 0, 3, 1);
		camera(b, -8.5, 1.8, 2.4, 5, 1.6, 0);
		hits("hunger-border-side", d[0], 3, 0, 3);
		hud(true);
		seen("hunger-border-hud");
	}
	/** Everybody runs to a chest of their own and opens it. */
	private void race(List<BlockPos> chests, Stage c, Actor... who) {
		List<BlockPos> free = new ArrayList<>(chests);
		for (Actor a : who) {
			BlockPos b = free.stream().min(java.util.Comparator.comparingDouble(x -> x.distToCenterSqr(a.p.position()))).orElseThrow();
			free.remove(b);
			Vec3 chest = Vec3.atBottomCenterOf(b), out = chest.subtract(c.o()).multiply(1, 0, 1).normalize(), to = chest.add(out.scale(1.25));
			a.run(to.x, to.z);
			boolean[] open = { false };
			a.each = x -> {
				if (!x.there() || open[0]) { if (open[0] && x.p.getRandom().nextInt(9) == 0) x.swing(); return; }
				open[0] = true;
				x.look(chest.x, chest.y + .5, chest.z);
				x.p.openMenu(x.p.level().getBlockState(b).getMenuProvider(x.p.level(), b));
				Item[] found = { Items.IRON_SWORD, Items.GOLDEN_APPLE, Items.BOW, Items.IRON_AXE, Items.BREAD, Items.STONE_SWORD, Items.TNT, Items.DIAMOND_SWORD };
				x.holds(found[x.p.getRandom().nextInt(found.length)]);
				if (x.p.getRandom().nextBoolean()) x.p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			};
		}
	}

	// ---- hide and seek

	/** The special job goes to these, because all others had it last time. */
	private void draw(String game, Actor... special) {
		server(s -> {
			Set<UUID> had = s.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
			for (Actor a : special) had.remove(a == null ? me(s).getUUID() : a.id());
			put(dev.season.arena.Games.get(game), "lastTime", had);
		});
	}
	private static void set(Stage g, double f, double r, int y, BlockState b) { Vec3 at = g.up(f, 0, r); BlockPos p = new BlockPos(Mth.floor(at.x), Mth.floor(at.y) + y, Mth.floor(at.z)); g.level().setBlock(p, b, 3); }
	private static BlockState of(Block b) { return b.defaultBlockState(); }

	/** What the friends have built at the edge of their village: a hay store, a market cart, a hedge. */
	private void yard(Stage g) {
		server(s -> {
			for (int f = -6; f <= 9; f++) for (int r = -7; r <= 7; r++) if (Math.hypot(f, r) < 9) for (int y = 3; y >= 0; y--) { BlockPos p = BlockPos.containing(g.up(f, y, r)); if (!g.level().getBlockState(p).isAir() && g.level().getBlockState(p).getCollisionShape(g.level(), p).isEmpty()) g.level().setBlock(p, of(Blocks.AIR), 3); }
			Direction.Axis across = Math.abs(g.d().x) > .5 ? Direction.Axis.Z : Direction.Axis.X, along = across == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
			BlockState hay = of(Blocks.HAY_BLOCK), h1 = hay.setValue(BlockStateProperties.AXIS, across), h2 = hay.setValue(BlockStateProperties.AXIS, along);
			double[][] bales = { { 1, -3, 0 }, { 1, -2, 0 }, { 1, -1, 0 }, { 1, 0, 0 }, { 2, -3, 0 }, { 2, -2, 0 }, { 2, -1, 0 }, { 1, -3, 1 }, { 1, -2, 1 }, { 2, -3, 1 }, { 1, -1, 1 }, { 2, -4, 0 }, { 0, -3, 0 } };
			for (int i = 0; i < bales.length; i++) set(g, bales[i][0], bales[i][1], (int) bales[i][2], i % 3 == 0 ? h2 : i % 3 == 1 ? h1 : hay);
			// The cart: a floor on fence posts, goods and a striped roof.
			for (int r = 3; r <= 5; r++) for (int f = 2; f <= 3; f++) { set(g, f, r, 0, of(f == 2 && r == 4 ? Blocks.BARREL : Blocks.SPRUCE_PLANKS)); set(g, f, r, 3, of((r & 1) == 0 ? Blocks.WHITE_WOOL : Blocks.RED_WOOL)); }
			for (int r : new int[] { 3, 5 }) for (int f : new int[] { 2, 3 }) for (int y = 1; y <= 2; y++) set(g, f, r, y, of(Blocks.SPRUCE_FENCE));
			set(g, 2, 4, 1, of(Blocks.POTTED_CORNFLOWER)); set(g, 3, 4, 1, of(Blocks.CARVED_PUMPKIN)); set(g, 2, 2, 0, of(Blocks.BARREL)); set(g, 2, 6, 0, of(Blocks.COMPOSTER)); set(g, 3, 2, 0, of(Blocks.MELON));
			set(g, 2, 2, 1, of(Blocks.LANTERN));
			// The hedge, hollow inside.
			for (int r = -7; r <= -4; r++) for (int f = 4; f <= 6; f++) for (int y = 0; y <= 2; y++) { boolean hollow = r > -7 && r < -4 && f == 5 && y < 2 || r == -5 && f == 4 && y == 1; if (!(y == 2 && (r == -7 || f == 6))) set(g, f, r, y, hollow ? of(Blocks.AIR) : of((r + f + y) % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).setValue(BlockStateProperties.PERSISTENT, true)); }
			for (int r = -2; r <= 6; r += 1) set(g, 9, r, 0, of(Blocks.OAK_FENCE));
			for (int r : new int[] { -2, 2, 6 }) set(g, 9, r, 1, of(Blocks.LANTERN));
			for (double[] p : new double[][] { { 3, -.2 }, { 4, .8 }, { 5, .6 }, { 6, 1.2 }, { 7, .8 }, { 4, 1.6 }, { 5, 1.8 }, { 6, 0 }, { 7, 1.8 }, { 3, .8 }, { 8, 1 }, { 2, .8 }, { 1, 1 }, { 0, 1.2 }, { -1, 1 } }) set(g, p[0], p[1], -1, of(Blocks.DIRT_PATH));
		});
	}

	protected void hide() {
		Stage home = plaza(new Vec3(0, 0, 1), 12);
		yard(home);
		wait(5);
		draw("hide_and_seek", rex, null);
		ask("hide_and_seek", false, false, 50, milo);
		Actor[] who = { nora, milo, zed, ivy, rex, luna, finn, kai };
		answers(true, who);
		inside();
		begins();
		wait(62);
		seen("hide-card");
		wait(110);
		seen("hide-blind");
		Vec3 by = copied();
		Stage g = new Stage(ask(s -> now().level()), home.o().add(by), home.d(), 0);
		watch();
		Vec3 seek = ask(s -> g.at(5.2, .9));
		server(s -> {
			put(nora, g.at(-.15, -1.3), g.yaw(150)); nora.sneak(true);
			put(milo, g.at(14, -3), g.yaw(150)); milo.sneak(true);
			put(ivy, g.at(5, -5), g.yaw(180)); ivy.sneak(true);
			put(luna, g.at(4.2, 4.4), g.yaw(0)); luna.sneak(true);
			put(zed, g.at(16, 9), 0); zed.sneak(true);
			put(finn, g.at(20, -7), 0); finn.sneak(true);
			put(kai, g.at(24, 3), 0); kai.sneak(true);
			clock(Seek.COUNT - 2);
		});
		wait(6);
		Consumer<Actor> peeks = a -> { long t = a.p.level().getGameTime() % 40; Vec3 l = t < 20 ? g.up(-3, 1.2, 1.5) : g.up(-2, 1, -4); a.look(l.x, l.y, l.z); };
		server(s -> { nora.each = peeks; milo.each = peeks; Vec3 l = g.up(-3, 1.3, 0); ivy.look(l.x, l.y, l.z); });
		fov(52);
		for (int i = 0; i < 3; i++) {
			int k = i;
			server(s -> { put(rex, k == 0 ? seek : k == 1 ? g.at(3.4, 1.4) : g.at(2.6, 1.7), g.yaw(180)); Vec3 to = k == 0 ? g.at(2.7, .3) : k == 1 ? g.at(2.6, .3) : g.at(.7, 1.0); rex.walk(to.x, to.z); });
			if (i == 0) { camera(g, -3.6, 1.15, .1, 1.5, 1.3, -.1); drawn(); }
			camera(g, -3.6, 1.15, .1, 1.5, 1.3, -.1);
			wait(k == 0 ? 12 : 5);
			burst("hide-main-" + (i + 1), 3, 4);
			server(s -> { rex.stop(); Vec3 l = k == 0 ? g.up(0, 1.5, 6) : k == 1 ? g.up(-4, 1.5, 3) : g.up(-3, 1.4, 2); rex.look(l.x, l.y, l.z); });
			wait(4);
			burst("hide-look-" + (i + 1), 2, 4);
			camera(g, -2.6, .75, -3.2, 1.6, 1.15, .2);
			burst("hide-low-" + (i + 1), 1, 2);
		}
		// Inside the hedge.
		server(s -> { put(rex, g.at(2.6, -3.4), 0); rex.watch(luna.p); Vec3 l = g.up(2, 1.4, -4.4); ivy.look(l.x, l.y, l.z); });
		camera(g, 1.2, 1.5, -6.2, 4.5, 1.1, -4.6);
		fov(48);
		wait(4);
		burst("hide-hedge", 2, 5);
		// They glow, and everybody sees them through the walls.
		server(s -> { clock(Seek.COUNT + Seek.SEEK / 2 - 3); put(rex, g.at(3.4, .6), 0); put(milo, g.at(.7, 3.4), g.yaw(150)); milo.each = peeks; Vec3 l = g.up(16, 1.4, 3); rex.look(l.x, l.y, l.z); });
		fov(55);
		camera(g, -4.6, 2.3, 1.2, 8, 1.3, 0);
		wait(8);
		burst("hide-glow", 3, 5);
		// Found.
		server(s -> { put(rex, g.at(1.4, 2.0), 0); rex.watch(milo.p); put(milo, g.at(.2, 3.2), 0); milo.watch(rex.p); clock(Seek.COUNT + 100); });
		fov(55);
		camera(g, -2.6, 1.3, 1.2, .9, 1.1, 2.7);
		wait(10);
		server(s -> { rex.hit(milo.p); HideAndSeek.Run r = (HideAndSeek.Run) round(); r.mayHurt(rex.p, milo.p); });
		hud(false);
		view("hide-found-1");
		view("hide-found-2");
		wait(6);
		hud(true);
		seen("hide-found-hud");
	}

	// ---- manhunt

	protected void hunt() {
		nextLand(land(huntLand, 232));
		draw("manhunt", finn);
		ask("manhunt", false, false, 50, luna);
		answers(true, finn, rex, kai, luna);
		inside();
		begins();
		wait(68);
		seen("hunt-card");
		server(s -> clock(Hunt.HEAD_START - 2));
		wait(6);
		Stage f = ask(s -> { Stage g = find(now().level(), now().center(), 60, 9, true); note("hunt " + g); level(g, -14, 15, 5.5); return g; });
		Actor[] hunters = { rex, kai, luna };
		fov(70);
		server(s -> { now().place(me(s), f.at(-9, 0), f.yaw(0)); });
		look(f.up(6, 1.2, 0));
		drawn();
		for (int i = 1; i <= 3; i++) {
			int k = i;
			server(s -> {
				now().place(me(s), f.at(-9 + k, 0), f.yaw(0));
				put(finn, f.at(-1 + k, .4), 0); Vec3 to = f.at(12, 1.5); finn.run(to.x, to.z);
				put(rex, f.at(-5 + k, -1.7), 0); rex.run(to.x - 1, to.z); put(kai, f.at(-4.4 + k, 2.4), 0); kai.run(to.x, to.z + 1); put(luna, f.at(-7 + k, 3), 0); luna.run(to.x, to.z);
			});
			look(f.up(6, 1.25, .5));
			wait(i == 1 ? 24 : 12);
			look(f.up(8, 1.25, .6));
			seen("hunt-play-" + i);
			wait(4);
			seen("hunt-play-" + i + "b");
		}
		watch();
		drawn();
		for (int i = 0; i < 4; i++) {
			int k = i;
			double[][] cams = { { -8.5, 1.1, 1.6 }, { -8, 1.5, -2.2 }, { -5, 1.0, 4.4 }, { -9, 2.2, 0 } };
			server(s -> {
				double[][] at = { { 4.6, .2 }, { 7.6, -1.5 }, { 8.6, 1.7 }, { 10.6, -.1 } };
				Actor[] all = { finn, rex, kai, luna };
				for (int j = 0; j < 4; j++) { put(all[j], f.at(at[j][0], at[j][1]), f.yaw(180)); Vec3 to = f.at(-14, at[j][1] * .4); all[j].run(to.x, to.z); int o = j; all[j].each = a -> { long t = a.p.level().getGameTime() + o * 4; if (o > 0 && t % 12 == 0) a.swing(); if (t % (o == 0 ? 26 : 34) == 0) a.jump(); }; }
			});
			fov(k == 2 ? 58 : 48);
			camera(f, cams[i][0], cams[i][1], cams[i][2], 2, 1.45, 0);
			wait(8);
			burst("hunt-" + (i + 1), 6, 3);
		}
	}

	// ---- item race

	/** A rock with ore in it and a small mine, as one finds them everywhere, only close to the trees. */
	private static void rock(Stage g) {
		java.util.Random n = new java.util.Random(7);
		for (int f = 3; f <= 11; f++) for (int r = -9; r <= -1; r++) {
			double h = 5.6 * (1 - Math.pow((f - 7.2) / 4.6, 2) - Math.pow((r + 5) / 4.6, 2) * .8) + n.nextDouble() * .9;
			for (int y = 0; y < h; y++) {
				Block b = n.nextInt(9) == 0 ? Blocks.ANDESITE : n.nextInt(11) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE;
				if (y + 1 >= h && h > 3) b = Blocks.GRASS_BLOCK;
				set(g, f, r, y, of(b));
			}
		}
		Object[][] ore = { { Blocks.COAL_ORE, 4, -4, 1 }, { Blocks.COAL_ORE, 4, -4, 2 }, { Blocks.COAL_ORE, 4, -5, 2 }, { Blocks.IRON_ORE, 4, -6, 1 }, { Blocks.IRON_ORE, 5, -7, 2 }, { Blocks.IRON_ORE, 4, -7, 1 }, { Blocks.COPPER_ORE, 5, -3, 2 }, { Blocks.COPPER_ORE, 5, -2, 1 }, { Blocks.COAL_ORE, 5, -5, 3 } };
		for (Object[] o : ore) set(g, (int) o[1], (int) o[2], (int) o[3], of((Block) o[0]));
	}
	/** Digs at a block: cracks, crumbs and a swinging arm. */
	private static Consumer<Actor> digs(BlockPos b, int offset) {
		return a -> {
			CupsDuel.fresh(a);
			long t = a.p.level().getGameTime() + offset;
			Vec3 m = Vec3.atCenterOf(b);
			a.look(m.x, m.y, m.z);
			if (t % 5 == 0) a.swing();
			a.p.level().destroyBlockProgress(a.p.getId(), b, (int) (t / 4 % 9));
			Vec3 to = m.add(a.p.getEyePosition().subtract(m).normalize().scale(.75));
			if (t % 2 == 0) a.p.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, a.p.level().getBlockState(b)), to.x, to.y, to.z, 3, .15, .15, .15, .05);
		};
	}

	protected void items() {
		nextLand(land(raceLand, 184));
		ask("item_race", false, false, 50, ivy);
		answers(true, nora, ivy, rex, kai, luna);
		inside();
		begins();
		Stage f = ask(s -> { Stage g = find(now().level(), now().center(), 50, 8, true); note("race " + g); trim(g, -7, 8, 7); rock(g); return g; });
		Vec3 tree = ask(s -> f.at(6.4, 4.4));
		int birch = (int) (double) ask(s -> f.at(10.5, 1.2).y);
		cmd("execute in season:arena_wild run place feature minecraft:oak %d %d %d".formatted(Mth.floor(tree.x), Mth.floor(tree.y), Mth.floor(tree.z)), "execute in season:arena_wild run place feature minecraft:birch %d %d %d".formatted(Mth.floor(f.x(10.5, 1.2)), birch, Mth.floor(f.z(10.5, 1.2))));
		ItemRace.Run run = (ItemRace.Run) ask(s -> round());
		server(s -> {
			set(f, 3, 2, 0, of(Blocks.CRAFTING_TABLE));
			set(f, 3.6, 3, 0, of(Blocks.FURNACE).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.getNearest((int) -Math.round(f.d().x), 0, (int) -Math.round(f.d().z), Direction.NORTH)).setValue(BlockStateProperties.LIT, true));
			put(ivy, f.at(2.6, -4.1), 0); ivy.holds(Items.STONE_PICKAXE); ivy.each = digs(BlockPos.containing(f.up(4, 1, -4)), 0);
			put(kai, f.at(2.8, -6.6), 0); kai.holds(Items.STONE_PICKAXE); kai.each = digs(BlockPos.containing(f.up(4, 1, -6)), 3);
			put(rex, f.at(5.6, 3.1), 0); rex.holds(Items.STONE_AXE); rex.each = digs(BlockPos.containing(tree).above(), 1);
			put(luna, f.at(1.9, 2.6), 0); luna.holds(Items.OAK_PLANKS); Vec3 l = f.up(3, .9, 2.1); luna.each = a -> { a.look(l.x, l.y, l.z); if (a.p.level().getGameTime() % 9 == 0) a.swing(); };
			now().place(me(s), f.at(-3.4, .6), f.yaw(0));
			// What the others have so far, and what I have.
			for (int i = 0; i < 3; i++) nora.p.getInventory().add(new ItemStack(Kits.item(run.list().get(i).picture())));
			for (int i = 0; i < 2; i++) ivy.p.getInventory().add(new ItemStack(Kits.item(run.list().get(i).picture())));
			rex.p.getInventory().add(new ItemStack(Kits.item(run.list().get(0).picture())));
		});
		fov(70);
		look(f.up(3, 1.3, -.8));
		drawn();
		server(s -> { for (int i = 0; i < 2; i++) me(s).getInventory().add(new ItemStack(Kits.item(run.list().get(i).picture()))); });
		wait(30);
		server(s -> me(s).getInventory().add(new ItemStack(Kits.item(run.list().get(2).picture()))));
		dash(f);
		wait(12);
		look(f.up(3, 1.3, -.8));
		seen("race-play-1");
		wait(6);
		seen("race-play-2");
		t.runOnClient(mc -> RaceListItem.open.run());
		wait(12);
		app("race-list");
		close();
		watch();
		double[][] cams = { { -4.6, 1.3, 1.2, 3, 1.5, -1.4 }, { -3.4, 1.1, -1.6, 4, 1.7, -2.4 }, { -6.5, 2.0, 2.6, 3.4, 1.6, -1 }, { .4, 1.4, -8.2, 3.8, 1.3, -4.4 } };
		for (int i = 0; i < cams.length; i++) {
			dash(f);
			fov(i == 2 ? 50 : 58);
			camera(f, cams[i][0], cams[i][1], cams[i][2], cams[i][3], cams[i][4], cams[i][5]);
			if (i == 0) { drawn(); dash(f); }
			wait(5);
			burst("race-" + (i + 1), 4, 4);
		}
	}
	/** Nora has found something and runs past with it. */
	private void dash(Stage f) { server(s -> { put(nora, f.at(2.2, -2.2), 0); nora.holds(Items.IRON_PICKAXE); Vec3 to = f.at(-3.4, -.4); nora.run(to.x, to.z); }); }
}
