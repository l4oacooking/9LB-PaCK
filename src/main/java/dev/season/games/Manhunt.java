package dev.season.games;

import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.GamesNet.Face;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** One runner, or two, and everybody else after them with a compass, right where everybody is. The runner is told five minutes before and can run or hide; the hunters only learn at the start who it is. */
public final class Manhunt implements Game {
	/** Who ran last time, so that the job goes round. */
	private Set<UUID> lastTime = Set.of();

	@Override public String id() { return "manhunt"; }
	@Override public String title() { return "Manhunt"; }
	@Override public String rules() { return "Right here, with what you have: one of you is hunted and gets 5 minutes to run. Stay alive for 12 minutes, or catch them. From 6 players two are hunted. Take what you need out of any chest. Afterwards everything is back in its place. No elytra."; }
	@Override public ItemStack icon() { return new ItemStack(Games.MANHUNT); }
	@Override public Field field() { return Field.HERE; }
	@Override public Items items() { return Items.OWN; }
	@Override public int minPlayers() { return 3; }
	@Override public long cost() { return 1000; }
	@Override public int minutes() { return (Hunt.HUNT + Hunt.WAY) / 1200; }
	@Override public boolean noFlying() { return true; }
	@Override public Reach reach() { return new Reach(Hunt.FAR, Hunt.NEARER); }
	@Override public Set<UUID> draw(List<UUID> players, Set<UUID> before) {
		Set<UUID> all = new LinkedHashSet<>(before);
		List<UUID> others = players.stream().filter(p -> !before.contains(p)).toList();
		all.addAll(Roles.draw(others, Roles.runners(players.size()) - all.size(), lastTime, new Random(ThreadLocalRandom.current().nextLong())));
		return all;
	}
	@Override public Warning warning(boolean drawn, String in) {
		return drawn ? new Warning("You are being hunted " + in + ". Run!", "Nobody else knows yet that it is you") : new Warning("Manhunt " + in, "You are a hunter. Play on until it starts");
	}
	@Override public Round start(Match match) { return new Run(match); }

	public final class Run extends Play {
		private static final double REST = 4;
		private final Names blue, red;
		private final Map<UUID, Vec3> start = new HashMap<>();
		/** Hunters who fell and until when they wait. */
		private final Map<UUID, Integer> resting = new HashMap<>();
		private Hunt<UUID> hunt;

		Run(Match match) {
			super(match);
			blue = new Names(match, "runners", ChatFormatting.AQUA, true);
			red = new Names(match, "hunters", ChatFormatting.RED, true);
		}

		public Hunt<UUID> hunt() { return hunt; }

		@Override public void begin() {
			if (tooFew(2)) return;
			opened();
			lastTime = match.drawn();
			hunt = new Hunt<>(ids(), lastTime);
			double way = hunt.runners().stream().map(id -> Cues.find(match, id)).mapToDouble(p -> nearest(p, hunt.hunters())).min().orElse(0);
			match.lasts(Hunt.ends(way));
			for (ServerPlayer p : List.copyOf(match.alive())) {
				Cues.hideFromBar(p, true);
				start.put(p.getUUID(), p.position());
				if (hunt.runs(p.getUUID())) {
					match.fence(p, p.position(), Hunt.WALL);
					Cues.card(p, Face.RUNNER, "They are coming!", lastTime.size() > 1 ? "You are two. Whoever of you lives in the end wins. A wall shows how far you may go." : "Stay alive until the time is up. A wall shows how far you may go.", false);
				} else Cues.card(p, Face.HUNTER, "Go! You hunt " + Cues.names(match, lastTime), "Follow the needle at the top.", false);
				Cues.sound(p, SoundEvents.RAID_HORN, 24, 1);
			}
			blue.show(hunt.runners());
			red.show(hunt.hunters());
			needles(0);
		}

		@Override void step() {
			if (over() || hunt == null) return;
			int time = match.time();
			resting.entrySet().removeIf(e -> {
				ServerPlayer p = Cues.find(match, e.getKey());
				if (p == null) return true;
				if (time < e.getValue()) { Cues.hold(match, p, start.get(e.getKey()), REST, time); return false; }
				match.title(p, "", "You are back on your feet. After them!");
				return true;
			});
			for (ServerPlayer p : List.copyOf(match.alive())) heart(p, time);
			if (time % 20 == 0) needles(time);
		}

