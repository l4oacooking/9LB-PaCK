package dev.season.test.show;

import dev.groovebox.Groovebox;
import dev.groovebox.block.MusicBlockEntity;
import dev.groovebox.dance.Dances;
import dev.groovebox.dance.Move;
import dev.groovebox.dj.Beats;
import dev.groovebox.dj.Booth;
import dev.groovebox.dj.Deck;
import dev.groovebox.dj.DjBlockEntity;
import dev.groovebox.dj.DjPayloads;
import dev.groovebox.net.Payloads;
import dev.season.api.Money;
import dev.season.concerts.Concerts;
import dev.season.concerts.GateBlockEntity;
import dev.season.concerts.Tours;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Concert tour and contests, for two posters. The rest is in ShowsApps and ShowsContest. */
public class Shows extends Studio {
	static final String[] NAMES = {"Nora", "Milo", "Zed", "Ivy", "Rex", "Luna", "Finn", "Kai"};
	private static final int[] LOOKS = {0, 16, 12, 5, 15, 8, 11, 10};
	final Map<String, Actor> who = new LinkedHashMap<>();
	final Map<Actor, Move> moves = new LinkedHashMap<>();
	private long begun;

	@Override protected void scenes() {
		library();
		ShowsTour tour = new ShowsTour(this);
		scene("tour-truck", tour::truck);
		scene("tour-apps", tour::apps);
		ShowsContest contest = new ShowsContest(this);
		scene("contest-show", contest::show);
		scene("contest-apps", contest::apps);
		// The last one: its towers can be seen from far away.
		scene("festival", this::festival);
	}

	/** The LED wall needs a library that lies inside the jar of Groovebox. In the pack the game finds it, here it has to be told. */
	private static void library() {
		try {
			java.nio.file.Path in = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("groovebox").orElseThrow().findPath("META-INF/jars/jcodec-0.2.5.jar").orElseThrow(), out = java.nio.file.Path.of("jcodec.jar").toAbsolutePath();
			if (!java.nio.file.Files.exists(out)) java.nio.file.Files.copy(in, out);
			net.fabricmc.loader.impl.launch.FabricLauncherBase.getLauncher().addToClassPath(out);
		} catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
	}

	/** All eight, once. */
	void people() { if (who.isEmpty()) for (int i = 0; i < NAMES.length; i++) who.put(NAMES[i], actor(NAMES[i], LOOKS[i])); }
	Actor a(String name) { return who.get(name); }
	static ItemStack dyed(Item what, int color) { ItemStack s = new ItemStack(what); s.set(DataComponents.DYED_COLOR, new DyedItemColor(color)); return s; }
	/** Leather clothes in colours, -1 leaves one out. */
	static void clothes(Actor a, int head, int chest, int legs, int feet) {
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		Item[] items = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
		int[] colors = {head, chest, legs, feet};
		for (int i = 0; i < 4; i++) a.p.setItemSlot(slots[i], colors[i] < 0 ? ItemStack.EMPTY : dyed(items[i], colors[i]));
	}
	void dressed() {
		clothes(a("Nora"), -1, 0xf2b134, 0x2b3a67, 0xffffff);
		clothes(a("Milo"), 0x1d1d21, 0xb14aff, 0x1d1d21, 0xff2a6d);
		clothes(a("Zed"), -1, 0x23b5d3, 0x3b3b46, 0xf0f0f0);
		clothes(a("Ivy"), 0xff6aa8, 0xffffff, 0xff6aa8, 0x1d1d21);
		clothes(a("Rex"), -1, 0xd7263d, 0x1b2a41, 0x5a3a22);
		clothes(a("Luna"), -1, 0xff2a6d, 0x1d1d21, 0xffc400);
		clothes(a("Finn"), 0x3dbb5b, 0xf4f1de, 0x3b5b8c, 0x5a3a22);
		clothes(a("Kai"), -1, 0xff7a1a, 0x24243a, 0x23ff8a);
	}

	// ---- music and dances of Groovebox

