package dev.season.races;

import dev.season.api.Players;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Everybody gets a plot, the same theme and ten minutes with all blocks there are. Then all look at every plot together and give stars. */
final class BuildBattle implements Game {
	BuildBattle() {
		UseItemCallback.EVENT.register((player, level, hand) -> denied(player, hand));
		// The arena asks a round only about the main hand, and the other one can hold TNT as well.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> denied(player, hand));
	}
	private static InteractionResult denied(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p) || Play.now == null || !Play.now.denies(p, p.getItemInHand(hand))) return InteractionResult.PASS;
		// Their own game has already shown it as done.
		p.containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}

	@Override public String id() { return "races_build"; }
	@Override public String title() { return "Build battle"; }
	@Override public String rules() { return "Everybody builds the same theme on their own plot, with all blocks and ten minutes. Then you look at every plot and give 1 to 5 stars. The best average wins."; }
	@Override public ItemStack icon() { return new ItemStack(Races.BUILD); }
	@Override public Field field() { return Field.VOID; }
	@Override public Items items() { return Items.EQUAL; }
	/** With two, each plot would get its stars only from the one rival, and whoever gives fewer would win. */
	@Override public int minPlayers() { return 3; }
	/** Ten to build, the rest to look at everything; {@link Play} fits the time per plot to the number of players. */
	@Override public int minutes() { return 15; }
	@Override public int radius(int players) { return new Plots(players).radius(); }
	@Override public Round start(Match match) { return Play.now = new Play(match); }
	static void forget() { Play.now = null; }

	/** One of the vote items was used, wherever that was. */
	static void pressed(ServerPlayer p, int stars) { if (Play.now != null) Play.now.pressed(p, stars); }

	private enum Phase { WAIT, BUILD, HANDS_OFF, LOOK, RESULT }

	private static final class Play implements Round {
		/** The one that goes on, there is never more than one. */
		static Play now;
		private static final int BUILD = 10 * 60 * 20, HANDS_OFF = 4 * 20, RESULT = 9 * 20, SHORTEST = 9 * 20;
		/** So many animals and armour stands on one plot; more would make it slow for everybody. */
		private static final int CREATURES = 30;
		private record Job(BlockPos pos, BlockState state) {}

		private final Match m;
		private final String theme;
		private final Plots plots;
		/** Who has which plot, by number; null once somebody has left. */
		private final List<UUID> owners = new ArrayList<>();
		private final Deque<Job> jobs = new ArrayDeque<>();
		private final Stars stars = new Stars();
		private final Set<UUID> finished = new HashSet<>();
		/** When somebody has last pressed the flag: one click can arrive twice, for the block behind it and for the flag itself. */
		private final Map<UUID, Integer> flagged = new HashMap<>();
		private Phase phase = Phase.WAIT;
		/** When this phase began, and which plot everybody looks at. */
		private int since, shown = -1;
		private List<UUID> order = List.of();

		Play(Match m) {
			this.m = m;
			theme = Themes.ALL.get(m.random().nextInt(Themes.ALL.size()));
			plots = new Plots(Math.max(1, m.alive().size()));
			for (int n = 0; n < plots.count(); n++) plan(n);
		}

		private BlockPos middle(int n) { return m.center().offset(plots.x(n), 0, plots.z(n)); }
		private void job(BlockPos pos, Block b) { jobs.add(new Job(pos, b.defaultBlockState())); }

		/** A lawn on earth and stone with a frame of dark wood, inside a glass bell nobody can see. */
		private void plan(int n) {
			BlockPos c = middle(n);
			int h = Plots.HALF;
			for (int x = -h - 1; x <= h + 1; x++) for (int z = -h - 1; z <= h + 1; z++) {
				boolean edge = Math.abs(x) > h || Math.abs(z) > h;
				for (int y = -Plots.DEEP; y <= 0; y++) job(c.offset(x, y, z), edge ? y == 0 ? (x + z & 7) == 0 ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.DARK_OAK_PLANKS : Blocks.DEEPSLATE_BRICKS : y == -Plots.DEEP ? Blocks.BEDROCK : y == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
			}
			for (int x : new int[] { -h - 1, h + 1 }) for (int z : new int[] { -h - 1, h + 1 }) { job(c.offset(x, 1, z), Blocks.DARK_OAK_FENCE); jobs.add(new Job(c.offset(x, 2, z), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false))); }
			bell(n, Blocks.BARRIER);
		}

		/** The walls and the lid of a plot. Taken away before the others come to look. */
		private void bell(int n, Block of) {
			BlockPos c = middle(n);
			int h = Plots.HALF + 1;
			for (int y = 1; y <= Plots.HIGH; y++) for (int i = -h; i <= h; i++) for (int[] at : new int[][] { { i, -h }, { i, h }, { -h, i }, { h, i } }) if (y > 2 || Math.abs(at[0]) != h || Math.abs(at[1]) != h) job(c.offset(at[0], y, at[1]), of);
			for (int x = -h; x <= h; x++) for (int z = -h; z <= h; z++) job(c.offset(x, Plots.HIGH + 1, z), of);
		}

		private void work(int most) { for (int i = 0; i < most && !jobs.isEmpty(); i++) { Job j = jobs.poll(); m.level().setBlock(j.pos, j.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS); } }

		@Override public boolean prepare() { work(1500); return jobs.isEmpty(); }

		// ---- building ----

		private int plot(ServerPlayer p) { return owners.indexOf(p.getUUID()); }
		private List<UUID> builders() { return owners.stream().filter(java.util.Objects::nonNull).toList(); }

		@Override public void enter(ServerPlayer p) {
			owners.add(p.getUUID());
			if (plot(p) < plots.count()) m.place(p, middle(plot(p)).above().getBottomCenter().add(0, 0, 6), 180);
		}

		@Override public void begin() {
			go(Phase.BUILD);
			for (ServerPlayer p : m.alive()) {
				p.setGameMode(GameType.CREATIVE);
				p.getInventory().setItem(8, new ItemStack(Races.DONE));
			}
			m.title(null, theme, "Ten minutes. Open your inventory for all blocks");
			sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1);
		}

		private void go(Phase p) { phase = p; since = m.time(); }
		private void sound(net.minecraft.sounds.SoundEvent s, float pitch) { for (ServerPlayer p : m.everyone()) p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, .8f, pitch); }

		@Override public void tick() {
			int t = m.time() - since;
			switch (phase) {
				case WAIT, RESULT -> { if (phase == Phase.RESULT) party(t); }
				case BUILD -> build(t);
				case HANDS_OFF -> { work(1200); if (t >= HANDS_OFF) { go(Phase.LOOK); next(); } }
				case LOOK -> look(t);
			}
			if (m.time() % 10 == 0) board();
		}

		private void build(int t) {
			int left = BUILD - t;
			if (left == 5 * 60 * 20 || left == 60 * 20) { m.title(null, "", left == 60 * 20 ? "One minute left" : "Half of the time is over"); sound(SoundEvents.NOTE_BLOCK_BELL.value(), .8f); }
			if (left > 0 && left <= 100 && left % 20 == 0) { m.title(null, "", "" + left / 20); sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1); }
			// Whoever has got out of their plot anyway comes back into it.
			if (t % 10 == 0) for (ServerPlayer p : m.alive()) {
				int n = plot(p);
				if (n < 0 || n >= plots.count()) continue;
				Vec3 at = p.position().subtract(Vec3.atLowerCornerOf(m.center()));
				if (!plots.near(n, at.x, at.z, .2) || at.y < -Plots.DEEP || at.y > Plots.HIGH + 1) m.place(p, middle(n).above().getBottomCenter(), p.getYRot());
			}
			boolean all = !m.alive().isEmpty() && m.alive().stream().allMatch(p -> finished.contains(p.getUUID()));
			if (left > 0 && !all) return;
			go(Phase.HANDS_OFF);
			for (ServerPlayer p : m.alive()) {
				p.closeContainer();
				p.stopRiding();
				p.setGameMode(GameType.ADVENTURE);
				m.clearItems(p);
				fly(p);
			}
			m.title(null, "Hands off", "Now you look at every plot together");
			sound(SoundEvents.PLAYER_LEVELUP, .8f);
			order = new ArrayList<>(builders());
			// Another order than the one of the plots, so nobody knows whose it is.
			for (int i = order.size() - 1; i > 0; i--) java.util.Collections.swap(order, i, m.random().nextInt(i + 1));
			for (UUID who : order) bell(owners.indexOf(who), Blocks.AIR);
		}

		/** Looking from all sides, without being able to touch anything. */
		private static void fly(ServerPlayer p) {
			p.getAbilities().mayfly = true;
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
		}

		// ---- looking ----

		/** How long everybody looks at one plot: shorter with many players. */
		private int each() { return Math.min(22 * 20, (minutesLeft() - RESULT - 100) / Math.max(1, order.size())); }
		private int minutesLeft() { return 15 * 60 * 20 - BUILD - HANDS_OFF; }

		private void next() {
			do shown++; while (shown < order.size() && !owners.contains(order.get(shown)));
			since = m.time();
			if (shown >= order.size()) { result(); return; }
			UUID who = order.get(shown);
			BlockPos c = middle(owners.indexOf(who));
			List<ServerPlayer> all = m.alive();
			for (int i = 0; i < all.size(); i++) {
				ServerPlayer p = all.get(i);
				double a = 2 * Math.PI * (i + .5) / all.size();
				m.place(p, c.getBottomCenter().add(Math.sin(a) * (Plots.HALF + 4), 7, -Math.cos(a) * (Plots.HALF + 4)), (float) Math.toDegrees(a));
				fly(p);
				m.clearItems(p);
				boolean mine = p.getUUID().equals(who);
				if (!mine) for (VoteItem v : Races.VOTES) p.getInventory().setItem(v.stars - 1, new ItemStack(v));
				p.getInventory().setSelectedSlot(2);
				p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(2));
				m.title(p, "Plot " + (shown + 1) + " of " + order.size(), mine ? "This one is yours. Look at their faces" : "Right-click with the stars you give");
			}
			sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
		}

		private void look(int t) {
			if (shown >= order.size()) return;
			UUID who = order.get(shown);
			int n = owners.indexOf(who);
			boolean everybody = m.alive().stream().allMatch(p -> p.getUUID().equals(who) || stars.given(p.getUUID(), who) != null);
			if (n < 0 || t >= each() || everybody && t >= Math.min(SHORTEST, each())) { next(); return; }
			if (t % 10 == 0) for (ServerPlayer p : m.alive()) {
				Vec3 at = p.position().subtract(Vec3.atLowerCornerOf(m.center()));
				if (!plots.near(n, at.x, at.z, 12) || at.y < -14 || at.y > Plots.HIGH + 20) { m.place(p, middle(n).getBottomCenter().add(0, 7, -Plots.HALF - 4), 0); fly(p); }
			}
		}

		void pressed(ServerPlayer p, int n) {
			if (p.level() != m.level() || !m.alive().contains(p)) return;
			if (n == 0) {
				if (phase != Phase.BUILD) return;
				Integer last = flagged.put(p.getUUID(), m.time());
				if (last != null && m.time() - last < 4) return;
				if (!finished.remove(p.getUUID())) finished.add(p.getUUID());
				boolean done = finished.contains(p.getUUID());
				m.title(p, "", done ? "You are finished. Click again if you are not" : "You go on building");
				if (done) for (ServerPlayer o : m.alive()) if (o != p) m.title(o, "", Players.name(m.server(), p.getUUID()) + " is finished");
				return;
			}
			if (phase != Phase.LOOK || shown >= order.size() || !stars.vote(p.getUUID(), order.get(shown), n)) return;
			m.title(p, "\u2605".repeat(n) + "\u2606".repeat(5 - n), "You can still change it");
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundEntityPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EXPERIENCE_ORB_PICKUP), SoundSource.PLAYERS, p, .6f, .7f + n * .15f, 0));
		}

		// ---- the end ----

		private void result() {
			go(Phase.RESULT);
			List<UUID> best = stars.winners(builders());
			if (best.isEmpty()) { m.nobodyWins("Nobody has given any stars."); return; }
			for (ServerPlayer p : m.alive()) m.clearItems(p);
			int n = owners.indexOf(best.getFirst());
			List<ServerPlayer> all = m.alive();
			for (int i = 0; i < all.size(); i++) {
				double a = 2 * Math.PI * i / all.size();
				m.place(all.get(i), middle(n).getBottomCenter().add(Math.sin(a) * (Plots.HALF + 4), 8, -Math.cos(a) * (Plots.HALF + 4)), (float) Math.toDegrees(a));
				fly(all.get(i));
			}
			m.title(null, String.join(" and ", best.stream().map(w -> Players.name(m.server(), w)).toList()), Stars.text(stars.average(best.getFirst())) + " stars for the best plot");
			sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
		}

		private void party(int t) {
			List<UUID> best = stars.winners(builders());
			if (t >= RESULT) { if (best.isEmpty()) m.nobodyWins("Everybody who built the best plot has left."); else m.win(best); return; }
			if (t % 12 == 0) for (UUID who : best) {
				BlockPos c = middle(owners.indexOf(who));
				double x = c.getX() + (m.random().nextDouble() * 2 - 1) * Plots.HALF, z = c.getZ() + (m.random().nextDouble() * 2 - 1) * Plots.HALF;
				m.level().sendParticles(ParticleTypes.FIREWORK, x, c.getY() + 14 + m.random().nextInt(8), z, 50, .2, .2, .2, .22);
				m.level().playSound(null, c, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 2, .8f + m.random().nextFloat() * .4f);
			}
		}

		@Override public void timeUp() { List<UUID> best = stars.winners(builders()); if (best.isEmpty()) m.nobodyWins("Nobody has given any stars."); else m.win(best); }

		// ---- rules ----

		private boolean mine(ServerPlayer p, BlockPos pos) {
			BlockPos at = pos.subtract(m.center());
			return phase == Phase.BUILD && plot(p) >= 0 && plot(p) < plots.count() && plots.inside(plot(p), at.getX(), at.getY(), at.getZ());
		}
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState state) { return mine(p, pos); }
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return mine(p, pos); }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer v) { return false; }

		/**
		 * Things that would destroy a plot, or that have nothing to do with building. Whoever wants a dragon has to build one.
		 * In creative mode everybody can bring prepared things: the text in a book or in an egg can ask the server where others are and what they own. A dispenser would use such an egg by itself.
		 */
		private boolean denies(ServerPlayer p, ItemStack s) {
			if (p.level() != m.level() || !m.alive().contains(p) || phase == Phase.WAIT) return false;
			Item i = s.getItem();
			boolean creature = i instanceof SpawnEggItem || s.is(net.minecraft.world.item.Items.ARMOR_STAND);
			boolean bad = s.is(net.minecraft.world.item.Items.TNT) || s.is(net.minecraft.world.item.Items.TNT_MINECART) || s.is(net.minecraft.world.item.Items.END_CRYSTAL) || s.is(net.minecraft.world.item.Items.WITHER_SKELETON_SKULL) || s.is(net.minecraft.world.item.Items.ENDER_PEARL)
				|| s.is(net.minecraft.world.item.Items.WIND_CHARGE) || s.is(net.minecraft.world.item.Items.CHORUS_FRUIT) || s.is(net.minecraft.world.item.Items.RESPAWN_ANCHOR) || s.is(net.minecraft.world.item.Items.FIREWORK_ROCKET)
				|| s.is(net.minecraft.world.item.Items.DISPENSER) || s.has(DataComponents.WRITTEN_BOOK_CONTENT)
				|| i instanceof SpawnEggItem e && (e.getType(s) == null || !e.getType(s).getCategory().isFriendly() || !Objects.equals(s.get(DataComponents.ENTITY_DATA), i.components().get(DataComponents.ENTITY_DATA)));
			if (bad) { m.title(p, "", "Not in a build battle"); return true; }
			if (creature && phase == Phase.BUILD && plot(p) >= 0) {
				BlockPos c = middle(plot(p));
				if (m.level().getEntitiesOfClass(LivingEntity.class, new AABB(c).inflate(Plots.HALF + 1, Plots.HIGH + 2, Plots.HALF + 1), e -> !(e instanceof Player)).size() >= CREATURES) { m.title(p, "", "There are enough creatures here"); return true; }
			}
			return false;
		}

		@Override public boolean use(ServerPlayer p, BlockPos pos) {
			// The flag and the stars also work while one points at a door or a chest.
			if (p.getMainHandItem().getItem() instanceof VoteItem v) { pressed(p, v.stars); return true; }
			return phase != Phase.BUILD;
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			int n = phase == Phase.LOOK && shown < order.size() ? owners.indexOf(order.get(shown)) : plot(p);
			if (n >= 0 && n < plots.count()) m.place(p, middle(n).above().getBottomCenter().add(0, phase == Phase.BUILD ? 0 : 6, phase == Phase.BUILD ? 0 : -Plots.HALF - 4), 0);
			if (phase != Phase.BUILD) fly(p);
		}

		@Override public void left(ServerPlayer p) {
			int n = plot(p);
			if (n >= 0) owners.set(n, null);
			finished.remove(p.getUUID());
			// One alone has nobody to compare with.
			if (phase != Phase.WAIT && phase != Phase.RESULT && builders().size() == 1) m.win(builders());
		}

		private void board() {
			int t = m.time() - since;
			List<String> lines = new ArrayList<>(List.of("Theme: " + theme));
			switch (phase) {
				case BUILD -> { int s = Math.max(0, BUILD - t + 19) / 20; lines.add("Building: " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60); lines.add("Finished: " + finished.size() + " of " + m.alive().size()); }
				case LOOK -> { if (shown < order.size()) { lines.add("Plot: " + (shown + 1) + " of " + order.size()); lines.add("Votes: " + stars.count(order.get(shown)) + " of " + (m.alive().size() - 1)); lines.add("Next: " + Mth.ceil((each() - t) / 20f) + " s"); } }
				case RESULT -> { for (UUID who : stars.order(builders()).stream().limit(7).toList()) lines.add(Players.name(m.server(), who) + ": " + Stars.text(stars.average(who))); }
				default -> {}
			}
			m.board(lines);
		}
	}
}
