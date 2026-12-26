package dev.season.missions;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/** A running mission while the server is on. What has to last longer than that is in {@link Book.Running}; the rest is only what the checks have seen so far. */
final class Run {
	final Kind kind;
	final UUID me, friend;
	final long given;
	long left, stay;
	int progress, base;
	GlobalPos planted;
	/** Why the time stands still, empty = it runs. */
	String waiting = "";
	/** The tick in which the progress last moved. */
	int moved = -1000;

	// What the checks remember.
	/** Blocks near a home they have clicked, and what was in them before. The oldest are forgotten. */
	final Map<BlockPos, Object> touched = new LinkedHashMap<>() { @Override protected boolean removeEldestEntry(Map.Entry<BlockPos, Object> oldest) { return size() > 24; } };
	final Set<ItemEntity> items = new HashSet<>();
	int had = -1, rang = -1000, framed = -1000;
	boolean hit, bedKnown;
	double walked;
	final Map<UUID, Vec3> was = new HashMap<>();
	/** Where they woke up before they lay down in somebody else's bed; saved, so that a restart does not lose it. Null = they have no bed. */
	ServerPlayer.RespawnConfig bed;

	Run(UUID me, Kind kind, UUID friend, long given) {
		this.me = me;
		this.kind = kind;
		this.friend = friend;
		this.given = given;
		left = Rules.TIME;
		base = -1;
	}

	/** Null if a later version does not know the mission any more. */
	static Run load(UUID me, Book.Running r) {
		Kind k = Kind.of(r.kind());
		if (k == null) return null;
		Run run = new Run(me, k, r.friend(), r.given());
		run.left = r.left();
		run.progress = r.progress();
		run.planted = r.planted().orElse(null);
		run.stay = r.stay();
		run.base = r.base();
		run.bed = r.bed().orElse(null);
		run.bedKnown = r.bedKnown();
		return run;
	}

	Book.Running save() { return new Book.Running(kind.id(), friend, given, left, progress, Optional.ofNullable(planted), stay, base, Optional.ofNullable(bed), bedKnown); }

	/** What the progress has to reach: ticks, or blocks for the walk. */
	int need() { return kind == Kind.FOLLOW ? kind.need : (int) (kind.need * Rules.SECOND); }

	void plant(ServerLevel level, BlockPos pos) {
		planted = GlobalPos.of(level.dimension(), pos.immutable());
		stay = kind.stay * Rules.SECOND;
	}
}