	private static final List<BlockPos> BOOTHS = new ArrayList<>();
	/** The camera must not hear the booth: where there is no music the lights count the beat by themselves, but a silent deck close by turns them down. */
	void deaf() { t.runOnClient(mc -> { for (BlockPos p : BOOTHS) if (mc.level.getBlockEntity(p) instanceof MusicBlockEntity be) field(MusicBlockEntity.class, be, "range", -10_000); }); }
	static DjBlockEntity booth(ServerLevel l, BlockPos at) { return (DjBlockEntity) l.getBlockEntity(at); }
	/** The DJ plays: without a song, only the beat, so nothing has to be fetched. */
	static void play(ServerLevel l, BlockPos at, Booth.Lights lights) {
		if (!BOOTHS.contains(at)) BOOTHS.add(at);
		DjBlockEntity be = booth(l, at);
		be.control(null, new Payloads.Control(at, Payloads.Action.RANGE, MusicBlockEntity.MAX_RANGE, ""));
		long now = System.currentTimeMillis();
		Deck d = be.booth().decks[0];
		d.title = "Creeper Bounce"; d.artist = "Milo"; d.beats = new Beats(126, 0, 1); d.length = 470_000; d.base = 0; d.at = now; d.playing = true;
		playedAt = now;
		be.booth().fade(0, 0, now);
		be.act(0, DjPayloads.Do.LIGHTS, lights.ordinal());
	}
	void lights(BlockPos at, Booth.Lights lights) { server(s -> booth(s.overworld(), at).act(0, DjPayloads.Do.LIGHTS, lights.ordinal())); }
	/** Tells the camera again who dances what: it forgets those who are far away. */
	void dance() {
		deaf();
		server(s -> {
			long now = System.currentTimeMillis();
			if (begun == 0) begun = now;
			for (var m : s.overworld().getEntities(EntityType.MANNEQUIN, e -> true)) for (String tag : m.getTags()) if (tag.startsWith("m")) ServerPlayNetworking.send(me(s), new Dances.Dancing(m.getId(), Integer.parseInt(tag.substring(1)), m.getYRot(), begun, now));
			moves.forEach((a, m) -> ServerPlayNetworking.send(me(s), new Dances.Dancing(a.p.getId(), m.ordinal(), a.p.getYRot(), begun, now)));
		});
	}
	void still(Actor a) { moves.remove(a); server(s -> ServerPlayNetworking.send(me(s), new Dances.Dancing(a.p.getId(), Dances.STOP, 0, 0, System.currentTimeMillis()))); }
	/** The back rows stop dancing. */
	void rest() { server(s -> { for (var m : s.overworld().getEntities(EntityType.MANNEQUIN, e -> true)) ServerPlayNetworking.send(me(s), new Dances.Dancing(m.getId(), Dances.STOP, 0, 0, System.currentTimeMillis())); }); }
	void still() { for (Actor a : List.copyOf(moves.keySet())) still(a); }

	/** Several photos one after the other: the lights and the dancers never stand still, so one of them is the best. */
	void burst(String name, int n, int gap) { for (int i = 1; i <= n; i++) { photo(name + "-" + i); if (gap > 0) wait(gap); } }
	/** The camera in the build's own places. */
	void cam(ShowsBuild b, double x, double y, double z, double toX, double toY, double toZ) { camera(null, b.vec(x, y, z), b.vec(toX, toY, toZ)); }

	// ---- the festival

	private ShowsBuild f;
	private BlockPos dj;
	private final List<BlockPos> smoke = new ArrayList<>(), paper = new ArrayList<>(), rockets = new ArrayList<>(), posters = new ArrayList<>();
	private BlockPos gate;

