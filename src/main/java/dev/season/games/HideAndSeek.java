package dev.season.games;

import dev.season.api.Net;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.GamesNet.Blindfold;
import dev.season.games.GamesNet.Face;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Hide and seek in a copy of the spawn the players have built. */
public final class HideAndSeek implements Game {
	/** Who sought last time, so that the job goes round. */
	private Set<UUID> lastTime = Set.of();

	@Override public String id() { return "hide_and_seek"; }
	@Override public String title() { return "Hide and seek"; }
	@Override public String rules() { return "In a copy of your spawn. You have a minute to hide while the seekers are blindfolded. One hit and you are found, and then you seek too. Whoever is still hidden after 8 minutes wins."; }
	@Override public ItemStack icon() { return new ItemStack(Games.HIDE); }
	@Override public Field field() { return Field.SPAWN_COPY; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minutes() { return (Seek.COUNT + Seek.SEEK) / 1200; }
	/** Small enough that eight minutes are enough to look everywhere. */
	@Override public int radius(int players) { return 44 + Math.min(players, 10) * 4; }
	@Override public Round start(Match match) { return new Run(match); }

	/** Somebody was hit with a fist or anything else. No matter if the arena lets it hurt. */
	static void hit(ServerPlayer by, ServerPlayer who) { for (Play r : Play.running()) if (r instanceof Run run && r.match.everyone().contains(by) && r.match.everyone().contains(who)) run.touch(by, who); }

	public final class Run extends Play {
		private record Touch(UUID by, UUID who) {}
		private static final double CIRCLE = 3;
		private final Names hidden, seeking;
		private final List<Touch> touches = new ArrayList<>();
		private Seek<UUID> seek;
		/** Where the seekers count. Looking for a good place takes a while, so it is done once. */
		private Vec3 middle;

		Run(Match match) {
			super(match);
			hidden = new Names(match, "hidden", ChatFormatting.YELLOW, false);
			seeking = new Names(match, "seekers", ChatFormatting.RED, true);
		}

		public Seek<UUID> seek() { return seek; }

		@Override public void begin() {
			if (tooFew(2)) return;
			opened();
			List<ServerPlayer> all = List.copyOf(match.alive());
			lastTime = Roles.draw(ids(), Roles.seekers(all.size()), lastTime, new Random(match.random().nextLong()));
			seek = new Seek<>(ids(), lastTime);
			middle = match.spot(0, 1, 0);
			for (ServerPlayer p : all) {
				match.clearItems(p);
				Cues.hideFromBar(p, true);
				if (seek.seekers().contains(p.getUUID())) seeker(p, "You seek!", "You will see again in a minute. Then find them and hit them once.");
				else Cues.card(p, Face.HIDER, "Hide!", Cues.names(match, seek.seekers()) + " cannot see you for a minute. Run!", false);
			}
			names();
		}

		/** Red vest, and a blindfold as long as they count. */
		private void seeker(ServerPlayer p, String title, String line) {
			Kits.seeker(p);
			Cues.card(p, Face.SEEKER, title, line, match.time() > 100);
			if (Seek.on(match.time())) return;
			match.place(p, middle, p.getYRot());
			blind(p);
		}

		private void blind(ServerPlayer p) {
			int left = Seek.COUNT - match.time();
			Net.send(p, new Blindfold(left));
			// The cloth is drawn by their own game. This one is from the server, for whoever finds a way to take the cloth off.
			p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, left, 0, false, false, false));
		}

		private void names() { hidden.show(seek.hiders()); seeking.show(seek.seekers()); }

		private void touch(ServerPlayer by, ServerPlayer who) { if (!over() && seek != null) touches.add(new Touch(by.getUUID(), who.getUUID())); }

		@Override void step() {
			if (over() || seek == null) return;
			int time = match.time();
			for (Touch t : List.copyOf(touches)) if (seek.hit(t.by, t.who, time)) found(Cues.find(match, t.who), Cues.find(match, t.by));
			touches.clear();
			if (over()) return;

			if (time < Seek.COUNT) {
				for (UUID id : seek.seekers()) { ServerPlayer p = Cues.find(match, id); if (p != null) Cues.hold(match, p, middle, CIRCLE, time); }
				int left = Seek.COUNT - time;
				if (left <= 100 && left % 20 == 0) everyone(p -> Cues.sound(p, SoundEvents.NOTE_BLOCK_HAT, 1, 1));
			} else if (time == Seek.COUNT) everyone(p -> {
				boolean seeks = seek.seekers().contains(p.getUUID()), hides = seek.hiders().contains(p.getUUID());
				if (seeks) { Net.send(p, new Blindfold(0)); p.removeEffect(MobEffects.BLINDNESS); }
				match.title(p, seeks ? "Find them!" : "They are coming", seeks ? (seek.hiders().size() == 1 ? "One is" : seek.hiders().size() + " are") + " hiding. One hit is enough." : hides ? "Not a sound now." : "Now they look for " + (seek.hiders().size() == 1 ? "one." : seek.hiders().size() + "."));
				Cues.sound(p, SoundEvents.RAID_HORN, 24, 1.1f);
			});

			if (Seek.glowsSoon(time)) for (ServerPlayer p : hiders()) { match.title(p, "", "In 10 seconds you glow, and everybody sees you."); Cues.sound(p, SoundEvents.NOTE_BLOCK_BELL, 1, .7f); }
			if (Seek.glows(time)) {
				for (ServerPlayer p : hiders()) p.addEffect(new MobEffectInstance(MobEffects.GLOWING, Seek.GLOW, 0, false, false, false));
				everyone(p -> { Cues.sound(p, SoundEvents.BELL_BLOCK, 1, 1.2f); if (seek.seekers().contains(p.getUUID())) match.title(p, "", "Look around: the hidden ones are glowing!"); });
			}
			for (ServerPlayer p : hiders()) {
				int beat = Seek.on(time) ? Near.heartbeat(nearest(p)) : 0;
				if (beat > 0 && time % beat == 0) Cues.sound(p, SoundEvents.WARDEN_HEARTBEAT, .8f, 1);
			}
			if (time % 20 == 0) board(time);
		}

