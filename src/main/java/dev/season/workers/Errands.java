package dev.season.workers;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Somebody who gets goods. They stay in the village and only the time counts, so it does not matter where the customer is or whether the village is loaded. */
final class Errands {
	private Errands() {}

	static Item item(Job.Errand e) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.item())); }
	static String title(Job.Errand e) { return new ItemStack(item(e)).getHoverName().getString(); }

	static void tick(MinecraftServer server, Person p, Job job) {
		Job.Errand e = job.errand().orElseThrow();
		// Who was on the way with a sack when the world was saved the last time has the goods, or the rest of them, in the pack.
		if (e.done(Clock.now(server))) Crew.deliver(server, p, job, e.back() ? job.pack() : stacks(new ItemStack(item(e)), e.count()));
	}

	/** "64 Stone, ready in 3 min" */
	static String words(Job.Errand e, long now) { return e.count() + " " + title(e) + ", ready in " + Clock.text(e.left(now)); }

	static int count(List<ItemStack> all) { return all.stream().mapToInt(ItemStack::getCount).sum(); }

	static List<ItemStack> stacks(ItemStack one, int count) {
		List<ItemStack> all = new ArrayList<>();
		for (int left = count; left > 0; left -= one.getMaxStackSize()) all.add(one.copyWithCount(Math.min(left, one.getMaxStackSize())));
		return List.copyOf(all);
	}
}