	private void festival() {
		BlockPos land = biome(Biomes.FLOWER_FOREST);
		BlockPos middle = flat(land, 46);
		people();
		server(s -> {
			f = new ShowsBuild(s.overworld(), middle, 1);
			grounds(); stage(); lamps(); entrance();
			f.join();
			crowd();
			play(s.overworld(), dj, Booth.Lights.PARTY);
			for (Actor a : who.values()) a.p.setInvulnerable(true);
			dressed();
		});
		cmd("time set 13050");
		cam(f, 0, 2.7, 22, 0, 18.4, -30);
		fov(60);
		wait(40);
		drawn();
		dance();
		wait(15);
		for (int i = 1; i <= 3; i++) onBeat("fest-big-party-" + i, .3);
		drop("fest-big-dusk");
		cmd("time set 13700");
		drop("fest-big-night");
		// A little nearer and lower, without so much sky.
		cam(f, 0, 2.4, 19.5, 0, 12.4, -30);
		fov(50);
		dance();
		cmd("time set 13250");
		drop("fest-near");
		// From the side, close to those who dance.
		cam(f, -8.6, 2.1, 9, 5, 9, -30);
		fov(50);
		dance();
		drop("fest-side");
		// From the stage, over the shoulder of the DJ.
		cam(f, 1.9, 8.8, -36, -1, 3.2, -10);
		fov(52);
		dance();
		drop("fest-back");
		// The DJ from the front.
		cam(f, 2.7, 7.9, -28.3, -.2, 7.4, -33.4);
		fov(42);
		dance();
		wait(15);
		for (int i = 1; i <= 4; i++) onBeat("fest-dj-" + i, i % 2 == 0 ? .1 : .5);
		// Faces in the first rows.
		cam(f, .6, 3.1, -23.6, 0, 1.4, -13);
		fov(48);
		dance();
		drop("fest-faces");
		cam(f, -17, 25, 36, 2, 9, -26);
		fov(55);
		dance();
		drop("fest-high");
		// The whole festival with much sky.
		cam(f, -15, 15, 40, 2, 22.5, -26);
		fov(62);
		dance();
		cmd("time set 13000");
		drop("fest-hero");
		cam(f, 13, 12, 34, -1, 21, -26);
		fov(62);
		dance();
		cmd("time set 13150");
		drop("fest-hero-right");
		gate();
	}

	private static long playedAt;
	private static final double PERIOD = 60_000 / 126.0;
	/** A photo at a moment of the beat: 0 is the kick and the brightest light, .5 is when those with their hands up are in the air. */
	private void onBeat(String name, double phase) {
		for (int i = 0; i < 200; i++) {
			double beat = (System.currentTimeMillis() - playedAt) / PERIOD, left = (phase - beat % 1 + 1) % 1 * PERIOD;
			// Until the picture is taken two ticks go by.
			if (left > 95 && left < 150) { photo(name); return; }
			wait(1);
		}
		photo(name);
	}

	/** The drop of the DJ, with everything on the stage that smokes, flies and explodes. */
	private void drop(String name) {
		long at = ask(s -> { booth(s.overworld(), dj).act(0, DjPayloads.Do.DROP, 0); return booth(s.overworld(), dj).booth().dropAt; });
		for (int i = 0; i < 400 && System.currentTimeMillis() < at - 1300; i++) wait(1);
		server(s -> fire(s.overworld(), rockets));
		for (int i = 0; i < 100 && System.currentTimeMillis() < at - 550; i++) wait(1);
		server(s -> fire(s.overworld(), rockets));
		for (int i = 0; i < 100 && System.currentTimeMillis() < at - 300; i++) wait(1);
		server(s -> { fire(s.overworld(), smoke); fire(s.overworld(), paper); });
		// The first moment is only white.
		for (int i = 0; i < 100 && System.currentTimeMillis() < at + 260; i++) wait(1);
		for (int i = 1; i <= 4; i++) onBeat(name + "-" + i, i % 2 == 1 ? .3 : .45);
	}
	private static void fire(ServerLevel l, List<BlockPos> all) { for (BlockPos p : all) { BlockState b = l.getBlockState(p); l.blockEvent(p, b.getBlock(), 0, 0); } }

	private void grounds() {
		for (int x = -22; x <= 22; x++) for (int z = -24; z <= 20; z++) f.any(x, -1, z, "grass_block", "grass_block", "coarse_dirt", "dirt_path", "rooted_dirt");
		for (int x = -3; x <= 3; x++) for (int z = 14; z <= 44; z++) f.any(x, -1, z, "dirt_path", "dirt_path", "coarse_dirt", "gravel");
		f.fill(-15, -1, -21, 15, -1, -4, "polished_blackstone");
		f.fill(-14, -1, -20, 14, -1, -5, "groovebox:dance_floor");
		for (int i = 0; i < 14; i++) for (int s = -1; s <= 1; s += 2) f.feature(s * (38 + f.random.nextInt(8)), -40 + i * 6, i % 3 == 0 ? "fancy_oak" : i % 3 == 1 ? "birch" : "oak");
	}

