package dev.season.games;

import dev.season.arena.Match;
import dev.season.games.RaceThings.Need;
import dev.season.games.RaceThings.Thing;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What the item race and bingo share: people look for things on wild land, and having one for a moment is enough. */
abstract class Search extends Play {
	private final List<Predicate<ItemStack>> tests = new ArrayList<>();
	/** What there is to find here; set in prepare. */
	EnumSet<Need> land = EnumSet.noneOf(Need.class);

	Search(Match match) { super(match); }

	final void lookFor(List<Thing> things) { for (Thing t : things) tests.add(ItemRace.accepts(t)); }

	/** Also what is held by the mouse counts: they do have it. */
	final boolean has(ServerPlayer p, int thing) { return has(p, tests.get(thing)); }
	static boolean has(ServerPlayer p, Predicate<ItemStack> test) { return p.getInventory().contains(test) || test.test(p.containerMenu.getCarried()); }

	/** Empty pockets, then the list and the same tools for everybody. */
	final void equip(ServerPlayer p, Item list, int logs) {
		match.clearItems(p);
		Kits.race(match, p, list, land.contains(Need.TREES) ? 0 : logs);
	}

	@Override public void died(ServerPlayer p, DamageSource by) {
		if (over() || tests.isEmpty()) return;
		match.place(p, match.spot(0, 1, .05), p.getYRot());
		match.title(p, "Back to the start", "You still have your things and your ticks.");
	}
	@Override public boolean mayHurt(ServerPlayer a, ServerPlayer b) { return false; }
}
