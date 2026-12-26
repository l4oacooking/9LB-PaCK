package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** The night of the full moon: more monsters than usual, and these carry a purse. */
public final class Moon implements Happening {
	/** On every monster that came with this night, so that it can be told from the usual ones. */
	public static final String TAG = "season_events_moon";
	/** Alive around one player at the same time. More would be a siege, and nobody would dare to go out. */
	private static final int AROUND = 7;
	/** Another one comes every 8 seconds, so that a night is good for some hundred dollars and not for a fortune. */
	private static final int EVERY = 160;
	private static final List<EntityType<? extends Mob>> WHO = List.of(EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SKELETON, EntityType.HUSK, EntityType.STRAY, EntityType.ZOMBIE_VILLAGER);

	/** @param day the day whose night it is @param purses how many everybody has won */
	public record Run(long day, Map<UUID, Integer> purses) {
		public static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Run::day), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("purses", Map.of()).forGetter(Run::purses)).apply(i, Run::new));
		Run more(UUID who) { Map<UUID, Integer> all = new HashMap<>(purses); all.merge(who, 1, Integer::sum); return new Run(day, Map.copyOf(all)); }
		List<Map.Entry<UUID, Integer>> ranks() { return purses.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue(Comparator.reverseOrder())).toList(); }
	}

	private static final Store<Optional<Run>> RUN = new Store<>("events_moon", Run.CODEC.optionalFieldOf("run").codec(), Optional::empty);

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!entity.getTags().contains(TAG) || !(entity.level() instanceof ServerLevel level) || !(source.getEntity() instanceof ServerPlayer p) || Away.is(p)) return;
			entity.removeTag(TAG);
			entity.spawnAtLocation(level, PurseItem.of(10 + Director.RANDOM.nextInt(7) * 5));
			RUN.get(level.getServer()).ifPresent(run -> RUN.set(level.getServer(), Optional.of(run.more(p.getUUID()))));
		});
	}

	@Override public Boolean begin(MinecraftServer server) { start(server); return true; }

	public static void start(MinecraftServer server) {
		RUN.set(server, Optional.of(new Run(server.overworld().getDayTime() / Clock.DAY, Map.of())));
		Notify.all(server, Reporter.APP, "The moon is full tonight", "More monsters than usual, and they carry money. Take a sword, or stay in bed.");
	}

	@Override public boolean running(MinecraftServer server) { return RUN.get(server).isPresent(); }

	@Override public void tick(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		ServerLevel level = server.overworld();
		long time = level.getDayTime();
		if (time / Clock.DAY != run.day || !Schedule.night(time)) { finish(server); return; }
		if (server.getTickCount() % 20 != 0) return;
		List<ServerPlayer> all = Director.outside(server);
		for (int i = 0; i < all.size(); i++) if (server.getTickCount() / 20 % (EVERY / 20) == i % (EVERY / 20)) send(level, all.get(i));
	}

	/** One monster more near this player, on dark ground under the open sky, never at anybody's home. */
	static boolean send(ServerLevel level, ServerPlayer p) {
		if (p.getY() < level.getSeaLevel() - 12 || level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64), m -> m.isAlive() && m.getTags().contains(TAG)).size() >= AROUND) return false;
		for (int i = 0; i < 12; i++) {
			double a = level.random.nextDouble() * Math.PI * 2, far = 24 + level.random.nextDouble() * 20;
			BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * far, 0, p.getZ() + Math.sin(a) * far);
			if (!level.isPositionEntityTicking(at)) continue;
			at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			if (place(level, at)) return true;
		}
		return false;
	}

	public static boolean place(ServerLevel level, BlockPos at) {
		if (Homes.ownerAt(level, at).isPresent() || level.getBrightness(LightLayer.BLOCK, at) > 0 || !level.getFluidState(at).isEmpty() || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return false;
		EntityType<? extends Mob> type = WHO.get(level.random.nextInt(WHO.size()));
		if (!level.noCollision(type.getSpawnAABB(at.getX() + .5, at.getY(), at.getZ() + .5)) || level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), 16)) return false;
		Mob mob = type.create(level, EntitySpawnReason.EVENT);
		if (mob == null) return false;
		mob.snapTo(at.getX() + .5, at.getY(), at.getZ() + .5, level.random.nextFloat() * 360, 0);
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
		mob.addTag(TAG);
		mob.setCanPickUpLoot(false);
		// Everybody can see that there is something to get. What falls down is a new one, made when it dies.
		mob.setItemSlot(EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(Events.PURSE));
		mob.setDropChance(EquipmentSlot.OFFHAND, 0);
		return level.addFreshEntity(mob);
	}

	public static void finish(MinecraftServer server) {
		Run run = RUN.get(server).orElseThrow();
		RUN.set(server, Optional.empty());
		int all = run.purses.values().stream().mapToInt(i -> i).sum();
		if (all == 0) { Reporter.write(server, "moon.quiet", 34, "moon", null, Map.of(), "moon", null); return; }
		UUID who = run.ranks().getFirst().getKey();
		int most = run.ranks().getFirst().getValue();
		Reporter.write(server, "moon", 54, "moon", who, Map.of("n", "" + most), "moon", null);
		Notify.all(server, Reporter.APP, "The night is over", Players.name(server, who) + " has won the most purses: " + most + ".");
	}

	@Override public void stop(MinecraftServer server) { RUN.set(server, Optional.empty()); }

	@Override public Events.Now now(MinecraftServer server, ServerPlayer p) {
		Run run = RUN.get(server).orElseThrow();
		List<Events.Rank> ranks = new ArrayList<>();
		for (Map.Entry<UUID, Integer> e : run.ranks()) if (ranks.size() < 6) ranks.add(new Events.Rank(e.getKey(), Players.name(server, e.getKey()), e.getValue() + (e.getValue() == 1 ? " purse" : " purses")));
		return new Events.Now("moon", BlockPos.ZERO, false, Math.max(0, 23_000 - server.overworld().getDayTime() % Clock.DAY), 0, "Monsters with a purse in their hand drop it", ranks, Reporter.unread(p));
	}

	public static Optional<Run> run(MinecraftServer server) { return RUN.get(server); }
}