	private void stage() {
		// The floor of the stage, with a band of light along its edge.
		f.fill(-28, 0, -42, 28, 2, -26, "black_concrete");
		f.fill(-28, 3, -42, 28, 3, -26, "polished_blackstone");
		f.fill(-24, 1, -25, 24, 2, -25, "groovebox:led_wall[facing=south]");
		f.fill(-28, 0, -25, 28, 0, -25, "polished_blackstone_bricks");
		f.fill(-28, 3, -25, 28, 3, -25, "polished_blackstone_slab[type=top]");
		// The table of the DJ stands higher.
		f.fill(-6, 4, -36, 6, 5, -31, "black_concrete");
		f.fill(-6, 4, -30, 6, 5, -30, "groovebox:led_wall[facing=south]");
		for (int x = -7; x <= 7; x += 14) { f.set(x, 4, -34, "polished_blackstone_stairs[facing=" + (x < 0 ? "east" : "west") + "]"); }
		f.booth(0, 6, -32);
		dj = f.at(0, 6, -32);
		// The picture behind, and one at each side.
		f.fill(-17, 4, -42, 17, 24, -42, "black_concrete");
		f.fill(-16, 6, -41, 16, 23, -41, "groovebox:led_wall[facing=south]");
		f.both(19, 4, -41, 27, 24, -41, "black_concrete");
		f.both(20, 6, -40, 26, 21, -40, "groovebox:led_wall[facing=south]");
		// Two legs at each side, with tubes of light, and a roof like a bow with a glowing rim.
		for (int z : new int[] {-43, -26}) f.both(29, 0, z, 30, 28, z + 1, "polished_blackstone_bricks");
		for (int y = 0; y <= 27; y++) f.two(29, y, -24, "end_rod[facing=up]");
		for (int x = -33; x <= 33; x++) {
			int h = roof(x), low = Math.min(h, Math.min(roof(x - 1), roof(x + 1)) + (Math.abs(x) == 33 ? 0 : 1));
			f.fill(x, low, -44, x, h, -23, "black_concrete");
			f.fill(x, low, -22, x, h, -22, "pearlescent_froglight");
			f.fill(x, h + 1, -44, x, h + 1, -22, "purple_concrete");
		}
		// Towers of loudspeakers.
		f.both(32, 0, -28, 35, 3, -24, "black_concrete");
		f.both(32, 4, -27, 35, 20, -26, "black_concrete");
		for (int y = 4; y <= 19; y++) if (y % 4 != 3) f.both(32, y, -25, 35, y, -25, "dropper[facing=south]"); else f.both(32, y, -25, 35, y, -25, "polished_blackstone");
		// What smokes and flies.
		for (int x : new int[] {4, 10, 16, 22}) for (int s = -1; s <= 1; s += 2) { f.set(s * x, 4, -27, "groovebox:co2_jet[facing=up]"); smoke.add(f.at(s * x, 4, -27)); }
		for (int s = -1; s <= 1; s += 2) { f.set(s * 19, 4, -28, "groovebox:confetti_cannon[facing=up]"); paper.add(f.at(s * 19, 4, -28)); f.set(s * 13, 4, -28, "groovebox:confetti_cannon[facing=up]"); paper.add(f.at(s * 13, 4, -28)); }
		for (int x : new int[] {5, 14, 23}) for (int s = -1; s <= 1; s += 2) { int up = x == 5 ? 0 : roof(x) + 2, back = x == 5 ? -47 : -40; f.set(s * x, up, back, "groovebox:stage_fireworks[facing=up]"); rockets.add(f.at(s * x, up, back)); }
		for (int s = -1; s <= 1; s += 2) for (int z : new int[] {-10, -8}) { f.set(s * 25 + (s < 0 ? 0 : 2), 17, z, "groovebox:stage_fireworks[facing=up]"); rockets.add(f.at(s * 25 + (s < 0 ? 0 : 2), 17, z)); }
		for (int x : new int[] {8, 18}) f.two(x, 24, -40, "groovebox:stage_laser[facing=south]");
		// A fence keeps the crowd off the stage.
		f.fill(-26, 0, -22, 26, 0, -22, "iron_bars");
		for (int x = -20; x <= 20; x += 10) f.glow(x, 6, -28, 11);
		f.glow(0, 9, -31, 14);
	}
	private static int roof(int x) { return 28 + (int) Math.round(7 * Math.sqrt(Math.max(0, 1 - x * x / 1122.0))); }

