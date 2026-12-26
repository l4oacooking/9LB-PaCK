package dev.season.games;

import com.mojang.serialization.Codec;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Store;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.Colosseum.Spot;
import dev.season.games.Waves.Kind;
import dev.season.games.Waves.Loot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Everybody together against ten waves in a round arena. Whoever falls watches from the seats until the wave is beaten. */
public final class MonsterWaves implements Game {
	public static final int MINUTES = 21;
	/** Between the sand and the border: wall, seats and flags. */
	private static final int AROUND = 14;
	private static final Store<Map<UUID, Bonus>> PAID = new Store<>("games_wave_bonus", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Bonus.CODEC), Map::of);

	@Override public String id() { return "monster_waves"; }
	@Override public String title() { return "Monster waves"; }
	@Override public String rules() { return "All of you together against ten waves, each one harder. In between the chest in the middle fills up. Whoever falls is back after the wave, as long as one of you stands. The bank pays more for every wave you beat."; }
	@Override public ItemStack icon() { return new ItemStack(Games.WAVES); }
	@Override public Field field() { return Field.VOID; }
	@Override public Items items() { return Items.CHOICE; }
	@Override public int minPlayers() { return 1; }
	@Override public int minutes() { return MINUTES; }
	@Override public int radius(int players) { return Colosseum.radius(players) + AROUND; }
	@Override public Round start(Match match) { return new Run(match); }

	/** Pays the bonus for these waves, but never the same waves twice within two days. Returns what this player's work brought now. */
	static long pay(MinecraftServer server, UUID player, int survived) {
		Bonus old = PAID.get(server).get(player);
		long now = Clock.now(server), worth = Waves.bonus(survived), due = Bonus.due(old, worth, now);
		if (due <= 0) return 0;
		Map<UUID, Bonus> all = new HashMap<>(PAID.get(server));
		all.put(player, Bonus.after(old, worth, now));
		PAID.set(server, Map.copyOf(all));
		Money.earn(server, player, due, Money.Source.PRIZE, "Monster waves: " + survived + " of " + Waves.last());
		return due;
	}

	public final class Run extends Play {
		/** Ticks between two monsters, and how long the last ones have to come out by themselves. */
		private static final int SPACING = 8, COME_OUT = 10 * 20;
		/** With their own things somebody could have wings, and wait up there until the wave is over. High enough for a jump with a wind charge. */
		private static final int SKY = 14;
		private final Colosseum plan;
		private final Mason mason;
		private final BlockPos base;
		private final Siege siege = new Siege();
		private final ArrayDeque<Kind> coming = new ArrayDeque<>();
		private final List<Mob> monsters = new ArrayList<>();
		/** Who fell in this wave, and their seat. */
		private final Map<UUID, Vec3> seats = new LinkedHashMap<>();
		private boolean open, mending, begun;
		private int came, lastCame, entered;

		Run(Match match) {
			super(match);
			base = match.center();
			plan = new Colosseum(Math.clamp(match.radius() - AROUND, 12, 25));
			mason = new Mason(match.level(), base, plan);
		}

		public Siege siege() { return siege; }
		public List<Mob> monsters() { return monsters; }
		public boolean sits(ServerPlayer p) { return seats.containsKey(p.getUUID()); }
		public BlockPos chest() { return base.above(); }

		private Vec3 spot(double angle, double out, int y) { return Vec3.atBottomCenterOf(base).add(Math.cos(angle) * out, y, Math.sin(angle) * out); }
		private Vec3 spot(Spot s) { return Vec3.atBottomCenterOf(mason.at(s)); }

		@Override public boolean prepare() {
			if (!mason.build()) return false;
			chestThere();
			return true;
		}

		/** Around the middle, backs together, each looking at the wall. */
		private void start(ServerPlayer p, int n, int of) {
			double a = (n + .5) * 2 * Math.PI / Math.max(1, of);
			Vec3 at = spot(a, Colosseum.START, 1);
			match.place(p, at, Cues.yaw(Vec3.atBottomCenterOf(base), at));
		}

		@Override public void enter(ServerPlayer p) { start(p, entered++, 8); }

		@Override public void begin() {
			if (tooFew(1)) return;
			if (match.level().getDifficulty() == Difficulty.PEACEFUL) { finish(List.of(), "The world is set to peaceful, so no monster comes."); return; }
			begun = true;
			opened();
			int n = 0;
			List<ServerPlayer> all = List.copyOf(match.alive());
			for (ServerPlayer p : all) {
				start(p, n++, all.size());
				if (match.ownItems()) continue;
				match.clearItems(p);
				Kits.waves(match, p);
			}
			fill(0);
			match.title(null, "Ten waves", "Stay together. The chest is in the middle.");
		}

		@Override void step() {
			if (over() || !begun) return;
			int time = match.time();
			// Somebody has just switched the monsters off. They are gone at once, and that is no wave beaten.
			if (match.level().getDifficulty() == Difficulty.PEACEFUL) { payAll(); finish(List.of(), "The world was set to peaceful, so the monsters are gone."); return; }
			monsters.removeIf(m -> m.isRemoved() || !m.isAlive());
			switch (siege.tick(time, monsters.size() + coming.size())) {
				case WAVE -> wave();
				case REST -> rest();
				case WON -> { won(); return; }
				default -> {}
			}
			if (mending && mason.build()) { mending = false; chestThere(); }
			if (!coming.isEmpty() && time % SPACING == 0) enterOne(time);
			if (open && coming.isEmpty() && time - lastCame > 40 && time % 10 == 0 && (time - lastCame > COME_OUT || monsters.stream().noneMatch(this::outside))) { bringIn(); gates(false); }
			if (!open && time % 40 == 0) bringIn();
			if (time % 20 == 0) { chase(); board(time); }
			if (time % 5 == 0) for (ServerPlayer p : List.copyOf(match.alive())) keep(p, time);
			if (siege.resting()) {
				int next = siege.next(time);
				if (next <= 100 && next > 0 && next % 20 == 0) everyone(p -> Cues.sound(p, SoundEvents.NOTE_BLOCK_HAT, 1, 1));
				if (time % 8 == 0) match.level().sendParticles(ParticleTypes.WAX_ON, base.getX() + .5, base.getY() + 2.1, base.getZ() + .5, 2, .35, .3, .35, .2);
			}
		}

		private void wave() {
			int w = siege.wave();
			// Those who fell in a wave that nobody ended are not back yet, but they have to be counted.
			coming.addAll(Waves.monsters(w, Math.max(1, match.alive().size()), match.ownItems()));
			gates(true);
			match.title(null, "Wave " + w, Waves.name(w));
			everyone(p -> { Cues.sound(p, SoundEvents.RAID_HORN, 24, w == Waves.last() ? .8f : 1); if (w == Waves.last()) Cues.sound(p, SoundEvents.RAVAGER_ROAR, 1, .9f); });
		}

		private void gates(boolean open) {
			if (this.open == open) return;
			this.open = open;
			mason.gates(open);
			for (int side = 0; side < 4; side++) {
				BlockPos at = mason.at(plan.front(side));
				match.level().playSound(null, at, open ? SoundEvents.CHAIN_BREAK : SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.4f, .6f);
				match.level().playSound(null, at, open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.4f, .6f);
			}
		}

		/** The next one comes, always from another gate. */
		private void enterOne(int time) {
			int side = came % 4;
			Vec3 at = spot(plan.spawn(side, came / 4));
			came++;
			lastCame = time;
			Mob m = Horde.spawn(match.level(), coming.poll(), at, Cues.yaw(at, Vec3.atBottomCenterOf(base)));
			if (m != null) monsters.add(m);
		}

		private boolean outside(Entity e) { return e.getY() < base.getY() - 4 || plan.outside(e.getX() - base.getX() - .5, e.getZ() - base.getZ() - .5); }

		/** Whoever is stuck behind a gate, has climbed the seats or was blown out is put in front of the nearest gate. */
		private void bringIn() {
			for (Mob m : monsters) if (outside(m)) {
				Vec3 to = java.util.stream.IntStream.range(0, 4).mapToObj(side -> spot(plan.inside(side))).min(Comparator.comparingDouble(v -> v.distanceToSqr(m.position()))).orElseThrow();
				m.snapTo(to.x, to.y, to.z, m.getYRot(), 0);
				m.setDeltaMovement(Vec3.ZERO);
				m.getNavigation().stop();
			}
		}

		private ServerPlayer nearest(Entity from) { return match.alive().stream().filter(p -> !sits(p)).min(Comparator.comparingDouble(from::distanceToSqr)).orElse(null); }

		/** Nobody loses interest, not even spiders in the light, and those on the seats are left alone. */
		private void chase() {
			for (Mob m : monsters) if (!(m.getTarget() instanceof ServerPlayer p) || sits(p) || !match.alive().contains(p)) m.setTarget(nearest(m));
			boolean few = coming.isEmpty() && !monsters.isEmpty() && monsters.size() <= 3;
			if (few) monsters.forEach(m -> m.setGlowingTag(true));
			for (ServerPlayer p : List.copyOf(match.alive())) {
				Mob near = few ? monsters.stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null) : null;
				match.point(p, near == null ? null : near.position(), near == null ? "" : near.getName().getString());
			}
		}

		/** Players stay on the sand, and those who fell on their seat. */
		private void keep(ServerPlayer p, int time) {
			Vec3 seat = seats.get(p.getUUID());
			if (seat != null) {
				// Short, so that it is gone by itself whatever happens.
				p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 4, false, false, true));
				p.clearFire();
				if (Cues.flat(p.position(), seat) > 3 || p.getY() < seat.y - 2) match.place(p, seat, p.getYRot());
			} else if (outside(p) || p.getY() > base.getY() + SKY) {
				Vec3 c = Vec3.atBottomCenterOf(base);
				match.place(p, spot(Math.atan2(p.getZ() - c.z, p.getX() - c.x), plan.radius - 4, 1), p.getYRot());
			}
			if (time % 100 == 0 && siege.resting()) p.getFoodData().eat(2, .5f);
		}

		private void rest() {
			int w = siege.survived();
			gates(false);
			sweep();
			mason.mend();
			mending = true;
			fill(w);
			for (ServerPlayer p : List.copyOf(match.alive())) if (sits(p)) { seats.remove(p.getUUID()); p.removeEffect(MobEffects.RESISTANCE); start(p, entered++, 8); p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * .7f)); }
			match.title(null, "Wave " + w + " beaten", "The chest is full again. More come in 20 seconds.");
			everyone(p -> Cues.sound(p, SoundEvents.PLAYER_LEVELUP, .8f, 1));
		}

		/** Takes away what does not belong to a wave any more, like the little ghosts of an evoker. */
		private void sweep() {
			monsters.forEach(Entity::discard);
			monsters.clear();
			for (Entity e : match.level().getEntitiesOfClass(Entity.class, new AABB(base).inflate(plan.radius + AROUND, 24, plan.radius + AROUND), e -> e instanceof Enemy)) e.discard();
		}

		private void chestThere() {
			BlockState s = match.level().getBlockState(chest());
			if (!(s.getBlock() instanceof ChestBlock)) match.level().setBlock(chest(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
		}

		/** Adds to what is left in it. What does not fit is laid on top. */
		private void fill(int after) {
			chestThere();
			if (!(match.level().getBlockEntity(chest()) instanceof Container box)) return;
			for (Loot l : Waves.loot(after)) for (ItemStack s : Kits.loot(l, Math.max(1, match.alive().size()))) {
				for (int i = 0; i < box.getContainerSize() && !s.isEmpty(); i++) {
					ItemStack in = box.getItem(i);
					if (in.isEmpty()) { box.setItem(i, s.copy()); s.setCount(0); }
					else if (ItemStack.isSameItemSameComponents(in, s)) { int n = Math.min(s.getCount(), in.getMaxStackSize() - in.getCount()); in.grow(n); s.shrink(n); }
				}
				if (!s.isEmpty()) Block.popResource(match.level(), chest().above(), s);
			}
			box.setChanged();
		}

		private void board(int time) {
			List<String> lines = new ArrayList<>();
			int next = siege.next(time), all = match.alive().size();
			lines.add(siege.wave() == 0 ? "Get ready" : "Wave: " + siege.wave() + " of " + Waves.last());
			if (siege.resting()) lines.add("Next wave in: " + Near.clock(next));
			else {
				lines.add("Monsters: " + (monsters.size() + coming.size()));
				if (next > 0 && next < 40 * 20) lines.add("More come in: " + Near.clock(next));
			}
			if (all > 1) lines.add("Standing: " + (all - seats.size()) + " of " + all);
			match.board(lines);
			long worth = Waves.bonus(siege.survived()), now = Clock.now(match.server());
			for (ServerPlayer p : List.copyOf(match.alive())) {
				List<String> mine = new ArrayList<>(lines);
				// Not what the waves are worth, but what this player will really get for them.
				mine.add("Your bonus: " + Money.text(Bonus.due(PAID.get(match.server()).get(p.getUUID()), worth, now)));
				if (sits(p)) mine.add("Back after this wave");
				match.board(p, mine);
			}
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			if (over() || !begun || !match.alive().contains(p)) return;
			if (siege.resting()) { start(p, entered++, 8); return; }
			int n = seats.size();
			boolean first = !sits(p);
			Vec3 seat = seats.computeIfAbsent(p.getUUID(), id -> spot(Colosseum.seat(n), plan.radius + Colosseum.SEAT, Colosseum.WALL + 2));
			match.place(p, seat, Cues.yaw(seat, Vec3.atBottomCenterOf(base)));
			if (!first) return;
			if (seats.size() >= match.alive().size()) { lost(); return; }
			match.title(p, "You are down", "Shoot from up here. You are back after the wave.");
			for (ServerPlayer o : List.copyOf(match.everyone())) if (o != p) { match.title(o, "", Cues.name(p) + " is down!"); Cues.sound(o, SoundEvents.BELL_BLOCK, 1, .6f); }
		}

		@Override void gone(ServerPlayer p) {
			seats.remove(p.getUUID());
			if (!begun) return;
			if (match.alive().isEmpty() || seats.size() >= match.alive().size()) lost();
		}

		private void won() {
			payAll();
			finish(ids(), "Nobody is left.");
		}

		private void lost() {
			if (over()) return;
			payAll();
			int s = siege.survived();
			finish(List.of(), s == 0 ? "The first wave was too much. Try again!" : "Wave " + siege.wave() + " was too much. You beat " + s + (s == 1 ? " wave." : " waves."));
		}

		private void payAll() {
			int s = siege.survived();
			if (s == 0) return;
			for (ServerPlayer p : List.copyOf(match.alive())) {
				long got = pay(match.server(), p.getUUID(), s);
				Notify.send(p, APP, got > 0 ? Money.text(got) + " for monster waves" : "No bonus this time", got > 0 ? "You beat " + s + " of " + Waves.last() + " waves." : "You had the bonus for " + s + " waves already. Beat more, or try again in 2 game days.");
			}
		}

		@Override public void timeUp() { lost(); }
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState s) { return false; }
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return false; }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { return false; }
		@Override void tidy() {
			sweep();
			everyone(p -> match.point(p, null, ""));
		}
	}
}
