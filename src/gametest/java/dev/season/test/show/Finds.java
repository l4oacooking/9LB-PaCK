package dev.season.test.show;

import dev.season.api.Clock;
import dev.season.api.News;
import dev.season.client.phone.PhoneApps;
import dev.season.events.Cart;
import dev.season.events.CartEntity;
import dev.season.events.Crash;
import dev.season.events.Fishing;
import dev.season.events.MoneyBagItem;
import dev.season.events.Moon;
import dev.season.events.Reporter;
import dev.season.events.Route;
import dev.season.museum.Museum;
import dev.season.museum.StandBlock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Photos of the surprises, the newspaper, the museum and the treasure hunts. */
public class Finds extends FindsKit {
	/** A place and the way the camera looks at it. ahead = away from the camera, right = right in the picture. */
	record View(Vec3 c, double fx, double fz) {
		static View of(BlockPos c, Direction d) { return new View(Vec3.atBottomCenterOf(c), d.getStepX(), d.getStepZ()); }
		static View of(Vec3 c, double degrees) { return new View(c, Math.sin(Math.toRadians(degrees)), -Math.cos(Math.toRadians(degrees))); }
		Vec3 p(double ahead, double right, double up) { return c.add(fx * ahead - fz * right, up, fz * ahead + fx * right); }
		/** On the ground there. */
		Vec3 g(ServerLevel l, double ahead, double right) { Vec3 p = p(ahead, right, 0); return new Vec3(p.x, top(l, (int) Math.floor(p.x), (int) Math.floor(p.z)).getY(), p.z); }
	}

	private final Map<String, BlockPos> places = new HashMap<>();
	private BlockPos place(String name) {
		return places.computeIfAbsent(name, n -> switch (n) {
			case "crash" -> spot(Biomes.CHERRY_GROVE, 140, flatWithHills(14));
			case "cart" -> spot(Biomes.MEADOW, 140, flatWithHills(20));
			case "pond" -> spot(Biomes.FLOWER_FOREST, 140, flatWithHills(16));
			case "hall" -> spot(Biomes.PLAINS, 160, flatWithHills(24));
			// The sea in the west, so that the sun goes down over it, and dry land behind the camera.
			case "beach" -> spot(Biomes.BEACH, 160, (at, h) -> {
				double bad = Math.abs(at.getY() - 65) * 2;
				for (int d : new int[] { 14, 24, 40, 70 }) for (int z : new int[] { -d / 2, 0, d / 2 }) bad += Math.max(0, h.applyAsInt(-d, z) - 60) * .6;
				for (int d : new int[] { -5, 5 }) bad += (Math.abs(h.applyAsInt(d, 0) - at.getY()) + Math.abs(h.applyAsInt(0, d) - at.getY())) * 2;
				bad += Math.max(0, 64 - h.applyAsInt(16, 0)) * 2;
				return bad;
			});
			default -> throw new IllegalArgumentException(n);
		});
	}

	@Override protected void scenes() {
		server(FindsKit::quiet);
		if (ONLY.contains("scout")) scene("scout", this::scout);
		scene("news x", this::news);
		scene("crash x", this::crash);
		scene("cart x", this::cart);
		scene("star x", this::star);
		scene("hall x", this::hall);
		scene("fishing a", this::fishing);
		scene("hunt a", this::hunt);
		scene("moon x", this::moon);
	}

	private void scout() {
		for (String n : List.of("crash", "cart", "pond", "hall", "beach")) {
			BlockPos m = place(n);
			for (Direction d : Direction.Plane.HORIZONTAL) {
				View v = View.of(m, d);
				camera(null, v.p(-9, 0, 2.6), v.p(0, 0, 2));
				if (d == Direction.NORTH) drawn(); else wait(12);
				photo("scout_" + n + "_" + d.getName().charAt(0));
			}
		}
	}