	private void lamps() {
		// Rows of moving lights under the roof.
		for (int z : new int[] {-25, -30, -35}) {
			f.fill(-28, 27, z, 28, 27, z, "iron_chain[axis=x]");
			for (int x = -24; x <= 24; x += 4) { f.set(x, 27, z, "polished_blackstone"); f.set(x, 26, z, "groovebox:rave_light[facing=down]"); }
		}
		// Some shine into the sky.
		for (int x = -24; x <= 24; x += 12) f.set(x, roof(x) + 2, -30, "groovebox:rave_light[facing=up]");
		// Towers beside the crowd.
		for (int z : new int[] {-10, 6}) for (int s = -1; s <= 1; s += 2) {
			int x = s * 25;
			for (int y = 0; y <= 15; y++) for (int i = 0; i < 4; i++) f.set(x + i % 2 * 2, y, z + i / 2 * 2, "scaffolding[distance=0]");
			f.fill(x, 16, z, x + 2, 16, z + 2, "dark_oak_planks");
			f.set(x + 1, 17, z + 1, "groovebox:rave_light[facing=up]");
			for (int y : new int[] {9, 13}) { int in = s < 0 ? x + 3 : x - 1; f.set(s < 0 ? x + 2 : x, y, z + 1, "polished_blackstone"); f.set(in, y, z + 1, "groovebox:rave_light[facing=" + (s < 0 ? "east" : "west") + "]"); }
			String[] flags = {"magenta", "cyan", "yellow", "purple"};
			for (int i = 0; i < 2; i++) f.set(x + i * 2, 15, z + 3, flags[(i + (z > 0 ? 2 : 0)) % 4] + "_wall_banner[facing=south]");
		}
		for (int z = -21; z <= 21; z += 6) for (int x = -18; x <= 18; x += 6) f.glow(x, 4, z, 12);
	}

	private static final String[] HATS = {"", "", "", "{id:\"minecraft:leather_helmet\",components:{\"minecraft:dyed_color\":16722541}}", "{id:\"minecraft:leather_helmet\",components:{\"minecraft:dyed_color\":383464}}",
		"{id:\"minecraft:leather_helmet\",components:{\"minecraft:dyed_color\":16761856}}", "{id:\"minecraft:golden_helmet\"}", "{id:\"minecraft:creeper_head\"}", "{id:\"minecraft:carved_pumpkin\"}", "{id:\"minecraft:turtle_helmet\"}", ""};

	private void crowd() {
		Move[] all = {Move.HANDS_UP, Move.HANDS_UP, Move.HANDS_UP, Move.HYPE, Move.HANDS_UP, Move.FRESH, Move.HEADBANG, Move.SHUFFLE};
		int n = 0;
		for (double z = -20.5; z < 15; z += 2) {
			double half = Math.min(20, (22 - z) * .92 + 1), step = z < 0 ? 2.25 : 1.95;
			for (double x = -half; x <= half; x += step) {
				if (f.random.nextInt(9) == 0) continue;
				f.fan(x + f.random.nextDouble() * .7 - .35, 0, z + f.random.nextDouble() * .8 - .4, 180 + f.random.nextInt(24) - 12, f.random.nextInt(18), "m" + all[f.random.nextInt(all.length)].ordinal(), HATS[f.random.nextInt(HATS.length)]);
				n++;
			}
		}
		note("fans " + n);
		Vec3 d = f.vec(0, 6, -33.5);
		a("Milo").at(d.x, d.y, d.z, f.yaw(0));
		moves.put(a("Milo"), Move.HYPE);
		double[][] near = {{-4.3, 16.6}, {-1.9, 17.3}, {.5, 16.5}, {2.7, 17.4}, {5, 16.5}, {-6.6, 16.2}, {7.2, 16.2}};
		int i = 0;
		for (Actor a : who.values()) {
			if (a == a("Milo")) continue;
			Vec3 v = f.vec(near[i][0], 0, near[i][1]);
			a.at(v.x, v.y, v.z, f.yaw(180));
			moves.put(a, i % 3 == 1 ? Move.HYPE : Move.HANDS_UP);
			i++;
		}
	}

