package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The bank's money on its way across the land. While nobody is near it only moves on the map; when somebody comes close there is a real cart.
 * It stops for whatever stands in its way, and three knocks on the lock open it.
 */
public final class Cart implements Happening {
	/** Blocks per tick. */
	static final double SPEED = .055, RUNS = .17;
	private static final long LASTS = 10 * Clock.MINUTE;
	private static final double SHOWN = 104, HIDDEN = 150;
	public static final int KNOCKS = 3;

	/** @param done blocks of the road behind it @param bags what is in it, in dollars per bag @param robber who opened it */
	public record Run(List<Route.Spot> road, double done, long ends, int knocks, List<Long> bags, Optional<UUID> robber) {
		private static final Codec<Route.Spot> SPOT = RecordCodecBuilder.create(i -> i.group(Codec.DOUBLE.fieldOf("x").forGetter(Route.Spot::x), Codec.DOUBLE.fieldOf("z").forGetter(Route.Spot::z)).apply(i, Route.Spot::new));
		public static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(SPOT.listOf().fieldOf("road").forGetter(Run::road), Codec.DOUBLE.fieldOf("done").forGetter(Run::done), Codec.LONG.fieldOf("ends").forGetter(Run::ends),
			Codec.INT.optionalFieldOf("knocks", 0).forGetter(Run::knocks), Codec.LONG.listOf().optionalFieldOf("bags", List.of()).forGetter(Run::bags), UUIDUtil.STRING_CODEC.optionalFieldOf("robber").forGetter(Run::robber)).apply(i, Run::new));
		Run at(double d) { return new Run(road, d, ends, knocks, bags, robber); }
		Run knocked(int n) { return new Run(road, done, ends, n, bags, robber); }
		Run robbed(UUID who, long until) { return new Run(road, done, until, KNOCKS, List.of(), Optional.of(who)); }
	}

	private static final Store<Optional<Run>> RUN = new Store<>("events_cart", Run.CODEC.optionalFieldOf("run").codec(), Optional::empty);
	private static CartEntity cart;
	private int beat;

	@Override public void forget() { cart = null; }
	@Override public boolean running(MinecraftServer server) { return RUN.get(server).isPresent(); }

	@Override public Boolean begin(MinecraftServer server) {
		if (Director.outside(server).isEmpty()) return false;
		ServerLevel level = server.overworld();
		List<Route.Spot> road = Route.road(Director.RANDOM, Director.middle(server), SPEED * LASTS, Director.closed(server, 12), r -> {
			double wet = 0;
			for (Route.Spot s : Route.samples(r, 32)) if (Director.wet(level, s.x(), s.z())) wet++; else if (!Director.inside(level, s.x(), s.z())) wet += 100;
			return wet;
		});
		// More than a third of it through water would be a ship.
		if (road == null || Route.samples(road, 32).stream().filter(s -> Director.wet(level, s.x(), s.z())).count() * 3 > Route.length(road) / 32 || road.stream().anyMatch(s -> !Director.inside(level, s.x(), s.z()))) return false;
		start(server, road, Director.playing(server).size());
		return true;
	}

	public static void start(MinecraftServer server, List<Route.Spot> road, int players) {
		int n = 3 + Math.min(3, players / 2);
		List<Long> bags = java.util.stream.IntStream.range(0, n).mapToObj(i -> 250L + Director.RANDOM.nextInt(9) * 25).toList();
		RUN.set(server, Optional.of(new Run(List.copyOf(road), 0, Clock.now(server) + LASTS + 2 * Clock.MINUTE, 0, bags, Optional.empty())));
		cart = null;
		Notify.all(server, Reporter.APP, "The money cart is on the road", "10 minutes, " + n + " bags. Block its way, knock three times on the lock.");
	}

	@Override public void tick(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		ServerLevel level = server.overworld();
		long now = Clock.now(server);
		boolean arrived = run.done >= Route.length(run.road) - 2;
		if (now >= run.ends || arrived) {
			if (run.robber.isEmpty()) {
				Notify.all(server, Reporter.APP, "The money cart has arrived", "Nobody stopped it this time.");
				Reporter.write(server, "cart.safe", 44, "cart", null, Map.of(), "cart", null);
			}
			stop(server);
			return;
		}
		if (cart != null && cart.isRemoved()) cart = null;
		if (cart != null) {
			// Where nothing moves, and through a territory that is younger than the road, it goes on as a dot on the map.
			if (nearest(level, cart.getX(), cart.getZ()) > HIDDEN || !level.isPositionEntityTicking(cart.blockPosition()) || Homes.ownerAt(level, cart.blockPosition()).isPresent()) { cart.discard(); cart = null; return; }
			drive(server, level, run, cart);
			return;
		}
		if (++beat % 10 != 0) return;
		Route.Spot spot = Route.along(run.road, run.done);
		BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(spot.x(), 0, spot.z()));
		if (nearest(level, spot.x(), spot.z()) < SHOWN && level.isPositionEntityTicking(at) && Homes.ownerAt(level, at).isEmpty()) {
			Route.Spot ahead = Route.along(run.road, run.done + 6);
			CartEntity e = new CartEntity(Events.CART, level);
			e.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, (float) Math.toDegrees(Math.atan2(spot.x() - ahead.x(), ahead.z() - spot.z())), 0);
			e.show(run.knocks, run.robber.isPresent());
			if (level.addFreshEntity(e)) cart = e;
		} else RUN.set(server, Optional.of(run.at(run.done + SPEED * 10)));
	}

	private static double nearest(ServerLevel level, double x, double z) { return level.players().stream().filter(p -> !p.isSpectator()).mapToDouble(p -> Math.hypot(p.getX() - x, p.getZ() - z)).min().orElse(1e9); }

	private static void drive(MinecraftServer server, ServerLevel level, Run run, CartEntity e) {
		e.watched();
		if (e.drive(level, run.road, run.robber.isPresent())) {
			// Stuck for good, like in a pit: go on a little further along the road.
			level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 40, 1, .8, 1, .05);
			e.discard();
			cart = null;
			RUN.set(server, Optional.of(run.at(Math.max(run.done, Route.done(run.road, e.getX(), e.getZ())) + 24)));
			return;
		}
		if (level.getGameTime() % 10 == 0) RUN.set(server, Optional.of(run.at(Math.max(run.done, Route.done(run.road, e.getX(), e.getZ())))));
	}

	/** Somebody hits the cart. */
	public static void knock(CartEntity e, ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Run run = RUN.get(server).orElse(null);
		if (run == null || e != cart || run.robber.isPresent() || !p.isAlive() || p.isSpectator() || Away.is(p) || p.distanceTo(e) > 7) return;
		ServerLevel level = p.level();
		if (!e.stopped()) {
			level.playSound(null, e.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.NEUTRAL, 1, 1.3f);
			p.displayClientMessage(Component.literal("Stop the cart first: stand in its way."), true);
			return;
		}
		if (!e.mayKnock()) return;
		int knocks = run.knocks + 1;
		level.playSound(null, e.blockPosition(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, .8f, .9f + knocks * .15f);
		level.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1.3, e.getZ(), 14, .5, .4, .5, .2);
		if (knocks < KNOCKS) {
			RUN.set(server, Optional.of(run.knocked(knocks)));
			e.show(knocks, false);
			e.speak(knocks == 1 ? "Hey! That is bank property!" : "I have a llama and I will use it!");
			return;
		}
		RUN.set(server, Optional.of(run.robbed(p.getUUID(), Clock.now(server) + 45 * Clock.SECOND)));
		e.show(KNOCKS, true);
		e.speak("They do not pay me enough for this!");
		long all = 0;
		for (long dollars : run.bags) {
			all += dollars;
			ItemEntity bag = new ItemEntity(level, e.getX(), e.getY() + 1.6, e.getZ(), MoneyBagItem.make(server, dollars));
			double a = level.random.nextDouble() * Math.PI * 2;
			bag.setDeltaMovement(Math.cos(a) * .2, .35, Math.sin(a) * .2);
			bag.setPickUpDelay(15);
			level.addFreshEntity(bag);
		}
		level.playSound(null, e.blockPosition(), SoundEvents.LLAMA_ANGRY, SoundSource.NEUTRAL, 1.2f, .8f);
		String name = Players.name(server, p.getUUID());
		for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) Notify.send(o, Reporter.APP, o == p ? "The cart is open!" : name + " has robbed the money cart", run.bags.size() + " bags with " + Money.text(all) + ". They count once they are at a bank counter.");
		Reporter.write(server, "cart.robbed", 78, "cart", p.getUUID(), Map.of("n", Money.text(all)), "cart", null);
	}

	@Override public void stop(MinecraftServer server) {
		RUN.set(server, Optional.empty());
		if (cart != null) {
			if (cart.level() instanceof ServerLevel l) l.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1, cart.getZ(), 50, 1.2, .8, 1.2, .05);
			cart.discard();
		}
		cart = null;
	}

	@Override public Events.Now now(MinecraftServer server, ServerPlayer p) {
		Run run = RUN.get(server).orElseThrow();
		Route.Spot spot = cart != null ? new Route.Spot(cart.getX(), cart.getZ()) : Route.along(run.road, run.done);
		int y = cart != null ? cart.getBlockY() : 64;
		String line = run.robber.isPresent() ? Players.name(server, run.robber.get()) + " has robbed it" : "Block its way, then knock three times";
		return new Events.Now("cart", BlockPos.containing(spot.x(), y, spot.z()), true, Math.max(0, run.ends - Clock.now(server)), 0, line, List.of(), Reporter.unread(p));
	}

	public static Optional<Run> run(MinecraftServer server) { return RUN.get(server); }
	public static CartEntity entity() { return cart; }
}