		private List<ServerPlayer> hiders() { return match.alive().stream().filter(p -> seek.hiders().contains(p.getUUID())).toList(); }
		private double nearest(ServerPlayer p) { return match.alive().stream().filter(o -> seek.seekers().contains(o.getUUID())).mapToDouble(o -> o.distanceTo(p)).min().orElse(9999); }

		private void board(int time) {
			boolean on = Seek.on(time);
			int glow = Seek.nextGlow(time);
			for (ServerPlayer p : List.copyOf(match.everyone())) {
				List<String> lines = new ArrayList<>();
				lines.add(seek.hiders().contains(p.getUUID()) ? "You hide" : seek.seekers().contains(p.getUUID()) ? "You seek" : "You watch");
				lines.add("Still hidden: " + seek.hiders().size());
				lines.add("Seekers: " + seek.seekers().size());
				if (!on) lines.add("They count: " + Near.clock(Seek.COUNT - time));
				else if (glow >= 0 && glow <= Seek.GLOW_EVERY) lines.add("They glow in: " + Near.clock(glow));
				match.board(p, lines);
			}
		}

		/** @param by who found them, null if they gave themselves away by dying */
		private void found(ServerPlayer p, ServerPlayer by) {
			if (p == null) return;
			names();
			p.removeEffect(MobEffects.GLOWING);
			Vec3 at = p.position();
			match.level().sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, at.x, at.y + 1, at.z, 16, .3, .5, .3, .02);
			if (seek.over()) { finish(seek.winners(), "Nobody is left."); return; }
			seeker(p, by == null ? "You gave yourself away" : Cues.name(by) + " found you", "You seek now. " + seek.hiders().size() + (seek.hiders().size() == 1 ? " is" : " are") + " still hidden.");
			int left = seek.hiders().size();
			for (ServerPlayer o : List.copyOf(match.everyone())) if (o != p) { match.title(o, Cues.name(p) + " is found", left == 1 ? "Only one is left!" : left + " are still hidden."); Cues.sound(o, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, .8f); }
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			if (over() || seek == null) return;
			match.place(p, middle, p.getYRot());
			// Dying takes all effects away, so this is not a way to see again.
			if (!Seek.on(match.time()) && seek.seekers().contains(p.getUUID())) blind(p);
			if (Seek.on(match.time()) && seek.reveal(p.getUUID())) found(p, null);
			else match.title(p, "Ouch", seek.hiders().contains(p.getUUID()) ? "Quick, hide again!" : "Back at the start.");
		}

		@Override void gone(ServerPlayer p) {
			if (seek == null) return;
			UUID next = seek.left(p.getUUID(), new Random(match.random().nextLong()));
			if (seek.over()) { finish(seek.winners(), "Nobody is left."); return; }
			names();
			ServerPlayer q = next == null ? null : Cues.find(match, next);
			if (q != null) {
				seeker(q, "You seek now", "The seeker went home, and you were drawn.");
				everyone(o -> { if (o != q) match.title(o, "", Cues.name(q) + " seeks now."); });
			}
		}

		@Override void came(ServerPlayer p) { seeking.tell(p); }
		@Override void clean(ServerPlayer p) {
			hidden.clear(p);
			seeking.clear(p);
			Net.send(p, new Blindfold(0));
			Cues.hideFromBar(p, false);
			// At home they have their own effects back, and those stay.
			if (p.level() != match.level()) return;
			p.removeEffect(MobEffects.BLINDNESS);
			p.removeEffect(MobEffects.GLOWING);
		}

		@Override public void timeUp() { finish(seek == null ? Set.of() : seek.winners(), "Nobody is left."); }
		/** Nobody may wall themselves in, and the seekers may not dig them out. */
		@Override public boolean mayBreak(ServerPlayer p, BlockPos pos, BlockState s) { return false; }
		@Override public boolean mayPlace(ServerPlayer p, BlockPos pos) { return false; }
		/** Hits never hurt. The arena asks this for every one of them, also for snowballs and the like, so this is where they are noticed. */
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { touch(a, b); return false; }
	}
}