	// ---- the way in

	private void entrance() {
		int z = 32;
		for (int x = -36; x <= 36; x++) if (Math.abs(x) > 4) {
			f.set(x, 0, z, "spruce_fence");
			f.set(x, 1, z, "spruce_fence");
			if (x % 6 == 0) { f.set(x, 0, z, "stripped_spruce_log"); f.set(x, 1, z, "stripped_spruce_log"); f.set(x, 2, z, "stripped_spruce_log"); f.set(x, 3, z, "lantern"); }
		}
		// An arch over the gate.
		for (int k = -1; k <= 1; k += 2) {
			f.fill(k * 4, 0, z, k * 4, 5, z, "stripped_dark_oak_log");
			f.fill(k, 0, z, k * 3, 0, z, "birch_fence");
			f.fill(k, 1, z, k * 3, 1, z, k < 0 ? "magenta_carpet" : "cyan_carpet");
			f.set(k * 2, 5, z, "lantern[hanging=true]");
			f.set(k * 4, 4, z + 1, (k < 0 ? "magenta" : "cyan") + "_wall_banner[facing=south]");
			f.set(k * 5, 0, z + 1, "flowering_azalea");
			f.set(k * 6, 0, z + 1, "pink_tulip");
		}
		f.fill(-5, 6, z, 5, 6, z, "dark_oak_planks");
		f.fill(-6, 7, z - 1, 6, 7, z + 1, "dark_oak_slab");
		for (int x = -4; x <= 4; x += 2) f.set(x, 6, z + 1, "ochre_froglight");
		f.set(0, 0, z, "season:ticket_gate[facing=south,half=lower]");
		f.set(0, 1, z, "season:ticket_gate[facing=south,half=upper]");
		gate = f.at(0, 0, z);
		if (f.l.getBlockEntity(gate) instanceof GateBlockEntity g) { g.owner(a("Milo").id()); g.set("Neon Nights", 25, List.of()); } else note("no gate");
		// The wall with the posters, right of the gate.
		f.fill(8, 0, z + 2, 18, 3, z + 2, "stripped_birch_wood");
		for (int x = 8; x <= 18; x += 10) f.fill(x, 0, z + 2, x, 4, z + 2, "stripped_dark_oak_log");
		f.fill(7, 4, z + 2, 19, 4, z + 3, "dark_oak_slab[type=top]");
		for (int x = 9; x <= 17; x += 4) f.set(x, 3, z + 3, "lantern[hanging=true]");
		for (int x = 10; x <= 16; x += 2) {
			f.set(x, 1, z + 3, "season:concert_poster[facing=south,half=lower]");
			f.set(x, 2, z + 3, "season:concert_poster[facing=south,half=upper]");
			posters.add(f.at(x, 1, z + 3));
		}
		f.set(9, 0, z + 3, "barrel[facing=up]");
		f.set(17, 0, z + 3, "potted_flowering_azalea_bush");
		for (int x = -4; x <= 16; x += 4) f.glow(x, 3, z + 6, 14);
		f.glow(0, 3, z - 2, 14);
		f.glow(0, 3, z + 2, 15); f.glow(-2, 2, z + 4, 15); f.glow(2, 2, z + 4, 15);
		for (int x = 10; x <= 16; x += 2) f.glow(x, 3, z + 4, 15);
	}

