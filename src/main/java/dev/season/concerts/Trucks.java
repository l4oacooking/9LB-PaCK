package dev.season.concerts;

import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Net;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** Connects the truck in a player's hand with {@link Packing} and the {@link Depot}. */
public final class Trucks {
	/** A little more than twice a full area, so its far corner can be reached from the near one. */
	private static final double REACH = 48;

	private Trucks() {}

	static List<Msg.LoadView> views(ServerPlayer p) {
		return Depot.of(p.getUUID()).stream().limit(50).map(l -> new Msg.LoadView(l.id(), l.name(), l.w() + " x " + l.h() + " x " + l.d(), l.blocks(), l.at(), truck(p, l) != null, Depot.busy(l))).toList();
	}
	private static ItemStack truck(ServerPlayer p, Depot.Load l) {
		for (ItemStack s : p.getInventory()) if (s.is(Concerts.TRUCK) && l.equals(TruckItem.load(s))) return s;
		return null;
	}

	private static void report(ServerPlayer p, boolean pack, boolean done, Packing.Report r) {
		Net.send(p, new Msg.Report(pack, done, r.problems.stream().limit(100).map(Msg::cut).toList(), r.notes.stream().limit(100).map(Msg::cut).toList(), r.marks, r.blocks, r.contents));
	}

	/** Why this player cannot use a truck now, or null. */
	private static String hands(ServerPlayer p, ItemStack truck) {
		if (!truck.is(Concerts.TRUCK)) return "Take the truck into your hand.";
		if (Away.is(p)) return "Not in a tournament.";
		return p.isAlive() && !p.isSpectator() && p.mayBuild() ? null : "You cannot build now.";
	}
	/** Why this player cannot change this area, or null. */
	private static String area(ServerPlayer p, Area a, String closer) {
		if (a.far(p.getX(), p.getY(), p.getZ()) > REACH) return closer;
		// Its size is checked later, with a better answer.
		if (a.fits()) for (int x = a.x0(); x <= a.x1(); x++) for (int z = a.z0(); z <= a.z1(); z++) if (!p.level().mayInteract(p, new BlockPos(x, a.y0(), z))) return "Nobody may build here.";
		return null;
	}

	public static void pack(Msg.Pack m, ServerPlayer p) {
		Packing.Report r = new Packing.Report(pos -> Packing.sees(p, pos));
		ItemStack truck = p.getMainHandItem();
		Area a = Area.of(m.a().getX(), m.a().getY(), m.a().getZ(), m.b().getX(), m.b().getY(), m.b().getZ());
		String no = hands(p, truck);
		if (no == null && TruckItem.load(truck) != null) no = "This truck is full. Unfold it first, or craft another.";
		if (no == null) no = area(p, a, "Go closer to the stage.");
		if (no != null) { report(p, true, false, r.no(no)); return; }
		ServerLevel level = p.level();
		if (!m.really()) { Packing.scan(level, a, p.getUUID(), r); report(p, true, false, r); return; }
		String name = Tour.tidy(m.name());
		Depot.Load load = Packing.pack(level, a, p.getUUID(), name.isEmpty() ? "Stage" : name, r);
		if (load != null) {
			truck.set(Concerts.CARGO, TruckItem.Cargo.of(load));
			Packing.dust(level, a);
			level.playSound(null, p.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 1, .7f);
			// Written down now with the truck in the pocket, so that it can be used again in a few seconds.
			level.getServer().saveEverything(true, false, false);
			shape(p, load);
			Tours.show(p);
		}
		report(p, true, load != null, r);
	}

	public static void unfold(Msg.Unfold m, ServerPlayer p) {
		Packing.Report r = new Packing.Report(pos -> Packing.sees(p, pos));
		ItemStack truck = p.getMainHandItem();
		Depot.Load load = TruckItem.load(truck);
		String no = hands(p, truck);
		if (no == null && (load == null || !load.id().equals(m.load()))) no = "This truck is empty.";
		int turns = m.turns() & 3;
		if (no == null) no = area(p, Area.placed(m.corner().getX(), m.corner().getY(), m.corner().getZ(), load.w(), load.h(), load.d(), turns), "Go closer to the place.");
		if (no != null) { report(p, false, false, r.no(no)); return; }
		ServerLevel level = p.level();
		if (!m.really()) { report(p, false, false, Packing.check(level, load, m.corner(), turns, p.getUUID(), r)); return; }
		boolean done = Packing.unfold(level, load, m.corner(), turns, p.getUUID(), r);
		if (done) {
			truck.remove(Concerts.CARGO);
			Packing.dust(level, Area.placed(m.corner().getX(), m.corner().getY(), m.corner().getZ(), load.w(), load.h(), load.d(), turns));
			level.playSound(null, p.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 1, .7f);
			// The shorter a job is only half on the disk, the less a crash has to sort out.
			level.getServer().saveEverything(true, false, false);
			Tours.show(p);
		}
		report(p, false, done, r);
	}

	static void load(Msg.LoadAsk m, ServerPlayer p) {
		Depot.Load l = Depot.get(m.load());
		if (l == null || l.leaving()) return;
		if (!m.reload()) { if (l.owner().equals(p.getUUID())) shape(p, l); return; }
		String no = again(p, l);
		Tours.say(p, no == null ? "It is in your truck again." : no, no != null);
		Tours.show(p);
	}

	/** Puts a load whose truck is lost into an empty one. The lost truck is empty from then on. */
	public static String again(ServerPlayer p, Depot.Load l) {
		if (Away.is(p) || !p.isAlive() || p.isSpectator()) return "Not now.";
		if (!l.owner().equals(p.getUUID())) return "That is not yours.";
		if (Depot.busy(l)) return "Still being tied down. Try again in a few seconds.";
		if (truck(p, l) != null) return "You carry its truck.";
		for (ItemStack s : p.getInventory()) if (s.is(Concerts.TRUCK) && TruckItem.load(s) == null) {
			Depot.Load next = l.again();
			if (!Depot.change(next)) return "The disk does not answer. Try again.";
			s.set(Concerts.CARGO, TruckItem.Cargo.of(next));
			return null;
		}
		return "Bring an empty tour truck.";
	}

	private static void shape(ServerPlayer p, Depot.Load l) { Net.send(p, new Msg.Shape(l.id(), l.w(), l.h(), l.d(), IntStream.of(Packing.shape(p.level(), l)).boxed().toList())); }
}
