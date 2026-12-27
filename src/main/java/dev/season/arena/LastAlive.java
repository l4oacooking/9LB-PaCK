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

/** Everybody against everybody while the border closes in. Whoever dies comes back as a hunter: they cannot win any more, but nobody has to sit and wait either. */
final class LastAlive implements Anywhere {
	@Override public String id() { return "last_alive"; }
	@Override public String title() { return "Last one alive"; }
	@Override public String rules() { return "Stay alive longer than everybody else while the border closes in. Whoever dies comes back as a hunter with a compass and goes after the rest."; }
	@Override public ItemStack icon() { return Kit.icon(); }
	@Override public Field field() { return Field.WILD; }
	@Override public Items items() { return Items.CHOICE; }
	@Override public int minPlayers() { return 3; }
	@Override public long cost() { return 1000; }
	@Override public Round start(Match match) { return new Play(match); }

	private static final class Play implements Round {
		/** Time to run apart. */
		private static final int CALM = 15 * 20;
		private final Match m;
		private final Shrink shrink;
		private final Map<UUID, Integer> kills = new HashMap<>();
		private int entered;

		Play(Match m) {
			this.m = m;
			shrink = new Shrink(60 * 20, 9 * 60 * 20, m.radius(), 5, 5);
		}

		@Override public void enter(ServerPlayer p) {
			int of = m.alive().size();
			Vec3 at = m.spot(entered++, of, 0.65);
			m.place(p, at, Spots.inwards(at.x - m.center().getX(), at.z - m.center().getZ()));
		}

		@Override public void begin() {
			if (!m.ownItems()) for (ServerPlayer p : m.alive()) Kit.fighter(m, p);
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
			// Back in from the edge, on a side where nobody alive is close.
			double now = m.level().getWorldBorder().getSize() / 2, share = Math.max(0, now - 4) / m.radius();
			Vec3 best = null;
			double far = -1;
			for (int i = 0; i < 8; i++) {
				Vec3 at = m.spot(i, 8, share);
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

	/** Enough to fight, build and get out of trouble; everybody gets the same. */
	static void fighter(Match m, ServerPlayer p) {
		for (ItemStack s : List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.OAK_PLANKS, 48), new ItemStack(Items.COBBLESTONE, 32),
			new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.COOKED_BEEF, 12), new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.ARROW, 24))) m.give(p, s);
		p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
		p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
		p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
		p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
		p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
	}

	/** Dangerous, but clearly weaker than somebody who is still alive. */
	static void hunter(Match m, ServerPlayer p) {
		for (ItemStack s : List.of(new ItemStack(Items.STONE_SWORD), new ItemStack(Items.COOKED_CHICKEN, 6), new ItemStack(Items.COBBLESTONE, 24))) m.give(p, s);
		p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
	}
}
