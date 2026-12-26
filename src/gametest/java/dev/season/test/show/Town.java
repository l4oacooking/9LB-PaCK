package dev.season.test.show;

import dev.season.Season;
import dev.season.client.phone.PhoneApps;
import dev.season.bank.Loans;
import dev.season.bank.Teller;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.jobs.Bounties;
import dev.season.jobs.PosterBlockEntity;
import dev.season.jobs.Trophy;
import dev.season.jobs.TrophyBlockEntity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The town of the friends: bank, market, notice board, and what hangs, lies and happens there. */
public class Town extends Studio {
	/** Found by looking around; null = look again. */
	private static final BlockPos HERE = new BlockPos(1056, 65, -2400);

	private BlockPos o;
	private TownKit k;
	private List<TownPlan.Spot> spots = List.of();
	private Actor nora, milo, zed, ivy, rex, luna, finn, kai;

	@Override protected void scenes() {
		build();
		people();
		scene("cover", this::cover);
		scene("street", this::street);
		scene("vault", this::vault);
		scene("board", this::board);
		scene("chase", this::chase);
		scene("again, cover", this::coverAgain);
		scene("again, chase", this::chaseAgain);
		scene("last, bank and work", this::last);
		scene("menus", this::menus);
		scene("caught", this::caught);
	}

	// ---- first ----

	private void build() {
		t.runOnClient(mc -> { mc.options.renderDistance().set(16); mc.options.hideGui = true; });
		o = HERE;
		if (o == null) {
			long before = System.currentTimeMillis();
			spots = ask(s -> TownPlan.scout(s.overworld(), 2400));
			note("looked around in " + (System.currentTimeMillis() - before) + " ms");
			for (TownPlan.Spot s : spots) note(s.toString());
			o = spots.getFirst().at();
		}
		server(s -> { ServerPlayer p = me(s); p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(s.overworld(), o.getX() + 8, o.getY() + 12, o.getZ() + 8, java.util.Set.of(), 90, 20, false); });
		wait(60);
		server(s -> { TownData.quiet(s); load(s.overworld(), o, 6); k = new TownKit(s.overworld(), o); TownPlan.build(k); });
		for (Object[] a : TownPlan.TREES) {
			int y = ask(s -> TownKit.ground(s.overworld(), o.getX() + (int) a[1], o.getZ() + (int) a[2]));
			w.getServer().runCommand("execute positioned %d %d %d run place feature minecraft:%s".formatted(o.getX() + (int) a[1], y, o.getZ() + (int) a[2], a[0]));
		}
		server(s -> k.meadow(-60, -60, 70, 55, 5, "short_grass|short_grass|short_grass|short_grass|fern|dandelion|poppy|oxeye_daisy|cornflower|azure_bluet|pink_tulip|allium|short_grass"));
		cmd("kill @e[type=item]");
	}

