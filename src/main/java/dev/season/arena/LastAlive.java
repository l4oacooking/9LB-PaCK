package dev.season.arena;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Everybody against everybody, right where everybody is, while the border closes in. Whoever dies comes back as a hunter: they cannot win any more, but nobody has to sit and wait either. */
final class LastAlive implements Game {
	@Override public String id() { return "last_alive"; }
	@Override public String title() { return "Last one alive"; }
	@Override public String rules() { return "Right here, with what you have: stay alive longer than everybody else while the border closes in. Whoever dies comes back as a hunter. Take what you need out of any chest. Afterwards everything is back in its place. No elytra."; }
	@Override public ItemStack icon() { return Kit.icon(); }
	@Override public Field field() { return Field.HERE; }
	@Override public Items items() { return Items.OWN; }
	@Override public int minPlayers() { return 3; }
	@Override public long cost() { return 1000; }
	@Override public int minutes() { return 20; }
	@Override public boolean noFlying() { return true; }
	@Override public Reach reach() { return new Reach(1000, 300); }
	@Override public Warning warning(boolean drawn, String in) { return new Warning("Last one alive " + in, "Right here. Take cover or get your things ready"); }
	@Override public Round start(Match match) { return new Play(match); }

	private static final class Play implements Round {
		/** Time to run apart; then until the border moves, until it is closed, and the time that is left after that. */
		private static final int CALM = 15 * 20, STILL = 90 * 20, CLOSED = 10 * 60 * 20, FIGHT = 4 * 60 * 20;
		/** The border is at least so far away at first, and this small in the end. */
		private static final int WIDE = 150, TIGHT = 8;
		private final Match m;
		private final Map<UUID, Integer> kills = new HashMap<>();
		private Shrink shrink;

		Play(Match m) { this.m = m; }

		@Override public void begin() {
			double far = m.alive().stream().mapToDouble(p -> Math.max(Math.abs(p.getX() - m.center().getX()), Math.abs(p.getZ() - m.center().getZ()))).max().orElse(0);
			double wide = Math.max(WIDE, Math.ceil(far) + 40);
			shrink = Shrink.walked(STILL, CLOSED, wide, TIGHT, 5, 3, 45 * 20);
			m.border(wide, 0);
			m.lasts(shrink.end() + FIGHT);
			m.title(null, "Stay alive", "Nobody can hurt you for " + CALM / 20 + " seconds");
		}

		@Override public void tick() {
			int t = m.time();
			if (t == CALM) m.title(null, "", "Now anybody can hurt you");
			Shrink.Step s = shrink.at(t);
			if (s != null) { m.border(s.radius(), s.ticks()); m.title(null, "", "The border is closing in"); }
			decide();
			if (t % 10 == 0) for (ServerPlayer h : hunters()) {
				ServerPlayer next = m.alive().stream().min(Comparator.comparingDouble(h::distanceToSqr)).orElse(null);
				m.point(h, next == null ? null : next.position(), next == null ? "" : next.getGameProfile().name());
			}
			if (t % 20 == 0) boards(t);
		}

		private List<ServerPlayer> hunters() {
			List<ServerPlayer> all = new ArrayList<>(m.everyone());
			all.removeAll(m.alive());
			all.removeIf(ServerPlayer::isSpectator);
			return all;
		}

		private void boards(int t) {
			int until = shrink.until(t);
			for (ServerPlayer p : m.everyone()) {
				List<String> lines = new ArrayList<>(List.of("Alive: " + m.alive().size()));
				if (!hunters().isEmpty()) lines.add("Hunters: " + hunters().size());
				lines.add(until < 0 ? "Border: closed" : until == 0 ? "Border: closing in" : "Border: " + Clock.text(until));
				if (kills.containsKey(p.getUUID())) lines.add("You caught: " + kills.get(p.getUUID()));
				m.board(p, lines);
			}
		}

		private void decide() {
			List<ServerPlayer> alive = m.alive();
			if (alive.size() != 1) return;
			// The last thing the board says, because nothing changes it any more.
			boards(m.time());
			m.win(List.of(alive.getFirst().getUUID()));
		}

		@Override public void died(ServerPlayer p, DamageSource by) {
			String name = p.getGameProfile().name();
			ServerPlayer killer = by.getEntity() instanceof ServerPlayer k && k != p ? k : null;
			if (killer != null) kills.merge(killer.getUUID(), 1, Integer::sum);
			boolean lived = m.alive().contains(p);
			if (lived) m.dropItems(p); else m.clearItems(p);
			m.playOn(p);
			decide();
			if (lived) {
				if (m.alive().size() > 1) m.title(null, "", (killer == null ? name + " is out" : killer.getGameProfile().name() + " got " + name) + ", " + m.alive().size() + " are left");
				m.title(p, "You are a hunter", "Follow the compass and catch the others");
			}
			// Not where they fell, and as far away from everybody alive as it goes.
			int wide = (int) m.level().getWorldBorder().getSize() / 2;
			Vec3 best = null;
			double far = -1;
			for (int i = 0; i < 6; i++) {
				Vec3 at = m.near(p.position(), Math.min(40, wide / 2), Math.min(110, 2 * wide));
				double near = m.alive().stream().mapToDouble(a -> a.position().distanceTo(at)).min().orElse(0);
				if (near > far) { far = near; best = at; }
			}
			m.place(p, best, Spots.inwards(best.x - m.center().getX(), best.z - m.center().getZ()));
			Kit.hunter(m, p);
		}

		@Override public void left(ServerPlayer p) { decide(); }
		/** Hunters are one team. */
		@Override public boolean mayHurt(ServerPlayer a, ServerPlayer v) { return m.time() >= CALM && (m.alive().contains(a) || m.alive().contains(v)); }
		@Override public void timeUp() { m.win(m.alive().stream().map(ServerPlayer::getUUID).toList()); }
	}
}

/** What people get. Outside of the game's class, because {@link Game.Items} would hide Minecraft's own. */
final class Kit {
	private Kit() {}
	static ItemStack icon() { return new ItemStack(Items.TOTEM_OF_UNDYING); }

	/** Dangerous, but clearly weaker than somebody who is still alive. */
	static void hunter(Match m, ServerPlayer p) {
		for (ItemStack s : List.of(new ItemStack(Items.STONE_SWORD), new ItemStack(Items.COOKED_CHICKEN, 6), new ItemStack(Items.COBBLESTONE, 24))) m.give(p, s);
		p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
	}
}