		/** The runner hears their own heart when a hunter is near. Nobody else does. */
		private void heart(ServerPlayer p, int time) {
			if (!hunt.runs(p.getUUID())) return;
			double far = nearest(p, hunt.hunters());
			int beat = Near.heartbeat(far);
			if (beat > 0 && time % beat == 0) Cues.sound(p, SoundEvents.WARDEN_HEARTBEAT, 1, 1);
		}

		private double nearest(ServerPlayer p, Set<UUID> others) { return others.stream().map(id -> Cues.find(match, id)).filter(o -> o != null && !resting.containsKey(o.getUUID())).mapToDouble(o -> o.distanceTo(p)).min().orElse(9999); }

		private void needles(int time) {
			for (ServerPlayer p : List.copyOf(match.alive())) {
				UUID id = p.getUUID();
				List<String> board = new ArrayList<>();
				ServerPlayer prey = null;
				if (hunt.runs(id)) {
					board.add("You run");
					board.add("Hunters: " + hunt.hunters().size());
					board.add("The next: " + Near.words(nearest(p, hunt.hunters())));
				} else {
					board.add("You hunt");
					// One line for each: two names are too long for one.
					for (UUID r : hunt.runners()) { ServerPlayer o = Cues.find(match, r); if (o != null) board.add("Runs: " + Cues.name(o)); }
					if (resting.containsKey(id)) board.add("Back in: " + Near.clock(resting.get(id) - time));
					// The needle at the top says how far it is.
					else prey = hunt.runners().stream().map(r -> Cues.find(match, r)).filter(java.util.Objects::nonNull).min(Comparator.comparingDouble(r -> r.distanceTo(p))).orElse(null);
				}
				match.point(p, prey == null ? null : prey.position(), prey == null ? "" : Cues.name(prey));
				match.board(p, board);
			}
			match.board(List.of("Running: " + Cues.names(match, hunt.runners()), "Hunters: " + hunt.hunters().size()));
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			if (over() || hunt == null) return;
			UUID id = p.getUUID();
			if (!hunt.runs(id)) {
				// They keep everything and only lose time. That is enough for the runner to get away.
				resting.put(id, match.time() + Hunt.BREATH);
				match.place(p, start.getOrDefault(id, Vec3.atBottomCenterOf(match.center())), p.getYRot());
				if (by.getEntity() instanceof ServerPlayer runner && runner != p) match.title(p, Cues.name(runner) + " got you", "You wait where you started for 15 seconds.");
				else match.title(p, "Ouch", "You wait where you started for 15 seconds.");
				return;
			}
			hunt.gone(id);
			String how = by.getEntity() instanceof ServerPlayer hunter ? Cues.name(hunter) + " caught " + Cues.name(p) : Cues.name(p) + " did not make it";
			match.point(p, null, "");
			match.out(p);
			everyone(o -> { match.title(o, how, hunt.runners().isEmpty() ? "The hunt is over." : Cues.names(match, hunt.runners()) + " is still running."); Cues.sound(o, SoundEvents.BELL_BLOCK, 1, .7f); });
			check();
		}

		@Override void gone(ServerPlayer p) {
			if (hunt == null) return;
			resting.remove(p.getUUID());
			hunt.gone(p.getUUID());
			check();
		}

		private void check() { if (hunt.over()) finish(hunt.winners(), "Nobody is left."); }
		@Override public void timeUp() { finish(hunt == null ? Set.of() : hunt.winnersWhenTimeIsUp(), "Nobody is left."); }
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { return hunt != null && !resting.containsKey(a.getUUID()) && !resting.containsKey(b.getUUID()) && hunt.mayHurt(a.getUUID(), b.getUUID()); }
		@Override void tidy() { everyone(p -> match.point(p, null, "")); }
		@Override void came(ServerPlayer p) { blue.tell(p); red.tell(p); }
		@Override void clean(ServerPlayer p) {
			blue.clear(p);
			red.clear(p);
			Cues.hideFromBar(p, false);
		}
	}
}