	private void at(Actor a, ServerLevel l, View v, double ahead, double right) { Vec3 p = v.g(l, ahead, right); a.at(p.x, p.y, p.z, 0); }
	private static void runTo(Actor a, View v, double ahead, double right) { Vec3 p = v.p(ahead, right, 0); a.run(p.x, p.z); a.p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new Vec3(p.x, a.p.getEyeY() - .4, p.z)); }

	// ---- the crash ----

	private static Crash.Run falling(net.minecraft.server.MinecraftServer s, BlockPos at, long ticks) { long now = Clock.now(s); return new Crash.Run(at, at, now + ticks, now + ticks + 30 * Clock.MINUTE, false, Map.of(), Optional.empty(), List.of(), 0); }

	private boolean cleared;
	/** The clearing between the cherry trees below the snowy mountain. */
	private BlockPos clearing() {
		BlockPos m = place("crash");
		camera(m.getX() + 9, m.getY() + 3, m.getZ(), m.getX(), m.getY() + 1.5, m.getZ());
		if (!cleared) server(s -> { ServerLevel l = s.overworld(); load(l, m, 3); fell(l, m, 9); even(l, m, 7); petals(l, m, 13, .5); mow(l, m.getX(), m.getZ(), 6.5); });
		cleared = true;
		drawn();
		return m;
	}

	private void crash() {
		cmd("time set 10500");
		bright(.75);
		BlockPos m = clearing();
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), ivy = who("Ivy"), rex = who("Rex"), luna = who("Luna"), finn = who("Finn"), kai = who("Kai");
		View north = View.of(m, Direction.NORTH);
		server(s -> {
			fresh(nora, milo, zed, ivy, rex, luna, finn, kai);
			nora.holds(Items.DIAMOND_SWORD);
			dress(nora, null, new ItemStack(Items.IRON_CHESTPLATE), null, new ItemStack(Items.IRON_BOOTS));
			milo.holds(Items.IRON_AXE).offHand(Items.SHIELD);
			dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, dyed(Items.LEATHER_BOOTS, 0x3a2a1c));
			zed.holds(Items.IRON_SWORD);
			dress(zed, new ItemStack(Items.IRON_HELMET), null, new ItemStack(Items.IRON_LEGGINGS), null);
			ivy.holds(Items.BOW);
			dress(ivy, null, dyed(Items.LEATHER_CHESTPLATE, 0x5e7c16), null, null);
			rex.holds(Items.DIAMOND_PICKAXE);
			dress(rex, null, new ItemStack(Items.CHAINMAIL_CHESTPLATE), null, null);
			luna.holds(Items.GOLDEN_SWORD);
			dress(luna, null, null, null, dyed(Items.LEATHER_BOOTS, 0xf38baa));
			finn.holds(Items.IRON_SHOVEL);
			kai.holds(Items.STONE_SWORD);
			dress(kai, null, dyed(Items.LEATHER_CHESTPLATE, 0x3c44aa), null, null);
		});
		// It hits the ground while they are still running.
		camera(null, north.p(-8.5, 0, 1.5), north.p(0, 0, 2.4));
		fov(50);
		server(s -> {
			Crash.put(s, falling(s, m, 12));
			come(nora, north, -3.4, 2.2, -6.5, 3.4, 16); come(milo, north, -2.8, -2.8, -6, -4.6, 16); come(zed, north, -1.2, 4.6, -3, 9, 16); come(luna, north, 4.4, -2.6, 9, -4, 16); come(rex, north, 4.8, 2.6, 9, 4, 16);
			for (Actor a : List.of(ivy, finn, kai)) a.at(m.getX() + 300, 200, m.getZ(), 0).falls = false;
		});
		wait(14);
		photo("crash_impact1");
		wait(1);
		photo("crash_impact2");
		server(s -> { ivy.falls = finn.falls = kai.falls = true; });
		wait(260);
		// Nora and Milo fight for it, everybody else is on the way.
		for (int take = 1; take <= 4; take++) {
			View v = take == 4 ? View.of(m, Direction.WEST) : north;
			int k = take;
			camera(null, v.p(k == 2 ? -5.4 : -6.7, k == 3 ? 1.2 : -.5, k == 2 ? 1 : 1.3), v.p(0, k == 3 ? -.2 : 0, k == 1 || k == 3 ? 3 : 2.1));
			fov(k == 1 || k == 3 ? 60 : 55);
			server(s -> {
				ServerLevel l = s.overworld();
				at(nora, l, v, -1.7, -3.1); at(milo, l, v, -1.1, -1.6);
				nora.watch(milo.p); milo.watch(nora.p);
				if (k % 2 == 1) milo.p.startUsingItem(InteractionHand.OFF_HAND); else milo.p.stopUsingItem();
				come(zed, v, -1.5, 2.2, -3, 6.5, 11); come(rex, v, 2.9, k == 4 ? -1.3 : -4.5, 9, -7, 11); come(luna, v, 2.9, 1.9, 9, 4, 11); come(ivy, v, 2.6, 6, 6, 11, 11); come(finn, v, 7.6, .3, 13, .6, 11); come(kai, v, 2.2, -7.6, 5, -13, 11);
			});
			wait(7);
			server(s -> { zed.jump(); rex.jump(); });
			wait(2);
			server(s -> { if (k % 2 == 1) nora.hit(milo.p); else { milo.hit(nora.p); nora.swing(); } });
			photo("crash_race" + take);
		}
		// Somebody was alone with it long enough.
		for (int take = 1; take <= 2; take++) {
			View v = north;
			int k = take;
			camera(null, v.p(-4.6, k == 1 ? -1.4 : 1.6, 1.5), v.p(0, k == 1 ? .2 : -.1, 1.35));
			fov(50);
			server(s -> {
				ServerLevel l = s.overworld();
				at(nora, l, v, -.5, k == 1 ? 1.9 : -1.9);
				nora.look(m.getX() + .5, m.getY() + 1, m.getZ() + .5);
				for (Actor a : List.of(milo, zed, rex, luna, ivy, finn, kai)) { a.stop(); a.p.stopUsingItem(); }
				at(milo, l, v, 9, -5); at(zed, l, v, 9, 5); at(rex, l, v, 10, -2); at(luna, l, v, 10, 2); at(ivy, l, v, 12, -6); at(finn, l, v, 12, 1); at(kai, l, v, 12, 6);
				Crash.put(s, new Crash.Run(m, m, 0, Clock.now(s) + 10000, true, Map.of(nora.id(), 893), Optional.empty(), List.of(), 0));
			});
			until("the lock opens", 60, s -> Crash.run(s).filter(r -> r.winner().isPresent()).isPresent());
			server(s -> { nora.swing(); come(milo, v, 1.7, -1.2, 8, -4, 24); come(luna, v, 1.9, .7, 9, 2, 24); come(rex, v, 3.4, -.4, 9, -1, 24); come(zed, v, .5, k == 1 ? -2.6 : 2.7, 6, k == 1 ? -7 : 7, 24); });
			for (int i = 1; i <= 5; i++) {
				wait(i == 1 ? 9 : 5);
				if (i == 3) server(s -> { nora.jump(); milo.stop(); luna.stop(); rex.stop(); zed.stop(); });
				if (i == 4) server(s -> { milo.swing(); luna.swing(); });
				photo("crash_open_" + take + i);
			}
			server(s -> Crash.put(s, new Crash.Run(m, m, 0, Clock.now(s) + 10000, true, Map.of(), Optional.empty(), List.of(), 0)));
			over();
			server(s -> Crash.put(s, new Crash.Run(m, m, 0, Clock.now(s) + 14 * Clock.MINUTE, true, Map.of(), Optional.empty(), List.of(), 0)));
			wait(5);
		}
		// What a player sees: two at one lock, and the way to it.
		server(s -> {
			ServerLevel l = s.overworld();
			fresh(milo, zed);
			for (Actor a : List.of(nora, ivy, rex, luna, finn, kai)) { a.stop(); a.at(m.getX() + 300, 200, m.getZ(), 0).falls = false; }
			milo.holds(Items.IRON_AXE).offHand(Items.SHIELD); zed.holds(Items.IRON_SWORD);
			dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, null); dress(zed, new ItemStack(Items.IRON_HELMET), null, new ItemStack(Items.IRON_LEGGINGS), null);
			at(milo, l, north, .9, -1.9); at(zed, l, north, .4, 2);
			milo.watch(zed.p); zed.watch(milo.p);
			Crash.put(s, new Crash.Run(m, m, 0, Clock.now(s) + 14 * Clock.MINUTE, true, Map.of(milo.id(), 520), Optional.empty(), List.of(), 0));
		});
		Vec3 stand = ask(s -> north.g(s.overworld(), -4.2, .3));
		play(stand.x, stand.y, stand.z, new Vec3(m.getX() + .5, m.getY() + 1.3, m.getZ() + .5), new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.COOKED_BEEF, 21), new ItemStack(Items.TORCH, 48), new ItemStack(Items.ARROW, 37), new ItemStack(dev.season.Season.PHONE));
		wait(220);
		noBanners();
		noToasts();
		server(s -> { milo.hit(zed.p); });
		view("crash_hud_rivals");
		server(s -> { zed.at(m.getX() + 300, 200, m.getZ(), 0).falls = false; milo.at(m.getX() + 303, 200, m.getZ(), 0).falls = false; });
		wait(50);
		noToasts();
		view("crash_hud_alone");
		over();
	}
	/** Runs there and is there after so many ticks, coming from that side. */
	private static void come(Actor a, View v, double ahead, double right, double fromAhead, double fromRight, int ticks) { Vec3 to = v.p(ahead, right, 0), from = v.p(fromAhead, fromRight, 0); arrive(a, to, from.x, from.z, ticks); }

	private void star() {
		cmd("time set 12650");
		bright(1);
		BlockPos m = roadside();
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), luna = who("Luna"), rex = who("Rex");
		away(who("Ivy"), who("Finn"), who("Kai"));
		for (Direction d : List.of(Direction.WEST, Direction.EAST)) {
			View v = View.of(m, d);
			// It comes from the right and crosses the picture.
			BlockPos at = null;
			double want = (Math.toDegrees(Math.atan2(v.fx, -v.fz)) + 720) % 360;
			for (int x = 0; x < 40 && at == null; x++) for (int z = 0; z < 12; z++) { Vec3 p = v.p(95, -8, 0); int px = (int) p.x + x, pz = (int) p.z + z; if (Math.abs(((px * 31 + pz * 17) % 360 + 360) % 360 - want) < 4) { at = new BlockPos(px, m.getY(), pz); break; } }
			BlockPos to = at == null ? BlockPos.containing(v.p(95, 0, 0)) : at;
			camera(null, v.p(-6, .9, .9), v.p(4, .6, 3.4));
			fov(60);
			wait(20);
			for (int take = 1; take <= 2; take++) {
				int k = take;
				cmd("time set " + (k == 1 ? 12650 : 12450));
				server(s -> {
					ServerLevel l = s.overworld();
					fresh(nora, milo, zed, luna, rex);
					Vec3 eye = v.p(-6, .9, 0);
					mow(l, eye.x, eye.z, 4.5);
					l.getChunk(to);
					nora.holds(Items.DIAMOND_SWORD); dress(nora, null, new ItemStack(Items.IRON_CHESTPLATE), null, null);
					milo.holds(Items.IRON_AXE); dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, null);
					luna.holds(Items.SPYGLASS); zed.holds(Items.IRON_SHOVEL); dress(zed, new ItemStack(Items.IRON_HELMET), null, null, null); rex.holds(Items.LANTERN);
					at(luna, l, v, -1.8, 2.8);
					Vec3 sky = v.p(95, 20, 40);
					luna.look(sky.x, sky.y, sky.z);
					luna.p.startUsingItem(InteractionHand.MAIN_HAND);
					Crash.put(s, falling(s, new BlockPos(to.getX(), top(l, to.getX(), to.getZ()).getY(), to.getZ()), k == 1 ? 128 : 134));
				});
				wait(46);
				server(s -> { come(nora, v, .4, -1.7, -20, -1.7, 14); come(milo, v, 2.2, .2, -20, .2, 14); come(zed, v, 5, -2.2, -20, -2.2, 14); come(rex, v, 7.5, 1.4, -20, 1.4, 14); });
				wait(12);
				photo("star_" + d.getName().charAt(0) + take);
				server(s -> Director2.stop(s));
				wait(5);
			}
		}
		// As a player sees it, with the message that has just come in.
		View v = View.of(m, Direction.WEST);
		BlockPos far = BlockPos.containing(v.p(300, 40, 0));
		server(s -> {
			ServerLevel l = s.overworld();
			fresh(nora, milo, zed, luna, rex);
			at(nora, l, v, 1.6, -1.9); at(milo, l, v, 2.8, 1.6);
			for (Actor a : List.of(nora, milo)) a.look(far.getX(), 200, far.getZ());
			milo.holds(Items.IRON_AXE); nora.holds(Items.DIAMOND_SWORD);
			for (Actor a : List.of(zed, luna, rex)) a.at(m.getX() + 300, 200, m.getZ(), 0).falls = false;
		});
		Vec3 stand = ask(s -> v.g(s.overworld(), -2.4, 0));
		play(stand.x, stand.y, stand.z, new Vec3(far.getX(), stand.y + 80, far.getZ()), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 14), new ItemStack(Items.TORCH, 32), new ItemStack(dev.season.Season.PHONE));
		wait(200);
		noBanners();
		noToasts();
		server(s -> { s.overworld().getChunk(far); Crash.start(s, new BlockPos(far.getX(), top(s.overworld(), far.getX(), far.getZ()).getY(), far.getZ())); });
		wait(60);
		view("star_hud_banner1");
		noBanners();
		wait(150);
		noBanners();
		view("star_hud_compass");
		over();
	}
	private static final class Director2 { static void stop(net.minecraft.server.MinecraftServer s) { dev.season.events.Director.force(s, "stop"); quiet(s); } }

	// ---- the money cart ----

	private BlockPos road;
	private BlockPos roadside() {
		BlockPos m0 = place("cart");
		camera(m0.getX(), m0.getY() + 4, m0.getZ() + 12, m0.getX(), m0.getY() + 1.5, m0.getZ());
		if (road == null) {
			server(s -> { load(s.overworld(), m0, 4); fell(s.overworld(), m0, 22); });
			road = flat(m0, 13);
			server(s -> road(s.overworld(), road));
		}
		drawn();
		return road;
	}

	private void cart() {
		cmd("time set 10300");
		bright(.75);
		BlockPos m = roadside();
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), ivy = who("Ivy"), finn = who("Finn"), luna = who("Luna");
		for (int round = 0; round < 3; round++) {
			// Seen from the south, then from the north, then through the eyes of a robber.
			int n = round == 1 ? -1 : 1;
			String r = "abc".substring(round, round + 1);
			server(s -> {
				fresh(nora, milo, zed, ivy, finn, luna);
				nora.holds(Items.IRON_SWORD); dress(nora, null, new ItemStack(Items.IRON_CHESTPLATE), null, null);
				milo.holds(Items.IRON_AXE); dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, null);
				zed.holds(Items.DIAMOND_AXE); dress(zed, new ItemStack(Items.IRON_HELMET), null, null, null);
				ivy.holds(Items.BOW); ivy.p.getInventory().add(new ItemStack(Items.ARROW, 20)); dress(ivy, null, dyed(Items.LEATHER_CHESTPLATE, 0x5e7c16), null, null);
				finn.holds(Items.IRON_SWORD).offHand(Items.SHIELD); dress(finn, null, new ItemStack(Items.CHAINMAIL_CHESTPLATE), null, null);
				luna.holds(Items.GOLDEN_SWORD); dress(luna, null, null, null, dyed(Items.LEATHER_BOOTS, 0xf38baa));
				double z = m.getZ() + .5;
				finn.at(m.getX() - 5.5, m.getY(), z + .1, -90);
				nora.at(m.getX() - 1, m.getY(), z + n * 9, 0); milo.at(m.getX() + 5, m.getY(), z + n * 8, 0); zed.at(m.getX() + 8, m.getY(), z + n * 7, 0); ivy.at(m.getX() - 5, m.getY(), z - n * 2.6, 0); luna.at(m.getX() + 9, m.getY(), z - n * 6, 0);
				Cart.start(s, List.of(new Route.Spot(m.getX() + 9.5, z), new Route.Spot(m.getX() - 70.5, z)), 8);
			});
			if (!until("the cart stops", 500, s -> Cart.entity() != null && Cart.entity().stopped())) { over(); continue; }
			double cx = ask(s -> Cart.entity().getX()), z = m.getZ() + .5, y = m.getY();
			if (round == 2) {
				server(s -> { nora.at(cx + 2.6, y, z + 2.1, 0).look(cx + 1, y + 1.4, z); milo.at(cx - .9, y, z + 2.2, 0).look(cx, y + 1.4, z); ivy.at(m.getX() + 300, 200, m.getZ(), 0).falls = false; luna.at(m.getX() + 303, 200, m.getZ(), 0).falls = false; zed.at(m.getX() + 306, 200, m.getZ(), 0).falls = false; });
				server(s -> mow(s.overworld(), cx, z + 4, 4));
				play(cx + 1.2, y, z + 4.6, new Vec3(cx - .3, y + 1.8, z), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.BREAD, 9), new ItemStack(Items.ARROW, 31), new ItemStack(dev.season.Season.PHONE));
				wait(190);
				server(s -> knock(nora));
				wait(8);
				noBanners(); noToasts();
				t.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
				view("cart_hud_knock1");
				wait(20);
				server(s -> knock(milo));
				wait(8);
				noBanners(); noToasts();
				view("cart_hud_knock2");
				over();
				break;
			}
			camera(cx - 6.9, y + 1.1, z + n * 4.6, cx - .6, y + 2.1, z + n * .3);
			fov(52);
			server(s -> {
				ivy.at(cx - 5.4, y, z - n * 2.5, 0).watch(Cart.entity()); finn.watch(Cart.entity());
				for (double a = -8; a <= 9; a += 2) mow(s.overworld(), cx + a, z + n * 4.4, 3.4);
				arrive(nora, new Vec3(cx - 1.2, y, z + n * 2.5), cx + 5, z + n * 5.4, 14); arrive(milo, new Vec3(cx + 1.4, y, z + n * 2.2), cx + 9, z + n * 3.2, 14); arrive(zed, new Vec3(cx + 3.3, y, z + n * 3.3), cx + 10, z + n * 5.4, 14); arrive(luna, new Vec3(cx + 2, y, z - n * 2.2), cx + 6, z - n * 7, 14);
				ivy.p.startUsingItem(InteractionHand.MAIN_HAND);
				finn.p.startUsingItem(InteractionHand.OFF_HAND);
			});
			wait(10);
			server(s -> zed.jump());
			wait(2);
			server(s -> { luna.stop(); knock(nora); milo.swing(); });
			photo("cart_front_" + r + "1");
			server(s -> { nora.at(cx - 1.5, y, z + n * 1.7, 0).look(cx - 1.4, y + 2.8, z); milo.at(cx + .7, y, z + n * 2, 0).look(cx + .2, y + 1.5, z); zed.at(cx + 2.4, y, z + n * 2.3, 0).look(cx + 1, y + 1.5, z); });
			wait(20);
			camera(cx - 5.2, y + 1.2, z + n * 5.4, cx - .2, y + 1.9, z);
			server(s -> { knock(zed); milo.swing(); nora.jump(); nora.swing(); });
			photo("cart_front_" + r + "2");
			// Behind it, where the door is.
			camera(cx + 6.3, y + 1.5, z + n * 3.7, cx + 1.2, y + 1.6, z - n * .2);
			server(s -> { mow(s.overworld(), cx + 6, z + n * 2.5, 3.4); mow(s.overworld(), cx + 3, z - n * 2.5, 3); nora.at(cx + .9, y, z + n * 2.3, 0).look(cx + 2.2, y + 1.7, z); milo.at(cx + 2.9, y, z + n * 2.5, 0).look(cx + 1.6, y + 1.7, z); zed.at(cx + 3.7, y, z - n * 1.6, 0).look(cx + 1, y + 1.7, z); luna.at(cx + 2.1, y, z - n * 2.7, 0).look(cx + 1.4, y + 1.6, z); });
			wait(20);
			server(s -> knock(zed));
			for (int i = 1; i <= 4; i++) {
				wait(i == 1 ? 3 : 3);
				if (i == 2) server(s -> { nora.jump(); luna.swing(); });
				photo("cart_open_" + r + i);
			}
			// Off with it. Whoever carries a bag glows.
			camera(cx + 8.2, y + 1.2, z + n * 2.6, cx + 2, y + 1.7, z - n * .5);
			fov(55);
			server(s -> {
				for (Actor a : List.of(milo, zed, luna)) { a.p.getInventory().clearContent(); a.holds(MoneyBagItem.make(s, 350)); a.p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 100, 0, false, false, true)); }
				mow(s.overworld(), cx + 7.5, z + n * 2, 4); mow(s.overworld(), cx + 6, z - n * 2, 4); arrive(milo, new Vec3(cx + 4.7, y, z + n * 2.5), cx - 4, z + n * 1.9, 10); arrive(zed, new Vec3(cx + 4.4, y, z - n * 1), cx - 4, z - n * 1.6, 10); arrive(luna, new Vec3(cx + 5.2, y, z - n * 2.6), cx - 4, z - n * 3.6, 10); arrive(nora, new Vec3(cx + 2.4, y, z + n * 3.3), cx - 4, z + n * 3, 10);
			});
			wait(5);
			server(s -> milo.jump());
			wait(3);
			photo("cart_flee_" + r);
			over();
		}
	}
	private static void knock(Actor a) { CartEntity e = Cart.entity(); if (e == null) { note("no cart to knock on"); return; } a.look(e.getX(), e.getY() + 1.5, e.getZ()); a.swing(); Cart.knock(e, a.p); }

	/** A road through the land with lamps, a fence, hay and a signpost. */
	private static void road(ServerLevel l, BlockPos m) {
		Random r = new Random(5);
		green(l, m, 0, 22, 3, .34, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.ALLIUM, Blocks.POPPY);
		for (int x = -46; x <= 46; x++) {
			int bend = Math.abs(x) < 16 ? 0 : (int) Math.round(Math.sin((Math.abs(x) - 16) / 12.0) * 3);
			clearTrees(l, m.offset(x, 0, bend), 3);
			for (int z = -2; z <= 2; z++) {
				if (Math.abs(z) == 2 && r.nextInt(3) > 0) continue;
				BlockPos at = top(l, m.getX() + x, m.getZ() + z + bend);
				if (!l.getFluidState(at.below()).isEmpty()) continue;
				l.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
				l.setBlock(at.below(), (Math.abs(z) == 1 && r.nextInt(4) == 0 ? Blocks.COARSE_DIRT : r.nextInt(9) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH).defaultBlockState(), 18);
			}
		}
		for (int side : new int[] { -1, 1 }) for (int x = -40; x <= 40; x++) {
			int bend = Math.abs(x) < 16 ? 0 : (int) Math.round(Math.sin((Math.abs(x) - 16) / 12.0) * 3);
			BlockPos at = top(l, m.getX() + x, m.getZ() + side * 4 + bend);
			Site s = new Site(l, at);
			if (Math.abs(x) >= 14 && Math.floorMod(x + side * 3, 12) == 0) {
				s.put(0, 0, 0, Blocks.COBBLESTONE_WALL);
				for (int y = 1; y <= 3; y++) s.put(0, y, 0, Blocks.SPRUCE_FENCE);
				s.join(0, 3, -side, Blocks.SPRUCE_FENCE);
				s.join(0, 3, 0, Blocks.SPRUCE_FENCE);
				s.put(0, 2, -side, lantern(Blocks.LANTERN, true));
			} else if (side < 0 && x > -16 && x < -6 || side > 0 && x > 12 && x < 24) s.join(0, 0, 0, Blocks.OAK_FENCE);
		}
		Site s = new Site(l, m);
		s.put(-13, 0, -7, axis(Blocks.HAY_BLOCK, Direction.Axis.X)); s.put(-12, 0, -7, axis(Blocks.HAY_BLOCK, Direction.Axis.X)); s.put(-12, 0, -8, axis(Blocks.HAY_BLOCK, Direction.Axis.Y)); s.put(-12, 1, -7, axis(Blocks.HAY_BLOCK, Direction.Axis.Z));
	}

	// ---- the museum ----

	private FindsHall hall;

	private void hall() {
		cmd("time set 5000");
		BlockPos m0 = place("hall");
		camera(m0.getX() + 4, m0.getY() + 12, m0.getZ() + 46, m0.getX(), m0.getY() + 5, m0.getZ());
		BlockPos m = flat(m0, 27);
		BlockPos o = m.above(1);
		List<Actor> all = List.of(who("Nora"), who("Milo"), who("Zed"), who("Ivy"), who("Rex"), who("Luna"), who("Finn"), who("Kai"));
		server(s -> {
			load(s.overworld(), m, 4);
			hall = new FindsHall(new Site(s.overworld(), o));
			hall.build();
			garden(s.overworld(), new Site(s.overworld(), o));
			for (Actor a : all) { fresh(a); a.falls = false; }
			hall.open(s, all);
			quiet(s);
			for (Actor a : all) { a.p.getInventory().clearContent(); a.at(o.getX() - 60 + a.profile.name().length() * 3, o.getY(), o.getZ() + 60, 0); }
		});
		wait(10);
		drawn();
		noBanners();
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), ivy = who("Ivy"), rex = who("Rex"), luna = who("Luna"), finn = who("Finn"), kai = who("Kai");
		bright(.6);
		server(s -> { dress(nora, null, dyed(Items.LEATHER_CHESTPLATE, 0x169c9c), null, null); dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, null); dress(luna, null, null, null, dyed(Items.LEATHER_BOOTS, 0xf38baa)); dress(finn, null, dyed(Items.LEATHER_CHESTPLATE, 0xf9801d), null, null); crowd(o); });
		wait(6);
		fov(60);
		cam(o, 2.2, 3.8, 15.4, -.6, 4.4, -4); photo("hall_big1");
		cam(o, -1.6, 2.8, 15.4, .4, 4.6, -6); photo("hall_big2");
		cam(o, 0, 3.2, 13.6, 0, 4.9, -5); photo("hall_big3");
		fov(66);
		cam(o, .9, 2.6, 12.4, -.4, 5.1, -6); photo("hall_big4");
		// Nearer, with somebody at every thing.
		server(s -> { inside(luna, -2, 2.6).look(o.getX() - 2.5, o.getY() + 2.4, o.getZ() + 4.5); inside(ivy, -3.9, 2.9).look(o.getX() - 2.5, o.getY() + 2.4, o.getZ() + 4.5); inside(nora, 2, 2.7).look(o.getX() + 3.5, o.getY() + 2.4, o.getZ() + 4.5); inside(zed, 3.9, 2.8).look(o.getX() + 3.5, o.getY() + 2.4, o.getZ() + 4.5); inside(rex, 1.4, -2.6).look(o.getX() + .5, o.getY() + 2.4, o.getZ() - 1.5); });
		wait(6);
		fov(62);
		cam(o, .7, 2.7, 9.8, -.2, 4, -6); photo("hall_big5");
		cam(o, 0, 3, 10.4, 0, 4.3, -6); photo("hall_big6");
		fov(66);
		cam(o, -1.4, 2.5, 8.6, .1, 4.1, -5); photo("hall_big7");
		fov(52);
		cam(o, 1.2, 2.2, 3.4, -.8, 4.5, -12); photo("hall_bones");
		// One thing at a time.
		server(s -> { inside(luna, -2, 2.6).look(o.getX() - 2.5, o.getY() + 2.4, o.getZ() + 4.5); inside(ivy, -3.9, 2.9).look(o.getX() - 2.5, o.getY() + 2.4, o.getZ() + 4.5); inside(nora, -1.4, -2.5).look(o.getX() + .5, o.getY() + 2.4, o.getZ() - 1.5); inside(zed, 1.4, -2.7).look(o.getX() + .5, o.getY() + 2.4, o.getZ() - 1.5); inside(milo, .5, -5.4).look(o.getX() - 2, o.getY() + 9, o.getZ() - 11); inside(finn, -7.5, -5.9).look(o.getX() - 8.5, o.getY() + 2.5, o.getZ() - 4.2); inside(kai, 7.3, -2.9).look(o.getX() + 9.3, o.getY() + 2.9, o.getZ() + .3); inside(rex, 8.2, -1.8).look(o.getX() + 9.3, o.getY() + 2.9, o.getZ() + .5); });
		wait(6);
		fov(42);
		cam(o, -1.5, 1.9, 6.9, -3, 1.65, 3.8); photo("hall_label1");
		cam(o, -2.3, 1.8, 7, -2.9, 1.6, 3.8); photo("hall_label2");
		cam(o, .5, 1.8, 1.7, .1, 1.6, -2); photo("hall_egg1");
		cam(o, -.6, 1.6, 1, .1, 1.65, -2); photo("hall_egg2");
		cam(o, -6.3, 1.9, -1.4, -8.3, 1.65, -4.6); photo("hall_case1");
		cam(o, -6.9, 1.8, -1.9, -8.2, 1.6, -5); photo("hall_case2");
		cam(o, 6.2, 1.8, 3.2, 8.7, 2, -.3); photo("hall_frames1");
		cam(o, 6.7, 1.7, 2.6, 8.8, 2, -.8); photo("hall_frames2");
		server(s -> { inside(kai, .4, 4.9).look(o.getX() + .5, o.getY() + 2, o.getZ() + 6.5); inside(rex, 1.5, 6.2).look(o.getX() + .5, o.getY() + 2, o.getZ() + 6.5); });
		wait(5);
		cam(o, -1.3, 1.9, 8.8, .2, 1.5, 5.8); photo("hall_desk");
		server(s -> { int i = 0; for (Actor a : all) { double x = new double[] { -1.2, .6, 1.6, -.4, 0, -1.6, 1, 0 }[i], z = new double[] { 27, 26, 30, 22.6, 32, 35, 38, 41 }[i++]; a.at(o.getX() + .5 + x, z < 24 ? o.getY() + 1 : m.getY(), o.getZ() + .5 + z, 180); } nora.watch(milo.p); milo.watch(nora.p); luna.watch(rex.p); });
		wait(5);
		fov(50);
		cam(o, -10, .6, 37, .5, 5, 20); photo("hall_outside1");
		cmd("time set 12200");
		wait(25);
		cam(o, 13, .8, 37, 0, 5.4, 19); photo("hall_outside2");
		server(s -> crowd(o));
		wait(6);
		fov(60);
		cam(o, 2.2, 3.8, 15.4, -.6, 4.4, -4); photo("hall_evening");
		cmd("time set 5000");
		wait(5);
		// The menus, with the hall behind them.
		cam(o, -1.4, 2.9, 15.4, .2, 4.4, -6);
		mouse(2, 2);
		for (String[] w : new String[][] { { "ORES", "minecraft:diamond" }, { "TREASURES", "minecraft:mace" }, { "SEA", "minecraft:trident" }, { "END", "minecraft:elytra" } }) {
			wing(w[0], w[1]);
			open(() -> PhoneApps.get("museum").open().get());
			click("Collection");
			page("museum_app_" + w[0].toLowerCase());
		}
		click("Finders");
		page("museum_finders");
		cam(o, -2.5, 2.4, 6, -2.5, 2, 4.5);
		BlockPos wings = hall.pedestals.get(3).at(), egg = hall.egg;
		stand(wings, "museum_label_wings");
		cam(o, 0, 2.4, 0, .5, 2, -2);
		stand(egg, "museum_label_egg");
	}
	/** Visitors all over the hall, most of them with their faces to the door. */
	private void crowd(BlockPos o) {
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), ivy = who("Ivy"), rex = who("Rex"), luna = who("Luna"), finn = who("Finn"), kai = who("Kai");
		inside(luna, -2, 8.9).look(o.getX() - 2.5, o.getY() + 2.3, o.getZ() + 10.5);
		inside(nora, 1.6, 9.2).look(o.getX() + 3.5, o.getY() + 2.4, o.getZ() + 10.5);
		inside(kai, .1, 4.9).look(o.getX() + .5, o.getY() + 1.9, o.getZ() + 6.5);
		inside(zed, -1.3, 2.2); inside(rex, -2.4, 1.9); zed.watch(rex.p); rex.watch(zed.p);
		inside(milo, -1.5, -5.4).look(o.getX() - 2, o.getY() + 9.5, o.getZ() - 11);
		inside(finn, 1.3, -5.5).look(o.getX() - 2, o.getY() + 9.5, o.getZ() - 11);
		inside(ivy, 2, 5.6).look(o.getX() + 3.5, o.getY() + 2.4, o.getZ() + 7.5);
	}
	private void stand(BlockPos at, String name) {
		t.runOnClient(mc -> StandBlock.open.accept(at));
		wait(14);
		page(name);
		close();
	}
	private static void wing(net.minecraft.client.Minecraft mc, String wing, String thing) {
		try {
			Class<?> g = Class.forName("dev.season.client.museum.Gallery");
			var w = g.getDeclaredField("wing"); w.setAccessible(true); w.set(null, dev.season.museum.Wing.valueOf(wing));
			var c = g.getDeclaredField("chosen"); c.setAccessible(true); c.set(null, thing);
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	private void wing(String wing, String thing) { t.runOnClient(mc -> wing(mc, wing, thing)); }
	private Actor inside(Actor a, double x, double z) { BlockPos o = hall.egg.offset(0, -1, 2); return a.at(o.getX() + .5 + x, o.getY() + 1 + (Math.abs(x) <= 1 ? .07 : 0), o.getZ() + .5 + z, 180); }
	/** Counted from the middle of the hall, y from its floor. */
	private void cam(BlockPos o, double x, double y, double z, double toX, double toY, double toZ) { camera(o.getX() + .5 + x, o.getY() + 1 + y, o.getZ() + .5 + z, o.getX() + .5 + toX, o.getY() + 1 + toY, o.getZ() + .5 + toZ); wait(3); }

	private static void garden(ServerLevel l, Site s) {
		Random r = new Random(2);
		for (int z = 24; z <= 50; z++) for (int x = -2; x <= 2; x++) {
			BlockPos at = top(l, s.o.getX() + x, s.o.getZ() + z);
			l.setBlock(at.below(), (Math.abs(x) == 2 ? Blocks.STONE_BRICKS : r.nextInt(4) == 0 ? Blocks.ANDESITE : Blocks.GRAVEL).defaultBlockState(), 18);
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int z = 25; z <= 34; z++) s.put(side * 4, -1, z, leaves(z % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
			for (int x = 5; x <= 10; x++) s.put(side * x, -1, 25, leaves(x % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
			for (int z : new int[] { 24, 35 }) { s.put(side * 4, -1, z, Blocks.QUARTZ_PILLAR); s.put(side * 4, 0, z, Blocks.CHISELED_QUARTZ_BLOCK); s.put(side * 4, 1, z, lantern(Blocks.LANTERN, false)); }
		}
		green(l, s.o, 12, 40, 8, .4, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.PINK_TULIP, Blocks.WHITE_TULIP, Blocks.ALLIUM);
	}

	// ---- the full moon ----

	private void moon() {
		cmd("time set 14300");
		bright(1);
		BlockPos m = clearing();
		View v = View.of(m, Direction.EAST);
		Actor nora = who("Nora"), milo = who("Milo"), rex = who("Rex"), luna = who("Luna");
		server(s -> {
			ServerLevel l = s.overworld();
			fresh(nora, milo, rex, luna);
			nora.holds(Items.DIAMOND_SWORD); dress(nora, null, new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), null);
			milo.holds(Items.IRON_AXE).offHand(Items.SHIELD); dress(milo, null, dyed(Items.LEATHER_CHESTPLATE, 0xb02e26), null, null);
			rex.holds(Items.IRON_SWORD).offHand(Items.TORCH); dress(rex, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.CHAINMAIL_CHESTPLATE), null, null);
			luna.holds(Items.BOW); luna.p.getInventory().add(new ItemStack(Items.ARROW, 30));
			for (Actor a : List.of(nora, milo, rex, luna)) a.at(m.getX(), 250, m.getZ(), 0).falls = false;
			Moon.start(s);
			// They come in the dark, far from everybody, and then walk up to the camp.
			int made = 0;
			for (int i = 0; i < 200 && made < 9; i++) { double a = i * .7; BlockPos at = top(l, m.getX() + (int) (Math.cos(a) * (18 + i % 7)), m.getZ() + (int) (Math.sin(a) * (18 + i % 5))); if (Moon.place(l, at)) made++; }
			note("monsters " + made);
			for (Mob x : l.getEntitiesOfClass(Mob.class, new AABB(m).inflate(60), x -> x.getTags().contains(Moon.TAG))) { x.setPersistenceRequired(); x.setNoAi(true); }
			camp(l, v);
		});
		drawn();
		List<Mob> mobs = ask(s -> s.overworld().getEntitiesOfClass(Mob.class, new AABB(m).inflate(60), x -> x.getTags().contains(Moon.TAG)));
		double[][] spots = { { .3, 2.2 }, { 1.7, 1.6 }, { 3.1, 2.6 }, { 1.1, 4.4 }, { 2.9, 5 }, { 4.6, 4 }, { -.4, 5.6 }, { 5.6, 6.4 }, { 4.4, 7.4 } };
		for (int take = 1; take <= 4; take++) {
			int k = take;
			camera(null, k % 2 == 1 ? v.p(-4.6, -.4, 1.4) : v.p(-3.8, -1.6, 1.1), k % 2 == 1 ? v.p(1.5, .1, 2.6) : v.p(1.5, .4, 2.3));
			fov(60);
			server(s -> {
				ServerLevel l = s.overworld();
				at(nora, l, v, .1, -.9); at(milo, l, v, 1.6, -1.7); at(rex, l, v, 3, -.7); at(luna, l, v, -.3, -3.4);
				for (Actor a : List.of(nora, milo, rex, luna)) a.falls = true;
				Actor[] who = { nora, milo, rex };
				for (int i = 0; i < mobs.size() && i < spots.length; i++) {
					Mob x = mobs.get(i);
					Vec3 p = v.g(l, spots[i][0], spots[i][1] + .9);
					x.setHealth(x.getMaxHealth());
					x.snapTo(p.x, p.y, p.z, 180, 0);
					x.setYHeadRot(180);
					x.setYBodyRot(180);
					x.setNoAi(false);
					x.setTarget(who[i % 3].p);
					if (i < 3) who[i].watch(x);
				}
				luna.watch(mobs.get(3));
				luna.p.startUsingItem(InteractionHand.MAIN_HAND);
			});
			wait(12);
			server(s -> { nora.hit(mobs.get(0)); if (k > 1) milo.hit(mobs.get(1)); if (k > 2) { rex.jump(); rex.hit(mobs.get(2)); } });
			wait(k == 4 ? 3 : 0);
			photo("moon_" + take);
		}
		// The purse that jumps out of it.
		server(s -> { mobs.get(0).setHealth(1); mobs.get(1).setHealth(1); });
		wait(10);
		server(s -> { nora.hit(mobs.get(0)); milo.hit(mobs.get(1)); });
		wait(8);
		photo("moon_purse");
		wait(30);
		open(() -> PhoneApps.get("news").open().get());
		click("Right now");
		reader();
		page("now_moon");
		over();
		server(s -> mobs.forEach(net.minecraft.world.entity.Entity::discard));
	}
	private static void camp(ServerLevel l, View v) {
		Vec3 f = v.g(l, -1, 4.6);
		BlockPos at = BlockPos.containing(f);
		l.setBlock(at, Blocks.CAMPFIRE.defaultBlockState(), 3);
		for (double[] p : new double[][] { { 1.5, -5 }, { 4, 6.5 }, { 7, -3 } }) {
			Site s = new Site(l, BlockPos.containing(v.g(l, p[0], p[1])));
			s.put(0, 0, 0, Blocks.SPRUCE_FENCE); s.put(0, 1, 0, Blocks.SPRUCE_FENCE); s.put(0, 2, 0, lantern(Blocks.LANTERN, false));
		}
	}

	// ---- the fishing hour ----

	private void fishing() {
		cmd("time set 11900");
		bright(.75);
		BlockPos m0 = place("pond");
		camera(m0.getX(), m0.getY() + 4, m0.getZ() + 14, m0.getX(), m0.getY(), m0.getZ());
		BlockPos m = flat(m0, 15);
		server(s -> { load(s.overworld(), m, 3); pond(new Site(s.overworld(), m)); });
		drawn();
		Actor ivy = who("Ivy"), kai = who("Kai"), finn = who("Finn"), nora = who("Nora"), zed = who("Zed"), luna = who("Luna");
		List<Actor> all = List.of(ivy, kai, finn, nora, zed, luna);
		double[][] stands = { { .1, -3.4, .6, -8.2 }, { -1.5, -3, -5, -7.4 }, { 1.6, -2.9, 5.4, -7 }, { -1.1, -.4, -7.5, -2 }, { 1.2, .4, 7.5, -1 }, { .3, 3, 5, 3 } };
		server(s -> {
			fresh(all.toArray(Actor[]::new));
			dress(ivy, null, dyed(Items.LEATHER_CHESTPLATE, 0x5e7c16), null, null); dress(kai, dyed(Items.LEATHER_HELMET, 0xc9a26b), null, null, null); dress(finn, null, dyed(Items.LEATHER_CHESTPLATE, 0xf9801d), null, null); dress(zed, dyed(Items.LEATHER_HELMET, 0x835432), null, null, null);
			Fishing.start(s);
			for (int i = 0; i < all.size(); i++) {
				Actor a = all.get(i);
				double y = top(s.overworld(), (int) Math.floor(m.getX() + .5 + stands[i][0]), (int) Math.floor(m.getZ() + .5 + stands[i][1])).getY();
				a.at(m.getX() + .5 + stands[i][0], y, m.getZ() + .5 + stands[i][1], 0).holds(Items.FISHING_ROD);
				a.look(m.getX() + .5 + stands[i][2], m.getY() + .4, m.getZ() + .5 + stands[i][3]);
			}
		});
		wait(5);
		server(s -> { for (Actor a : all) cast(a); });
		wait(50);
		server(s -> {
			Fishing.caught(kai.p, "cod", 1, 2300); Fishing.caught(finn.p, "salmon", 1, 5400); Fishing.caught(nora.p, "cod", 1, 1200); Fishing.caught(zed.p, "salmon", 1, 7100); Fishing.caught(ivy.p, "salmon", 1, 11800); Fishing.caught(luna.p, "tropical_fish", 1, 240);
		});
		String[] names = { "front", "left", "right" };
		double[][] cams = { { -.9, .9, -8.4, .2, 1.55, -3 }, { -4.4, 1.1, -7.4, .3, 1.45, -2.8 }, { 4.8, 1.3, -7, -.1, 1.45, -2.8 } };
		for (int i = 0; i < 3; i++) {
			camera(m.getX() + .5 + cams[i][0], m.getY() + cams[i][1], m.getZ() + .5 + cams[i][2], m.getX() + .5 + cams[i][3], m.getY() + cams[i][4], m.getZ() + .5 + cams[i][5]);
			fov(52);
			wait(6);
			photo("fishing_" + names[i] + "1");
			server(s -> { pull(ivy); ivy.jump(); });
			wait(4);
			photo("fishing_" + names[i] + "2");
			wait(3);
			photo("fishing_" + names[i] + "3");
			wait(25);
			server(s -> { ivy.holds(Items.FISHING_ROD); ivy.look(m.getX() + .5 + stands[0][2], m.getY() + .4, m.getZ() + .5 + stands[0][3]); cast(ivy); });
			wait(45);
		}
		open(() -> PhoneApps.get("news").open().get());
		click("Right now");
		reader();
		page("now_fishing");
		server(Fishing::finish);
		wait(5);
	}
	private static void cast(Actor a) { a.p.gameMode.useItem(a.p, a.p.level(), a.p.getMainHandItem(), InteractionHand.MAIN_HAND); a.swing(); }
	/** Something has bitten, and out it comes. */
	private static void pull(Actor a) {
		FishingHook h = a.p.fishing;
		if (h == null) { note("no hook of " + a.profile.name()); return; }
		try { var f = FishingHook.class.getDeclaredField("nibble"); f.setAccessible(true); f.setInt(h, 20); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		a.p.level().sendParticles(ParticleTypes.SPLASH, h.getX(), h.getY() + .2, h.getZ(), 40, .3, .2, .3, .1);
		cast(a);
	}

	private static void pond(Site s) {
		Random r = new Random(9);
		for (int x = -13; x <= 13; x++) for (int z = -11; z <= 9; z++) {
			double d = Math.hypot(x / 12.0, (z + 1) / 8.6) + Math.sin(x * .8) * .05 + Math.cos(z * .9 + x * .3) * .05;
			if (d > 1) { if (d < 1.15 && r.nextInt(3) == 0) s.put(x, -1, z, r.nextBoolean() ? Blocks.SAND : Blocks.COARSE_DIRT); continue; }
			int deep = 1 + (int) ((1 - d) * 5);
			for (int y = 1; y <= deep; y++) s.put(x, -y, z, Blocks.WATER);
			s.put(x, -deep - 1, z, r.nextInt(4) == 0 ? Blocks.CLAY : r.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.SAND);
			if (deep >= 2 && r.nextInt(3) == 0) s.put(x, -deep, z, Blocks.SEAGRASS);
			if (d > .55 && r.nextInt(9) == 0) s.put(x, 0, z, Blocks.LILY_PAD);
		}
		green(s.l, s.o, 0, 22, 4, .55, Blocks.DANDELION, Blocks.PINK_TULIP, Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.POPPY);
		// Reeds where the bank is wet.
		for (int x = -14; x <= 14; x++) for (int z = -12; z <= 10; z++) {
			if (Math.abs(x) < 4 && z > 4 || r.nextInt(4) > 0 || !s.get(x, -1, z).is(Blocks.GRASS_BLOCK) && !s.get(x, -1, z).is(Blocks.SAND)) continue;
			boolean wet = false;
			for (Direction d : Direction.Plane.HORIZONTAL) wet |= s.get(x + d.getStepX(), -1, z + d.getStepZ()).is(Blocks.WATER);
			if (wet) for (int y = 0; y < 2 + r.nextInt(2); y++) s.put(x, y, z, Blocks.SUGAR_CANE);
		}
		// The pier.
		for (int z = -4; z <= 10; z++) for (int x = -2; x <= 2; x++) {
			if (Math.abs(x) == 2 && z > -2) continue;
			s.put(x, 0, z, slab(z % 5 == 0 ? Blocks.DARK_OAK_SLAB : Blocks.SPRUCE_SLAB, false));
			s.put(x, 1, z, Blocks.AIR);
		}
		for (int[] p : new int[][] { { -2, -4 }, { 2, -4 }, { -2, 3 }, { 2, 3 }, { -2, 9 }, { 2, 9 } }) {
			for (int y = -5; y <= (p[1] < 0 ? 0 : 1); y++) if (y >= 0 || s.get(p[0], y, p[1]).is(Blocks.WATER) || s.get(p[0], y, p[1]).is(Blocks.SEAGRASS)) s.put(p[0], y, p[1], Blocks.STRIPPED_SPRUCE_LOG);
			s.put(p[0], p[1] < 0 ? 1 : 2, p[1], lantern(Blocks.LANTERN, false));
		}
		s.put(-1, 1, 4, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
		s.put(-1, 0, 4, Blocks.SPRUCE_PLANKS);
	}

	// ---- the treasure hunt ----

	/** Where the sand still lies around the chest, seen from the camera behind and left of it. */
	private static final int[][] BACK = { { -1, -1 }, { -1, 0 }, { -1, 1 }, { 0, 1 }, { 1, 1 } };

	private void hunt() {
		cmd("time set 12150");
		bright(1);
		BlockPos m = place("beach");
		View v = View.of(m, Direction.WEST);
		camera(null, v.p(-9, 0, 3), v.p(0, 0, 1));
		server(s -> load(s.overworld(), m, 4));
		drawn();
		Actor ivy = who("Ivy"), luna = who("Luna"), finn = who("Finn"), rex = who("Rex"), kai = who("Kai");
		// A hole in the sand, open towards the camera, with the chest at its bottom.
		BlockPos chest = ask(s -> {
			ServerLevel l = s.overworld();
			fresh(ivy, luna, finn, rex, kai);
			int y = m.getY();
			fell(l, m, 9);
			even(l, m, 6, Blocks.SAND, Blocks.SAND);
			for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int h = 2; h < 5; h++) l.setBlock(m.offset(x, -h, z), Blocks.SANDSTONE.defaultBlockState(), 18);
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) l.setBlock(m.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 18);
			for (int[] p : new int[][] { { -3, 0, 3 }, { -2, 0, 3 }, { -3, 0, 2 }, { -3, 1, 3 }, { 0, 0, -4 }, { -1, 0, -4 } }) l.setBlock(m.offset(p[0], p[1], p[2]), Blocks.SAND.defaultBlockState(), 18);
			return new BlockPos(m.getX(), y - 1, m.getZ());
		});
		server(s -> {
			ServerLevel l = s.overworld();
			rex.at(m.getX() + 1.5, m.getY() - 1, m.getZ() + .5, 90);
			bury(rex, chest, "Old Tom's gold", "Where the gulls sleep and the sun goes to bed, ten steps from the water. Bring a shovel and no friends.", new ItemStack(Items.GOLD_INGOT, 40), new ItemStack(Items.DIAMOND, 9), new ItemStack(Items.EMERALD, 23), new ItemStack(Items.GOLDEN_APPLE, 4), new ItemStack(Items.MUSIC_DISC_OTHERSIDE));
			ItemStack map = map(rex);
			fresh(rex);
			// Sand on top again, and somebody digs.
			ivy.at(m.getX() + .7, m.getY() - 1, m.getZ() - .5, 0).holds(Items.IRON_SHOVEL);
			ivy.look(m.getX() + .4, m.getY() - .3, m.getZ() + .5);
			dress(ivy, null, dyed(Items.LEATHER_CHESTPLATE, 0x5e7c16), null, null);
			luna.at(m.getX() + .9, m.getY(), m.getZ() + 2.9, 180).holds(map).look(m.getX() + .5, m.getY() + .3, m.getZ() + .5);
			finn.at(m.getX() - 1.8, m.getY(), m.getZ() + 1.4, -90).holds(Items.LANTERN).look(m.getX() + .5, m.getY() + .2, m.getZ() + .5);
			dress(finn, null, dyed(Items.LEATHER_CHESTPLATE, 0xf9801d), null, null);
			kai.at(m.getX() - 1.9, m.getY(), m.getZ() - .8, -90).holds(Items.WOODEN_SHOVEL).look(m.getX() + .5, m.getY() + .2, m.getZ() + .5);
			dress(kai, null, dyed(Items.LEATHER_CHESTPLATE, 0x3c44aa), null, null);
			rex.at(m.getX() + 200, 200, m.getZ(), 0).falls = false;
			for (int[] p : BACK) l.setBlock(m.offset(p[0], -1, p[1]), Blocks.SAND.defaultBlockState(), 18);
		});
		drawn();
		Vec3[][] cams = { { v.p(-4, -.5, 1.7), v.p(.5, -.1, .55) }, { v.p(-3.6, 1.5, 1.6), v.p(.6, -.4, .5) }, { v.p(-4.2, -2.6, 1.5), v.p(.6, 0, .55) } };
		fov(55);
		for (int i = 0; i < 3; i++) {
			camera(null, cams[i][0], cams[i][1]);
			server(s -> { ivy.swing(); kai.swing(); s.overworld().levelEvent(2001, m.offset(-1, -1, 0), Block.getId(Blocks.SAND.defaultBlockState())); s.overworld().levelEvent(2001, m.offset(0, -1, 0), Block.getId(Blocks.SAND.defaultBlockState())); });
			wait(1);
			photo("hunt_dig" + (i + 1));
		}
		// The great moment, through the chest's own code.
		for (int i = 0; i < 3; i++) {
			camera(null, cams[i][0], cams[i][1]);
			boolean first = i == 0;
			server(s -> {
				ServerLevel l = s.overworld();
				if (first) {
					for (int[] p : BACK) l.setBlock(m.offset(p[0], -1, p[1]), Blocks.AIR.defaultBlockState(), 18);
					ItemStack map = luna.p.getMainHandItem().copy();
					ivy.holds(map);
					use(ivy, chest);
					ivy.p.closeContainer();
					ivy.holds(Items.MUSIC_DISC_OTHERSIDE).offHand(Items.GOLD_INGOT);
				}
				l.sendParticles(ParticleTypes.WAX_ON, chest.getX() + .5, chest.getY() + 1, chest.getZ() + .5, 26, .5, .4, .5, 3);
				finn.jump(); luna.jump(); luna.swing(); kai.jump(); kai.swing();
			});
			wait(3);
			photo("hunt_open" + (i + 1));
			wait(3);
			photo("hunt_open" + (i + 1) + "b");
			wait(12);
		}
		// The menus of the one who hides something.
		play(m.getX() + 1.7, m.getY() - 1, m.getZ() + .5, Vec3.atCenterOf(chest));
		server(s -> {
			s.overworld().setBlock(chest, Blocks.AIR.defaultBlockState(), 18);
			away2(ivy, luna, finn, kai);
			place(me(s), chest);
			fill(s.overworld(), chest, new ItemStack(Items.DIAMOND, 7), new ItemStack(Items.GOLD_INGOT, 32), new ItemStack(Items.ENDER_PEARL, 8), new ItemStack(Items.MUSIC_DISC_CAT), new ItemStack(Items.EMERALD, 19), new ItemStack(Items.NAME_TAG, 2), new ItemStack(Items.GOLDEN_CARROT, 12), new ItemStack(Items.SADDLE));
			for (ItemStack x : List.of(new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.TORCH, 40), new ItemStack(Items.BREAD, 11), new ItemStack(Items.SAND, 23))) me(s).getInventory().add(x);
			use(me(s), chest);
		});
		wait(14);
		mouse(2, 2);
		page("bury_chest");
		t.runOnClient(mc -> {
			try {
				var f = mc.screen.getClass().getDeclaredField("draft"); f.setAccessible(true);
				Object draft = f.get(mc.screen);
				for (String[] x : new String[][] { { "title", "The captain's lunch box" }, { "riddle", "Count the waves until you are hungry. Then turn your back to the sea, take three steps, and dig where nobody would picnic." } }) { var d = draft.getClass().getDeclaredField(x[0]); d.setAccessible(true); d.set(draft, x[1]); }
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
		click("Lock it and draw the map");
		mouse(2, 2);
		page("bury_map");
		click("Lock it and draw the map");
		wait(50);
		page("treasure_map");
		close();
		// Some more of them, old and new.
		server(s -> {
			ServerLevel l = s.overworld();
			String[][] more = { { "Rex", "Luna", "Nobody looks under the oak" }, { "Finn", "Ivy", "Three doors, one shovel" }, { "Kai", "Finn", "Sorry about the creeper" }, { "Luna", "", "X marks my lunch" }, { "Ivy", "", "Colder than you think" } };
			ItemStack[][] loot = { { new ItemStack(Items.DIAMOND, 6), new ItemStack(Items.IRON_INGOT, 30), new ItemStack(Items.GOLDEN_APPLE, 2) }, { new ItemStack(Items.EMERALD, 14), new ItemStack(Items.ENDER_PEARL, 5) }, { new ItemStack(Items.NETHERITE_SCRAP, 2), new ItemStack(Items.TNT, 12), new ItemStack(Items.CAKE), new ItemStack(Items.GOLD_INGOT, 20) }, { new ItemStack(Items.DIAMOND, 3) }, { new ItemStack(Items.MUSIC_DISC_FAR) } };
			for (int i = 0; i < more.length; i++) {
				String[] x = more[i];
				Actor by = actors.stream().filter(a -> a.profile.name().equals(x[0])).findFirst().orElseThrow();
				BlockPos at = m.offset(8 + i * 3, 30, 12);
				fresh(by);
				by.falls = false;
				by.p.setPos(at.getX() + 1.5, at.getY(), at.getZ() + .5);
				bury(by, at, x[2], "", loot[i]);
				ItemStack map = map(by);
				if (!x[1].isEmpty()) { Actor f = actors.stream().filter(a -> a.profile.name().equals(x[1])).findFirst().orElseThrow(); fresh(f); f.falls = false; f.p.setPos(at.getX() + 1.5, at.getY(), at.getZ() + .5); f.holds(map); use(f, at); f.p.closeContainer(); }
			}
		});
		wait(10);
		open(() -> PhoneApps.get("museum").open().get());
		click("Treasure hunts");
		page("hunts_app");
	}
	private void away2(Actor... all) { int i = 0; for (Actor a : all) { fresh(a); a.at(a.p.getX() + 300 + i++ * 3, 200, a.p.getZ(), 0).falls = false; } }

	private static void use(net.minecraft.server.level.ServerPlayer p, BlockPos at) { p.level().getBlockState(at).useWithoutItem(p.level(), p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)); }
	private static void use(Actor a, BlockPos at) { use(a.p, at); }
	private static void place(net.minecraft.server.level.ServerPlayer p, BlockPos at) {
		var state = Museum.CHEST.defaultBlockState().setValue(dev.season.museum.TreasureBlock.FACING, Direction.EAST);
		p.level().setBlock(at, state, 3);
		Museum.CHEST.setPlacedBy(p.level(), at, state, p, new ItemStack(Museum.CHEST));
	}
	private static void fill(ServerLevel l, BlockPos at, ItemStack... things) {
		int[] slots = { 1, 4, 7, 10, 12, 15, 19, 22, 25 };
		var stock = ((dev.season.museum.TreasureEntity) l.getBlockEntity(at)).stock();
		for (int i = 0; i < things.length; i++) stock.setItem(slots[i], things[i].copy());
	}
	/** Hides something with the mod's own hands. The map is in the pocket afterwards. */
	private static void bury(Actor a, BlockPos at, String title, String riddle, ItemStack... things) {
		place(a.p, at);
		fill(a.p.level(), at, things);
		use(a, at);
		String wrong = dev.season.museum.Hunts.bury(a.p, title, riddle, true);
		if (wrong != null) note("not buried: " + wrong);
	}
	private static ItemStack map(Actor a) { for (int i = 0; i < a.p.getInventory().getContainerSize(); i++) if (a.p.getInventory().getItem(i).is(Museum.TREASURE_MAP)) return a.p.getInventory().removeItemNoUpdate(i); note("no map"); return ItemStack.EMPTY; }

	// ---- the newspaper ----

	/** The page as all friends see it: only whoever runs the server has the row of buttons to start a surprise by hand. */
	private void reader() {
		server(s -> {
			var issues = Reporter.issues(s);
			dev.season.api.Net.send(me(s), new dev.season.events.Events.Sheet(issues.isEmpty() ? Optional.empty() : Optional.of(issues.getFirst()), issues.stream().map(dev.season.events.Issue::number).toList(), Reporter.draft(s).size(), false, false));
		});
		wait(12);
	}

	private void news() {
		cmd("time set 5000");
		BlockPos m = clearing();
		Actor nora = who("Nora"), milo = who("Milo"), zed = who("Zed"), ivy = who("Ivy"), rex = who("Rex"), luna = who("Luna"), finn = who("Finn"), kai = who("Kai");
		Vec3 stand = ask(s -> Vec3.atBottomCenterOf(top(s.overworld(), m.getX() + 6, m.getZ())));
		play(stand.x, stand.y, stand.z, new Vec3(m.getX() - 10, stand.y + 2.5, m.getZ()), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 14), new ItemStack(dev.season.Season.PHONE));
		drawn();
		server(s -> {
			for (Actor a : List.of(nora, milo, zed, ivy, rex, luna, finn, kai)) { fresh(a); a.at(m.getX() + 300, 200, m.getZ(), 0).falls = false; }
			clock(s, 2 * Clock.DAY + 500);
			// Two older papers, so that there is something to turn back to.
			tell(s, "crash.open", 75, kai, Map.of(), "crash");
			tell(s, "creeper", 45, luna, Map.of(), "creeper");
			Reporter.print(s);
			clock(s, 4 * Clock.DAY + 500);
			tell(s, "story/mine_diamond", 80, nora, Map.of(), "diamond");
			tell(s, "cactus", 40, finn, Map.of(), "cactus");
			Reporter.print(s);
			clock(s, 6 * Clock.DAY + 500);
			for (Object[] x : new Object[][] { { nora, 3120, 1_840_000, 41 }, { milo, 4312, 960_000, 12 }, { zed, 1204, 2_310_000, 87 }, { ivy, 2087, 1_120_000, 23 }, { rex, 988, 640_000, 34 } }) {
				var p = ((Actor) x[0]).p;
				p.awardStat(net.minecraft.stats.Stats.JUMP, (int) x[1]); p.awardStat(net.minecraft.stats.Stats.WALK_ONE_CM, (int) x[2]); p.awardStat(net.minecraft.stats.Stats.MOB_KILLS, (int) x[3]);
			}
			ivy.p.awardStat(net.minecraft.stats.Stats.FISH_CAUGHT, 58);
			tell(s, "lava.rich", 92, milo, Map.of("loot", "37 Diamonds", "n", "9"), "lava");
			tell(s, "cart.robbed", 78, zed, Map.of("n", "$1,925"), "cart");
			tell(s, "fish.record", 64, ivy, Map.of("n", "11.8 kg", "item", "salmon"), "fish");
			tell(s, "bed.wrong", 58, finn, Map.of("other", "Nora"), "bed");
			tell(s, "moon", 54, rex, Map.of("n", "11"), "moon");
			tell(s, "llama", 50, kai, Map.of(), "swords");
			News.publish(s, "Luna digs up a treasure", "Rex had buried \"Nobody looks under the oak\" 2 game days ago. Inside: 6 Diamond, 30 Iron Ingot, 2 Golden Apple.", new ItemStack(Items.DIAMOND));
			News.publish(s, "Museum shows the first Elytra", "Nora brought it. The museum paid $1,000 for this legendary piece.", new ItemStack(Items.ELYTRA));
			Reporter.print(s);
		});
		for (int i = 1; i <= 4; i++) { wait(i == 1 ? 30 : 104); noToasts(); t.runOnClient(mc -> mc.gui.getChat().clearMessages(true)); view("news_banner" + i); }
		noBanners();
		open(() -> PhoneApps.get("news").open().get());
		wait(10);
		mouse(2, 2);
		page("news_1");
		for (int i = 2; i <= 5; i++) { t.runOnClient(mc -> mc.screen.mouseScrolled(mc.screen.width / 2.0, mc.screen.height / 2.0 + 20, 0, -4)); wait(25); page("news_" + i); }
		close();
		open(() -> dev.season.client.phone.PhoneApps.get("news").open().get());
		click("Right now");
		reader();
		page("now_quiet");
		server(s -> { s.overworld().getChunk(m.offset(-420, 0, -190)); Crash.start(s, top(s.overworld(), m.getX() - 420, m.getZ() - 190)); });
		wait(50);
		reader();
		page("now_crash");
		close();
		wait(20);
		t.runOnClient(mc -> dev.season.client.phone.HomeScreen.open());
		wait(14);
		mouse(2, 2);
		page("phone_home");
		over();
	}
	private static void tell(net.minecraft.server.MinecraftServer s, String key, int weight, Actor who, Map<String, String> words, String art) { UUID id = who.id(); Reporter.write(s, key, weight, key, id, words, art, null); }
}