	private void people() {
		nora = actor("Nora", 2); milo = actor("Milo", 4); zed = actor("Zed", 7); ivy = actor("Ivy", 12); rex = actor("Rex", 15); luna = actor("Luna", 0); finn = actor("Finn", 9); kai = actor("Kai", 5);
		server(s -> {
			int i = 0;
			for (Actor a : actors) put(a, -8 + 2 * i++, 0, 9, 0, 1, 0);
			// The counters come first, the friends sell there.
			for (int x = -4; x <= 4; x += 2) {
				BlockPos at = k.pos(TownPlan.BANK_X + x, 2, TownPlan.BANK_Z - 7);
				BlockState c = TownKit.state("season:bank_counter[facing=south,half=lower]");
				s.overworld().setBlock(at.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
				s.overworld().setBlock(at, c, 3);
				c.getBlock().setPlacedBy(s.overworld(), at, c, null, ItemStack.EMPTY);
			}
			TownData.stalls(s, k, all(s));
		});
		wait(5);
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.setInvulnerable(true); TownData.life(s, k, counter(), all(s)); });
		wait(3);
		server(s -> { TownData.clock(s, 5.02); });
		wait(45);
		server(s -> { TownData.today(s, all(s)); posters(s.overworld()); });
		wait(10);
	}

	private BlockPos counter() { return k.pos(TownPlan.BANK_X, 2, TownPlan.BANK_Z - 7); }
	private Map<String, ServerPlayer> all(MinecraftServer s) { Map<String, ServerPlayer> m = new LinkedHashMap<>(); m.put("me", me(s)); for (Actor a : actors) m.put(a.profile.name(), a.p); return m; }

	private void posters(ServerLevel l) {
		TownKit b = k.at(TownPlan.BOARD_X, 0, TownPlan.BOARD_Z);
		Object[][] wanted = { { -2, zed }, { 0, null }, { 2, finn } };
		for (Object[] q : wanted) {
			b.put((int) q[0], 2, 1, "season:jobs_poster[facing=south]");
			if (l.getBlockEntity(b.pos((int) q[0], 2, 1)) instanceof PosterBlockEntity e && q[1] != null) try {
				var pin = PosterBlockEntity.class.getDeclaredMethod("pin", Optional.class);
				pin.setAccessible(true);
				pin.invoke(e, Optional.of(((Actor) q[1]).id()));
			} catch (ReflectiveOperationException x) { throw new IllegalStateException(x); }
		}
		Object[][] heads = { { -3, 2, milo, "Milo", "Rex", 800L, 2L }, { 3, 2, rex, "Rex", "Nora", 1200L, 3L } };
		for (Object[] h : heads) {
			b.put((int) h[0], (int) h[1], 1, "season:jobs_trophy[facing=south,wall=true]");
			if (l.getBlockEntity(b.pos((int) h[0], (int) h[1], 1)) instanceof TrophyBlockEntity e) e.set(Bounties.trophy(((Actor) h[2]).profile, new Trophy((String) h[3], (String) h[4], (long) h[5], (long) h[6])));
		}
	}

	// ---- helpers ----

	/** Puts somebody there, looking at a point; all counted from the fountain. */
	private Actor put(Actor a, double x, double y, double z, double lx, double ly, double lz) { a.at(o.getX() + x, o.getY() + y, o.getZ() + z, 0); a.look(o.getX() + lx, o.getY() + ly, o.getZ() + lz); a.p.setYBodyRot(a.p.getYRot()); return a; }
	/** Two who talk with each other. */
	private void talk(Actor a, double x, double z, Actor b, double x2, double z2) { put(a, x, 0, z, x2, 1.6, z2); put(b, x2, 0, z2, x, 1.6, z); a.watch(b.p); b.watch(a.p); }
	private void go(Actor a, double x, double z) { a.walk(o.getX() + x, o.getZ() + z); }
	private void cam(double x, double y, double z, double tx, double ty, double tz, int fov) { fov(fov); camera(o.getX() + x, o.getY() + y, o.getZ() + z, o.getX() + tx, o.getY() + ty, o.getZ() + tz); }
	private void snap(String name) { t.runOnClient(mc -> mc.options.hideGui = true); view(name); }
	private void bright(double much) { t.runOnClient(mc -> mc.options.gamma().set(much)); }
	private void gui(int scale) { t.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeDisplay(); }); wait(2); }
	private void time(int ticks) { cmd("time set " + ticks); wait(2); }
	private void bare(Actor a) { a.watch(null); a.wears(null, null, null, null); a.holds(ItemStack.EMPTY); a.p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); a.stop(); a.each = null; }

	// ---- 1: the cover ----

	private void busy() {
		server(s -> {
			for (Actor a : actors) bare(a);
			put(milo.holds(Items.DIAMOND_PICKAXE), 9.25, 0, 7.4, 8.75, 1.6, 9).watch(ivy.p);
			put(ivy.holds(Items.CAKE), 8.75, 0, 9, 9.25, 1.6, 7.4).watch(milo.p);
			put(kai.holds(Items.DIAMOND), 7.9, 0, 7.9, 9.4, 1.7, 8.3);
			put(luna.holds(Items.WATER_BUCKET), 3.9, 1, 1.4, 0, 2.5, 0);
			put(finn.holds(Items.LEAD), -7, 0, 3.6, 2, 1.4, 4);
			put(rex.holds(Items.IRON_SWORD), 8.7, 0, -7.4, 8.5, 2.4, -10).wears(null, Items.LEATHER_CHESTPLATE, null, Items.IRON_BOOTS);
			zed.holds(Items.GOLD_BLOCK);
			nora.holds(Items.BREAD).offHand(Items.CAKE).wears(null, null, null, Items.LEATHER_BOOTS);
		});
	}
	private void animals() {
		cmdAt(o, "summon cow ~-10.5 ~ ~3.4 {Rotation:[-90f,0f],NoAI:1b}", "summon cat ~2 ~ ~6 {NoAI:1b,Rotation:[120f,0f]}", "summon chicken ~5.5 ~ ~-6 {NoAI:1b,Rotation:[60f,0f]}", "summon chicken ~6.8 ~ ~-5 {NoAI:1b,Rotation:[160f,0f]}", "summon sheep ~-22 ~ ~12 {NoAI:1b}", "summon sheep ~-25 ~ ~8 {NoAI:1b,Rotation:[80f,0f]}");
	}
	/** Whoever is on the way walks some steps, so that legs and arms swing. */
	private void moving() { server(s -> { put(zed, 8.8, 0, -1.2, -5, 2, -12); go(zed, -4, -10); put(nora, 12.6, 0, 3.6, 0, 1, 5.6); go(nora, 4, 5.4); luna.jump(); }); wait(8); }

	private void cover() {
		busy();
		animals();
		bright(1);
		double[][] at = { { 16.4, 3.9, 10.6, -8, 4.5, -2, 56 }, { 16.2, 5.4, 10.9, -8, 4.5, -2.2, 56 } };
		cam(17, 3.4, 11, -7, 4.2, -1.8, 58);
		time(12100);
		wait(80);
		drawn();
		for (int when : new int[] { 12100, 12300, 12450, 12650 }) {
			time(when);
			for (int i = 0; i < at.length; i++) { cam(at[i][0], at[i][1], at[i][2], at[i][3], at[i][4], at[i][5], (int) at[i][6]); moving(); snap("cover_" + (i == 0 ? "low_" : "high_") + when); }
			cam(28, 24, 38, -15, 0, -5, 52);
			wait(4);
			snap("cover_over_" + when);
			cam(20, 17, 34, -13, 1, -6, 56);
			snap("cover_over2_" + when);
		}
		for (int when : new int[] { 3000, 12200 }) {
			time(when);
			bright(when == 3000 ? .5 : 1);
			cam(1.2, 3, 16.6, -3.5, 5, -12, 58);
			server(s -> { put(milo, 3.4, 0, 6.6, 1.8, 1.6, 6.8).watch(kai.p); put(kai, 1.7, 0, 6.8, 3.4, 1.6, 6.6).watch(milo.p); put(ivy, -3.2, 0, 7.4, -3.4, 1, -6); go(ivy, -3.6, 2); });
			moving();
			snap("cover_b_" + when);
			server(s -> { put(finn.holds(Items.FISHING_ROD), -45.4, -1.5, 4.2, -52, -2, 0); put(ivy.holds(Items.COD), -44, -1.5, 6.4, -45.4, .1, 4.2).watch(finn.p); });
			cam(-51.5, 1.4, 11, -30, 2.6, 0, 55);
			wait(4);
			snap("cover_pier_" + when);
			busy();
		}
		time(3000);
		bright(.5);
		cam(at[0][0], at[0][1], at[0][2], at[0][3], at[0][4], at[0][5], 56);
		moving();
		snap("cover_low_day");
		cmdAt(o, "kill @e[type=cat]", "tp @e[type=chicken] ~40 ~-20 ~0");
	}

	private void coverAgain() {
		busy();
		animals();
		bright(1);
		time(12300);
		cam(31, 17, .5, -14, 0, -1, 55);
		wait(80);
		drawn();
		// Down the street from above, into the sunset.
		for (int when : new int[] { 12200, 12400, 12700, 13100 }) {
			time(when);
			server(s -> { put(rex.holds(Items.DIAMOND_BLOCK), 17, 0, .8, 40, 1.4, .8); go(rex, 40, .8); put(finn.holds(Items.LEAD), 21, 0, -1.6, 0, 1.4, -1.6); go(finn, 0, -1.6); });
			cam(31, 17, .5, -14, 0, -1, 55);
			moving();
			snap("cover_east_" + when);
			cam(30, 11, 1.5, -14, 2, -1, 60);
			snap("cover_east2_" + when);
		}
		busy();
		// The square with lamps at night.
		for (int when : new int[] { 13000, 13500, 18000 }) { time(when); cam(16.4, 3.9, 10.6, -8, 4.5, -2, 56); wait(20); moving(); snap("cover_night_" + when); }
		// From the lake.
		for (int when : new int[] { 3000, 12100 }) { time(when); bright(when == 3000 ? .5 : 1); cam(-52, 13, 24, -6, 2, -6, 50); wait(6); snap("cover_west_" + when); }
		// From the south, with nothing in the way.
		cmdAt(o, "fill ~-4 ~ ~6 ~1 ~1 ~8 air", "fill ~2 ~ ~8 ~6 ~1 ~11 air", "kill @e[type=item]");
		for (int when : new int[] { 3000, 12200, 13000 }) {
			time(when);
			bright(when == 3000 ? .5 : 1);
			cam(.4, 2.5, 14.6, -3.6, 5, -12, 60);
			server(s -> { put(milo, 2.8, 0, 7.6, 1.2, 1.6, 7.9).watch(kai.p); put(kai, 1.1, 0, 7.9, 2.8, 1.6, 7.6).watch(milo.p); put(ivy, -2.6, 0, 5.2, -4.4, 1, 14); go(ivy, -3.6, 14); });
			wait(6);
			moving();
			snap("cover_south_" + when);
		}
		cmdAt(o, "tp @e[type=chicken] ~40 ~-20 ~0", "tp @e[type=cat] ~40 ~-20 ~0");
	}

	// ---- 3: the market ----

	private void street() {
		server(s -> {
			for (Actor a : actors) bare(a);
			put(zed.holds(Items.GOLDEN_CARROT), 16.7, 0, -2.3, 17, 1.2, -4);
			put(kai, 22.5, 0, -3.5, 21.5, 1.4, -1.6);
			put(rex.holds(Items.BOW), 21.2, 0, -1.9, 22.4, 1.5, -3.5);
			put(milo, 19.6, 0, 4.4, 18, 1.3, 2.4);
			put(finn.holds(Items.OAK_LOG), 17.9, 0, 2.3, 18.2, 1.2, 4);
			put(luna.holds(Items.SUNFLOWER), 26.6, 0, -3.5, 27.6, 1.5, -1.5);
			put(ivy.holds(Items.LANTERN), 27.7, 0, -1.6, 26.6, 1.5, -3.5);
			nora.holds(Items.CAKE).offHand(Items.BREAD);
		});
		time(12200);
		bright(1);
		cam(33.5, 2.4, .8, 10, 2.9, -.3, 52);
		wait(40);
		drawn();
		strolling();
		snap("street_evening");
		time(12700);
		strolling();
		snap("street_dusk");
		cam(30.6, 1.8, 1.9, 18, 2.2, -2.2, 52);
		snap("street_low_dusk");
		time(3500);
		bright(.5);
		strolling();
		cam(33.5, 2.4, .8, 10, 2.9, -.3, 52);
		snap("street_day");
		cam(13, 2.2, 1.2, 26, 2.3, -1.6, 55);
		strolling();
		snap("street_east");
		server(s -> put(nora, 18.6, 0, -3.5, 16.8, 1.5, -2.3));
		cam(19.9, 1.8, -.5, 16.7, 1.2, -3.5, 52);
		wait(4);
		snap("stall_food");
		cam(24.4, 1.8, -.2, 21.2, 1.3, -3.4, 52);
		snap("stall_tools");
		cam(20.6, 1.9, .6, 17.8, 1.2, 3.8, 52);
		snap("stall_wood");
		cam(29.8, 1.8, .4, 26.4, 1.3, -3.6, 52);
		snap("stall_plants");
	}
	/** Nora comes up the street with the shopping. */
	private void strolling() { server(s -> { put(nora, 25.6, 0, .9, 40, 1.4, 1); go(nora, 40, .9); }); wait(9); }

	// ---- 2: the bank ----

	private void vault() {
		double bx = TownPlan.BANK_X + .5, bz = TownPlan.BANK_Z;
		server(s -> {
			for (Actor a : actors) bare(a);
			put(nora.holds(Items.IRON_BLOCK), bx, 2, bz - 5.2, bx, 3.2, bz - 7);
			put(kai.holds(Items.DIAMOND).offHand(Items.DIAMOND), bx - 2, 2, bz - 5.2, bx - 2, 3.2, bz - 7).wears(Items.IRON_HELMET, null, null, Items.IRON_BOOTS);
			put(milo.holds(Items.OAK_LOG), bx + 2, 2, bz - 5.2, bx + 2, 3.2, bz - 7);
			put(ivy.holds(Items.GOLD_INGOT), bx + 3.9, 2, bz - 2.9, bx + 2.4, 3.5, bz - 2.3);
			put(luna.holds(Items.EMERALD), bx + 2.3, 2, bz - 2.4, bx + 3.9, 3.5, bz - 2.9);
			put(zed.holds(Items.GOLD_BLOCK), bx - 2.7, 2, bz - 2.6, bx - 2, 3.4, bz - 5.2);
			put(finn, 12, 0, 2, bx, 3, -12);
			put(rex, 12, 0, 3, bx, 3, -12);
		});
		time(4000);
		bright(1);
		cam(bx + .3, 4.4, bz - .9, bx, 3.4, bz - 9, 65);
		wait(40);
		drawn();
		snap("vault_middle");
		cam(bx + 1.05, 3.75, bz - 7.6, bx + .75, 3.35, bz - 4, 65);
		snap("vault_faces");
		cam(bx - 4.8, 3.8, bz - 3.6, bx + .4, 3.2, bz - 7, 55);
		snap("vault_left");
		cam(bx + 4.6, 3.7, bz - 4.3, bx - .4, 3.2, bz - 6.6, 55);
		snap("vault_right");
		// Outside: with full hands up the steps.
		for (int i = 0; i < 2; i++) {
			if (i == 1) time(12200);
			bright(i == 1 ? 1 : .5);
			server(s -> { rich(); put(luna, 3.9, 1, -1.4, 0, 2.4, 0); put(nora, 12, 0, 4, 0, 1, 0); put(kai, bx - 1.4, 0, -6.6, bx - 1.4, 3, -14); put(zed, bx + 1.4, 0, -5.6, bx + 1, 3, -14); put(finn, bx + 3.2, 0, -3.4, bx + 1, 3, -14); put(rex, bx - .2, 0, -3, bx, 3, -14); go(zed, bx + 1, -14); go(rex, bx, -14); go(finn, bx + 1.6, -14); go(kai, bx - 1.2, -14); });
			cam(bx - .6, 4.6, bz + 3.2, bx + 2.6, 1, -4, 62);
			wait(9);
			for (String n : List.of("a", "b", "c")) { snap("bank_steps" + i + n); wait(3); }
			server(s -> { put(zed, bx + 1.3, 0, -.6, bx, 3, -14); put(kai, bx + .4, 0, -4.4, bx, 3, -14); put(rex, bx + 2, 0, -7, bx, 3, -14); put(finn, bx - 1, 1, -9.9, bx, 3, -14); put(nora.holds(Items.EMERALD), bx - 1.4, 0, -4.6, bx - 1.2, 1.5, 4); go(nora, bx - 1.2, 4); go(zed, bx + .8, -14); go(kai, bx, -14); go(rex, bx + .6, -14); go(finn, bx - .4, -14); });
			cam(bx + .1, 1.9, 3.6, bx, 5.9, -12, 60);
			wait(6);
			snap("bank_front" + i);
			wait(4);
			snap("bank_front" + i + "b");
			cam(5.6, 1.8, -3.6, -4.6, 5.2, -13, 58);
			snap("bank_side" + i);
		}
	}
	private void rich() { zed.holds(Items.GOLD_BLOCK); rex.holds(Items.DIAMOND_BLOCK); finn.holds(Items.IRON_BLOCK); kai.holds(Items.EMERALD_BLOCK); }

	// ---- 4: jobs and bounties ----

	private void board() {
		double bx = TownPlan.BOARD_X + .5, bz = TownPlan.BOARD_Z + 1;
		server(s -> {
			for (Actor a : actors) bare(a);
			put(nora.holds(Items.IRON_SWORD), bx - 1.5, 0, bz + 1.8, bx, 2.4, bz);
			put(milo.holds(Items.BOW), bx + 1.6, 0, bz + 1.9, bx, 2.4, bz);
			put(ivy.holds(Items.LANTERN), bx - 3.4, 0, bz + 2.2, bx - 2, 2.3, bz);
			put(rex, bx + 5.1, 0, bz + .3, bx + 1.6, 1.6, bz + 1.9).wears(null, Items.LEATHER_CHESTPLATE, null, null).sneak(true);
		});
		time(4000);
		bright(.6);
		cam(bx + .1, 2.3, bz + 5.4, bx + .1, 2.1, bz, 50);
		wait(40);
		drawn();
		snap("board_front");
		cam(bx + 1.7, 2, bz + 6.2, bx + 1.7, 1.95, bz, 48);
		snap("board_wide");
		cam(bx - 2.6, 1.9, bz + 4.6, bx + 3, 1.7, bz + .4, 50);
		snap("board_hide");
		cam(bx + 6.6, 1.5, bz + 3.2, bx + 2.2, 1.7, bz + .9, 58);
		snap("board_rex");
		cam(bx + .9, 2.5, bz + 2.2, bx + .9, 2.45, bz, 48);
		server(s -> { put(nora, bx - 3, 0, bz + 3, bx, 2.4, bz); put(milo, bx + 4, 0, bz + 3, bx, 2.4, bz); });
		snap("board_near");
		server(s -> { put(nora, bx - 1.5, 0, bz + 1.8, bx, 2.4, bz); put(milo, bx + 1.6, 0, bz + 1.9, bx, 2.4, bz); });
		time(12600);
		bright(1);
		cam(bx + 1.7, 2, bz + 6.2, bx + 1.7, 1.95, bz, 48);
		wait(8);
		snap("board_dusk");
		server(s -> rex.sneak(false));
	}

	private void hunt(String name) {
		server(s -> {
			for (Actor a : actors) bare(a);
			put(finn, 40, 0, 16, 0, 1, 0); put(kai, 22.5, 0, -3.5, 24, 1.4, 0);
			put(ivy, 24.6, 0, -2.6, 28, 1.4, 0).watch(rex.p); put(luna, 26.6, 0, -3.3, 28, 1.4, 0).watch(rex.p);
			put(rex.holds(Items.GOLD_INGOT), 13.4, 0, .5, 36, 1.5, .5).wears(null, Items.LEATHER_CHESTPLATE, null, Items.LEATHER_BOOTS);
			put(nora.holds(Items.IRON_SWORD), 11.4, 0, -.9, 36, 1.5, -.5).wears(null, Items.IRON_CHESTPLATE, null, null);
			put(milo.holds(Items.DIAMOND_AXE), 11, 0, 1.9, 36, 1.5, 1.5).wears(null, Items.CHAINMAIL_CHESTPLATE, null, null);
			put(zed.holds(Items.BOW), 9.6, 0, .4, 36, 1.5, .5);
		});
		cam(33, 1.2, 1.3, 20, 1.75, .3, 52);
		wait(20);
		server(s -> { rex.run(o.getX() + 37, o.getZ() + .5); nora.run(o.getX() + 37, o.getZ() - .9); milo.run(o.getX() + 37, o.getZ() + 1.9); zed.run(o.getX() + 37, o.getZ() + .4); });
		wait(50);
		for (int i = 1; i <= 8; i++) { if (i % 2 == 1) server(s -> { nora.swing(); milo.swing(); }); snap(name + i); }
	}
	private void chase() {
		time(3500);
		bright(.6);
		cam(33, 1.2, 1.3, 20, 1.75, .3, 52);
		wait(20);
		drawn();
		hunt("chase");
		time(12400);
		bright(1);
		hunt("chase_evening");
		// The fight in front of the board.
		time(3500);
		bright(.6);
		server(s -> {
			for (Actor a : List.of(rex, nora, milo, zed)) a.stop();
			put(rex.holds(Items.STONE_SWORD), 9.4, 0, -3, 11, 1.5, -2);
			put(nora, 11.3, 0, -3.2, 9.4, 1.5, -3);
			put(milo, 9, 0, -.9, 9.4, 1.5, -3);
			put(zed, 6.6, 0, -4, 9.4, 1.5, -3);
			rex.watch(nora.p);
		});
		cam(12.6, 1.6, 1.8, 9.6, 1.5, -3.2, 52);
		wait(20);
		for (int i = 1; i <= 6; i++) { int n = i; server(s -> { rex.p.setHealth(20); (n % 2 == 0 ? milo : nora).hit(rex.p); }); wait(1); snap("fight" + i); wait(8); server(s -> { put(rex, 9.4, 0, -3, 11, 1.5, -2); rex.watch(nora.p); rex.p.setDeltaMovement(Vec3.ZERO); }); }
	}
	private void chaseAgain() {
		double bx = TownPlan.BOARD_X + .5, bz = TownPlan.BOARD_Z + 1;
		int[] times = { 3500, 12300, 12600 };
		cam(33, 1.2, 1.3, 20, 1.75, .3, 52);
		wait(20);
		drawn();
		for (int n = 0; n < 3; n++) {
			int take = n;
			time(times[n]);
			bright(n == 0 ? .6 : 1);
			server(s -> {
				for (Actor a : actors) bare(a);
				put(finn, 40, 0, 16, 0, 1, 0); put(kai, 19.5, 0, -3.5, 24, 1.4, 0);
				put(ivy, 24.2, 0, -3.3, 28, 1.4, 0).watch(rex.p); put(luna, 26.8, 0, -3.4, 28, 1.4, 0).watch(rex.p);
				put(rex.holds(Items.GOLD_INGOT), 25, 0, .7, 36, 1.5, .9).wears(null, Items.LEATHER_CHESTPLATE, null, Items.LEATHER_BOOTS);
				put(nora.holds(Items.IRON_SWORD), 22.8, 0, -.9, 36, 1.5, -.5).wears(null, Items.IRON_CHESTPLATE, null, null);
				put(milo.holds(Items.DIAMOND_AXE), 22.4, 0, 2.5, 36, 1.5, 1.9).wears(null, Items.CHAINMAIL_CHESTPLATE, null, null);
				put(zed.holds(Items.BOW), 20.4, 0, 1.3, 36, 1.5, .9);
				rex.run(o.getX() + 37, o.getZ() + .9); nora.run(o.getX() + 37, o.getZ() - .9); milo.run(o.getX() + 37, o.getZ() + 2.3); zed.run(o.getX() + 37, o.getZ() + 1.3);
			});
			cam(33, 1.2, 1.3, 20, 1.75, .3, 52);
			wait(5 + take);
			for (String c : List.of("a", "b", "c", "d")) { server(s -> { nora.swing(); if (take != 1) milo.swing(); }); wait(1); snap("hunt" + take + c); }
		}
		// Past their own poster.
		for (int n = 0; n < 2; n++) {
			time(n == 0 ? 3500 : 12400);
			bright(n == 0 ? .6 : 1);
			server(s -> {
				for (Actor a : List.of(rex, nora, milo, zed)) a.stop();
				put(luna, bx - 9, 0, bz + 2, bx, 1.5, bz); put(ivy, 14, 0, 6, bx, 1.5, bz); put(kai, 16, 0, 5, bx, 1.5, bz);
				put(rex, bx + 3.3, 0, bz + 1.2, bx - 4, 1.5, bz + 5.6); put(nora, bx + 4.6, 0, bz + 1, bx - 4, 1.5, bz + 1.2);
				put(milo, bx + 6.1, 0, bz + 1.6, bx - 4, 1.5, bz + 5.4); put(zed, bx + 7.8, 0, bz + 2.2, bx - 4, 1.5, bz + 6);
				rex.run(o.getX() + bx - 4, o.getZ() + bz + 5.6); nora.run(o.getX() + bx - 4, o.getZ() + bz + 1.2); milo.run(o.getX() + bx - 4, o.getZ() + bz + 5.4); zed.run(o.getX() + bx - 4, o.getZ() + bz + 6);
			});
			cam(bx - 2.4, 1.3, bz + 4.4, bx + 2.8, 1.9, bz + .6, 60);
			wait(4);
			for (String c : List.of("a", "b", "c")) { server(s -> { nora.swing(); milo.swing(); }); wait(1); snap("wanted" + n + c); }
			server(s -> {
				for (Actor a : List.of(rex, nora, milo, zed)) a.stop();
				put(milo, 14, 0, 8, bx, 1.5, bz); put(zed, 15, 0, 8, bx, 1.5, bz);
				put(nora, bx - .95, 0, bz + 1.5, bx, 2.4, bz); put(rex, bx + 5.1, 0, bz + .4, bx - .9, 1.6, bz + 1.5).sneak(true);
			});
			cam(bx - 2, 2.1, bz + 3.1, bx + .8, 2.05, bz, 55);
			wait(10);
			snap("poster_close" + n);
			server(s -> rex.sneak(false));
		}
	}
	/** The bank with nothing in front of it, and one of the jobs being done. */
	private void last() {
		double bx = TownPlan.BANK_X + .5, bz = TownPlan.BANK_Z;
		cmdAt(o, "fill ~-13 ~2 ~-25 ~1 ~6 ~-12 air replace minecraft:cherry_leaves");
		time(3500);
		bright(.5);
		cam(-9.4, 1.8, 1, -5.2, 6.2, -12, 64);
		wait(60);
		drawn();
		int[] times = { 3500, 12200, 12900 };
		for (int n = 0; n < times.length; n++) {
			time(times[n]);
			bright(n == 0 ? .5 : 1);
			server(s -> {
				for (Actor a : actors) { a.stop(); bare(a); }
				rich();
				put(zed, bx + 1.3, 0, -2.2, bx, 3, -14); put(rex, bx + .3, 0, -5.2, bx, 3, -14); put(kai, bx + 2.7, 0, -6, bx, 3, -14); put(finn, 14, 0, 6, bx, 3, -14);
				put(nora.holds(Items.EMERALD), bx - .6, 0, -6.6, bx - 2.4, 1.5, 2); put(luna.holds(Items.EMERALD), bx + .4, 2, -11.2, bx, 1.5, 0);
				talk(ivy.holds(Items.CAKE), bx + 4.4, -7.4, milo.holds(Items.BREAD), bx + 5.6, -6.8);
				go(zed, bx + .4, -14); go(rex, bx, -14); go(kai, bx + .9, -14); go(nora, bx - 2.2, 4); go(luna, bx + .2, 0);
			});
			cam(-9.4, 1.8, 1, -5.2, 6.2, -12, 64);
			wait(6);
			snap("bank_wide" + n + "a");
			wait(3);
			snap("bank_wide" + n + "b");
			cam(-7.9, 1.5, -.9, -5.2, 5.9, -12, 72);
			snap("bank_wide" + n + "c");
		}
		// Inside, everybody in the picture.
		time(4000);
		bright(1);
		server(s -> {
			for (Actor a : actors) { a.stop(); bare(a); }
			put(nora.holds(Items.IRON_BLOCK), bx, 2, bz - 5.2, bx, 3.2, bz - 7);
			put(kai.holds(Items.DIAMOND).offHand(Items.DIAMOND), bx - 2, 2, bz - 5.2, bx - 2, 3.2, bz - 7).wears(Items.IRON_HELMET, null, null, Items.IRON_BOOTS);
			put(milo.holds(Items.OAK_LOG), bx + 2, 2, bz - 5.2, bx + 2, 3.2, bz - 7);
			put(ivy.holds(Items.GOLD_INGOT), bx - 4, 2, bz - 5.2, bx - 4, 3.2, bz - 7);
			put(zed.holds(Items.GOLD_BLOCK), bx + 3.2, 2, bz - 3.7, bx + 2.2, 3.4, bz - 2.8); put(luna.holds(Items.EMERALD), bx + 2.1, 2, bz - 4, bx + 3.2, 3.5, bz - 3.7); zed.watch(luna.p); luna.watch(zed.p);
			put(finn, 12, 0, 2, bx, 3, -12); put(rex, 12, 0, 3, bx, 3, -12);
		});
		cam(bx - .4, 4.3, bz - .9, bx, 3.6, bz - 9, 65);
		wait(20);
		snap("vault_wide");
		// Job: catch fish. From the water, with the town behind.
		for (int n = 0; n < 2; n++) {
			time(n == 0 ? 3500 : 12200);
			bright(n == 0 ? .5 : 1);
			server(s -> {
				for (Actor a : actors) bare(a);
				put(finn.holds(Items.FISHING_ROD), -46.1, -1.5, 4.9, -55, -2.5, 8.8);
				put(ivy.holds(Items.COD), -45.1, -1.5, 6.1, -46.1, .1, 4.9).watch(finn.p);
			});
			cam(-52, .1, 8.6, -42, 1.4, 2.4, 55);
			wait(20);
			server(s -> finn.p.gameMode.useItem(finn.p, s.overworld(), finn.p.getMainHandItem(), InteractionHand.MAIN_HAND));
			wait(50);
			drawn();
			snap("job_fish" + n + "a");
			cam(-51, .9, 1.4, -42, 1.6, 7, 55);
			snap("job_fish" + n + "b");
		}
	}
	/** I catch Rex myself: what the hunter sees. Comes last, because the bounty is over then. */
	private void caught() {
		gui(3);
		time(3500);
		bright(.6);
		server(s -> { for (Actor a : actors) bare(a); put(rex.holds(Items.GOLD_INGOT), 9.4, 0, -3, 12, 1.5, -2); put(luna, 4.6, 0, -5, 9.4, 1.5, -3); put(zed, 11.6, 0, -7.4, 9.4, 1.5, -3); put(kai, 12.9, 0, -6.2, 9.4, 1.5, -3); ServerPlayer p = me(s); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0); p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD)); p.getInventory().setItem(1, new ItemStack(Items.BOW)); p.getInventory().setItem(2, new ItemStack(Items.BREAD, 12)); });
		me(11.2, 0, -.6, 9.4, 1.4, -3);
		fov(65);
		wait(20);
		look(new Vec3(o.getX() + 9.4, o.getY() + 1.5, o.getZ() - 3));
		calm();
		t.runOnClient(mc -> { mc.options.hideGui = false; mc.gui.getChat().clearMessages(true); });
		view("caught_before");
		server(s -> { ServerPlayer p = me(s); p.swing(InteractionHand.MAIN_HAND, true); rex.p.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 100); });
		for (int i = 1; i <= 4; i++) { wait(i == 1 ? 4 : 8); t.runOnClient(mc -> mc.getToastManager().clear()); view("caught" + i); }
		t.runOnClient(mc -> mc.options.hideGui = true);
	}

	// ---- the menus ----

	private void me(double x, double y, double z, double tx, double ty, double tz) {
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.teleportTo(s.overworld(), o.getX() + x, o.getY() + y, o.getZ() + z, java.util.Set.of(), 0, 0, false); });
		wait(5);
		look(new Vec3(o.getX() + tx, o.getY() + ty, o.getZ() + tz));
		wait(5);
	}
	private void calm() {
		t.runOnClient(mc -> { mc.options.hideGui = true; ((java.util.Collection<?>) TownData.secret("client.phone.Banners", "WAITING")).clear(); TownData.secret("client.phone.Banners", "now", null); });
	}
	private void app(String id) { calm(); open(() -> PhoneApps.get(id).open().get()); }
	private void shotOf(String name) { t.getInput().setCursorPos(3, 3); calm(); wait(6); menu(name); }
	@SuppressWarnings({ "unchecked", "rawtypes" }) private void page(String type, String field, Object to) { t.runOnClient(mc -> TownData.secret(type, field, to instanceof String s ? Enum.valueOf((Class) type(type, field), s) : to)); }
	private static Class<?> type(String type, String field) { try { return Class.forName("dev.season." + type).getDeclaredField(field).getType(); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }

	private void press(double x, double y) { t.runOnClient(mc -> { if (mc.screen != null) { mc.screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false); if (mc.screen != null) mc.screen.mouseReleased(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0))); } }); wait(8); }
	/** Clicks the button with these words. */
	private boolean click(String words) {
		double[] at = t.computeOnClient(mc -> { for (GuiEventListener c : mc.screen.children()) if (c instanceof AbstractWidget b && b.visible && b.active && b.getMessage().getString().contains(words)) return new double[] { b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0 }; return null; });
		if (at == null) { note("no button \"" + words + "\", there are " + t.computeOnClient(mc -> mc.screen.children().stream().filter(c -> c instanceof AbstractWidget b && b.visible).map(c -> c.getClass().getSimpleName() + ":" + ((AbstractWidget) c).getMessage().getString()).toList().toString())); return false; }
		press(at[0], at[1]);
		return true;
	}
	private void row(int n) {
		double[] at = t.computeOnClient(mc -> { for (GuiEventListener c : mc.screen.children()) if (c instanceof Rows<?> r && r.visible) try { var f = Rows.class.getDeclaredField("row"); f.setAccessible(true); return new double[] { r.getX() + 30, r.getY() + (f.getInt(r) + 2) * n + 6 }; } catch (ReflectiveOperationException e) { return null; } return null; });
		if (at == null) note("no rows here"); else press(at[0], at[1]);
	}
	private void type(int n, String text) { t.runOnClient(mc -> { int i = 0; for (GuiEventListener c : mc.screen.children()) if (c instanceof Field f && f.visible && i++ == n) f.setValue(text); }); wait(4); }

	private void menus() {
		time(4000);
		bright(.6);
		gui(3);
		t.getInput().setCursorPos(3, 3);
		double bx = TownPlan.BANK_X + .5, bz = TownPlan.BANK_Z;
		server(s -> { for (Actor a : actors) bare(a); int i = 0; for (Actor a : actors) put(a, -9 + 2 * i++, 0, 13, 0, 1, 0); });
		server(s -> TownData.pockets(me(s)));
		me(bx, 2, bz - 4.8, bx, 3.4, bz - 7);
		calm();
		gui(4);
		server(s -> Teller.open(me(s), counter()));
		wait(14);
		shotOf("menu_counter");
		row(1);
		shotOf("menu_counter_gold");
		close();
		gui(3);
		for (String p : List.of("ACCOUNT", "SEND", "PRICES", "RICH")) { page("client.bank.BankScreen", "page", p); app("bank"); shotOf("menu_bank_" + p.toLowerCase(java.util.Locale.ROOT)); if (p.equals("PRICES")) { row(0); shotOf("menu_bank_chart_gold"); close(); app("bank"); row(3); shotOf("menu_bank_chart_iron"); t.getInput().setCursorPos(800, 552); wait(3); calm(); menu("menu_bank_chart_mouse"); } close(); }
		server(s -> { String no = Loans.borrow(s, me(s).getUUID(), 1500); if (no != null) note("loan: " + no); TownData.sells(s, counter(), me(s), Items.EMERALD, 128); TownData.sells(s, counter(), me(s), Items.NETHERITE_SCRAP, 4); });
		page("client.bank.BankScreen", "page", "LOAN");
		wait(120);
		app("bank");
		shotOf("menu_bank_loan");
		close();
		// The market.
		for (int i = 0; i < 3; i++) { page("client.market.MarketApp", "tab", i); app("market"); shotOf("menu_market_" + List.of("goods", "mine", "licences").get(i)); if (i != 1) { row(i == 0 ? 0 : 1); shotOf(i == 0 ? "menu_market_offer" : "menu_market_licence"); } close(); }
		for (int i = 0; i < 3; i++) { int n = i; page("client.market.MarketApp", "tab", 2); app("market"); row(n == 0 ? 0 : n == 1 ? 2 : 13); shotOf("menu_licence_" + n); close(); }
		buying("menu_buy_carrots", Items.GOLDEN_CARROT, 16.5, -2.4, -4);
		buying("menu_buy_pickaxe", Items.DIAMOND_PICKAXE, 20.5, -2.4, -4);
		me(26.5, 0, 2.4, 26.5, 1, 4);
		calm();
		server(s -> { BlockPos at = TownData.stall(k, Items.WHITE_WOOL); s.overworld().getBlockState(at).useWithoutItem(s.overworld(), me(s), new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false)); });
		wait(14);
		shotOf("menu_stall_mine");
		close();
		// Jobs and bounties.
		app("jobs");
		shotOf("menu_jobs");
		row(1);
		shotOf("menu_job");
		close();
		server(s -> me(s).getInventory().add(new ItemStack(Items.SADDLE)));
		app("jobs");
		click("Friends");
		shotOf("menu_orders");
		row(1);
		shotOf("menu_order");
		close();
		app("bounties");
		shotOf("menu_bounties");
		row(0);
		shotOf("menu_bounty");
		close();
		app("bounties");
		if (click("Put money")) { shotOf("menu_bounty_who"); row(5); wait(4); click("$1,000"); shotOf("menu_bounty_much"); }
		close();
		double px = TownPlan.BOARD_X + .5, pz = TownPlan.BOARD_Z + 1;
		me(px, 0, pz + 1.8, px, 3.4, pz);
		calm();
		t.runOnClient(mc -> { try { var f = Class.forName("dev.season.jobs.PosterBlock").getDeclaredField("open"); f.setAccessible(true); @SuppressWarnings("unchecked") var c = (java.util.function.Consumer<BlockPos>) f.get(null); c.accept(k.at(TownPlan.BOARD_X, 0, TownPlan.BOARD_Z).pos(0, 2, 1)); } catch (ReflectiveOperationException e) { note("poster: " + e); } });
		wait(14);
		gui(4);
		shotOf("menu_poster");
		close();
		gui(3);
		}
	private void buying(String name, Item goods, double x, double z, double tz) {
		gui(4);
		me(x, 0, z, x, 1, tz);
		calm();
		BlockPos at = TownData.stall(k, goods);
		t.runOnClient(mc -> { try { var f = Class.forName("dev.season.market.StallBlock").getDeclaredField("open"); f.setAccessible(true); @SuppressWarnings("unchecked") var c = (java.util.function.Consumer<BlockPos>) f.get(null); c.accept(at); } catch (ReflectiveOperationException e) { note("stall: " + e); } });
		wait(14);
		shotOf(name);
		close();
		gui(3);
	}
}