	private void gate() {
		// Four tours, so that every poster is another one.
		String[] hosts = {"Milo", "Luna", "Rex", "Ivy"}, tours = {"Neon Nights", "Beats and Blocks", "Cave Rave", "Sunset Sessions"}, stops = {"Meadow Stage", "Harbour", "Old Mine", "Cherry Hill"};
		still();
		server(s -> {
			Tours.BOOK.set(s, dev.season.concerts.Tour.Book.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow());
			for (int i = 0; i < 4; i++) {
				Actor a = a(hosts[i]);
				Vec3 v = f.vec(-10 + 3 * i, 0, 22);
				if (i > 0) a.at(v.x, v.y, v.z, f.yaw(180));
			}
			for (Actor a : who.values()) Money.earn(s, a.id(), 900, Money.Source.BANK, "Sold to the bank");
		});
		wait(8);
		server(s -> {
			long[] in = {9_000, 26_000, 50_000, 77_000}, price = {25, 40, 15, 60};
			for (int i = 0; i < 4; i++) {
				String no = Tours.name(s, a(hosts[i]).p, tours[i], i);
				if (no == null) no = Tours.here(s, a(hosts[i]).p);
				if (no == null) no = Tours.announce(s, a(hosts[i]).p, stops[i], in[i], 30 * 1200, price[i]);
				if (no != null) note("tour " + tours[i] + ": " + no);
				int id = Tours.BOOK.get(s).tourOf(a(hosts[i]).id()).map(x -> x.id()).orElse(0);
				if (i < posters.size() && s.overworld().getBlockEntity(posters.get(i)) instanceof dev.season.concerts.PosterBlockEntity p) tour(p, id);
			}
			// The ones at the gate: one goes in, two wait, one reads.
			put(a("Nora"), 0, 35.4, 180, Items.AIR);
			put(a("Zed"), .4, 37.6, 180, Items.AIR);
			put(a("Finn"), -1.2, 39, 170, Items.AIR);
			put(a("Kai"), 12.6, 37.4, 190, Items.AIR);
			int stop = Tours.BOOK.get(s).tourOf(a("Milo").id()).orElseThrow().stops().getFirst().id();
			for (String n : new String[] {"Nora", "Zed"}) {
				String no = Tours.buy(s, a(n).p, stop, 25, 0);
				if (no != null) note(n + " buys: " + no);
				ticket(a(n));
			}
			a("Finn").holds(Items.GOLD_INGOT);
			Vec3 look = f.vec(12, 2, 35);
			a("Kai").look(look.x, look.y, look.z);
			String no = ((GateBlockEntity) s.overworld().getBlockEntity(gate)).pay(a("Nora").p, 25);
			note("pays " + no);
		});
		cmd("time set 12500");
		cam(f, -2.3, 2.2, 36.8, .5, 1.5, 31.6);
		fov(56);
		wait(10);
		drawn();
		dance();
		photo("gate-wait");
		server(s -> { Vec3 to = f.vec(0, 0, 29); a("Nora").walk(to.x, to.z); });
		for (int i = 1; i <= 9; i++) { photo("gate-" + i); wait(1); }
		// The same from inside: the one with the ticket comes towards us.
		server(s -> {
			put(a("Nora"), 0, 34.6, 180, Items.AIR); put(a("Zed"), -.9, 36.3, 175, Items.AIR); put(a("Finn"), 1.3, 37.2, 185, Items.AIR);
			note("pays again " + ((GateBlockEntity) s.overworld().getBlockEntity(gate)).pay(a("Nora").p, 25));
		});
		cam(f, 1.5, 1.9, 28.7, -.15, 1.25, 33);
		fov(55);
		wait(10);
		photo("gate-in-0");
		server(s -> { Vec3 to = f.vec(0, 0, 29.6); a("Nora").walk(to.x, to.z); });
		for (int i = 1; i <= 8; i++) { photo("gate-in-" + i); wait(1); }
		// Through the arch to the stage: one is on the way in, two come behind.
		cam(f, .9, 2.3, 40.4, -.1, 4.6, 20);
		fov(50);
		server(s -> { put(a("Nora"), 0, 33.6, 180, Items.AIR); put(a("Zed"), -1.6, 35.8, 165, Items.AIR); put(a("Finn"), 2.6, 36.8, 180, Items.AIR); });
		wait(12);
		dance();
		drop("gate-stage");
		cmd("time set 12100");
		cam(f, 13, 2.1, 39.9, 13, 1.95, 35);
		fov(52);
		server(s -> { put(a("Finn"), 16.9, 36.7, 170, Items.AIR); put(a("Kai"), 9.1, 36.7, 200, Items.AIR); Vec3 k = f.vec(10, 2.1, 35), n = f.vec(16, 2.2, 35); a("Finn").look(n.x, n.y, n.z); a("Kai").look(k.x, k.y, k.z); });
		wait(12);
		photo("poster-front");
		cam(f, 9.4, 2, 38.8, 13, 1.9, 34.9);
		server(s -> { put(a("Finn"), 15, 36.7, 180, Items.AIR); put(a("Kai"), 12.4, 36.9, 190, Items.AIR); Vec3 k = f.vec(12, 2.1, 35), n = f.vec(14, 2.2, 35); a("Finn").look(n.x, n.y, n.z); a("Kai").look(k.x, k.y, k.z); });
		wait(10);
		photo("poster-wall");
		cam(f, 12.2, 2, 37.2, 12, 1.95, 35);
		server(s -> { put(a("Finn"), 24, 40, 180, Items.AIR); put(a("Kai"), 24, 38, 180, Items.AIR); });
		wait(10);
		photo("poster-close");
	}
	/** Takes the ticket out of the bag into the hand. */
	static void ticket(Actor a) {
		var bag = a.p.getInventory();
		for (int i = 0; i < bag.getContainerSize(); i++) if (bag.getItem(i).is(Concerts.TICKET)) { ItemStack k = bag.getItem(i).copy(); bag.setItem(i, ItemStack.EMPTY); a.holds(k); return; }
		note("no ticket in the bag");
	}
	private void put(Actor a, double x, double z, float yaw, Item hand) { Vec3 v = f.vec(x, 0, z); a.at(v.x, v.y, v.z, f.yaw(yaw)); if (hand != Items.AIR) a.holds(hand); }
	/** What a click on the poster does. */
	private static void tour(dev.season.concerts.PosterBlockEntity p, int id) {
		try { var m = p.getClass().getDeclaredMethod("tour", int.class); m.setAccessible(true); m.invoke(p, id); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	static BlockEntity be(MinecraftServer s, BlockPos at) { return s.overworld().getBlockEntity(at); }

	// ---- for the other scenes

	/** The first of these kinds of land that is not too far away. */
	@SafeVarargs final BlockPos land(net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>... all) {
		for (var b : all) { BlockPos p = biome(b); if (p != null) { note(b.identifier() + " at " + p.toShortString()); return p; } }
		throw new AssertionError("no such land");
	}
	/** Like camera, but the one at the PC stays somebody who can use things: in creative mode, flying or on the ground. */
	void stand(Vec3 from, Vec3 to, boolean flying) {
		server(s -> {
			var p = me(s);
			if (p.gameMode() != net.minecraft.world.level.GameType.CREATIVE) p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
			p.setInvulnerable(true);
			p.teleportTo(s.overworld(), from.x, from.y - (flying ? p.getEyeHeight() : 0), from.z, java.util.Set.of(), 0, 0, false);
		});
		wait(3);
		t.runOnClient(mc -> { mc.player.getAbilities().flying = flying; mc.player.setDeltaMovement(Vec3.ZERO); mc.player.onUpdateAbilities(); });
		wait(3);
		look(to);
		wait(2);
	}
	/** No messages of the phone at the top edge of the picture. */
	void hush() {
		t.runOnClient(mc -> {
			try {
				Class<?> c = Class.forName("dev.season.client.phone.Banners");
				var f = c.getDeclaredField("WAITING"); f.setAccessible(true); ((java.util.Collection<?>) f.get(null)).clear();
				field(c, null, "now", null);
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
	}
	/** A menu that only its own package can make. */
	static net.minecraft.client.gui.screens.Screen screen(String name, Object... with) {
		try {
			for (var c : Class.forName("dev.season.client." + name).getDeclaredConstructors()) if (c.getParameterCount() == with.length) {
				c.setAccessible(true);
				try { return (net.minecraft.client.gui.screens.Screen) c.newInstance(with); } catch (IllegalArgumentException another) { }
			}
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(name, e); }
		throw new IllegalStateException("no such menu " + name);
	}
	static void field(Class<?> c, Object of, String name, Object value) {
		try { var f = c.getDeclaredField(name); f.setAccessible(true); f.set(of, value); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
}
