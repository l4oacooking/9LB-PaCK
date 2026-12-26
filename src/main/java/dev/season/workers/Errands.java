package dev.season.workers;

import dev.season.api.Clock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Somebody who fetches goods: away for a while, then back with a sack for the chest. What does not fit they keep until the customer takes it. */
final class Errands {
	/** So long they keep what nobody comes for. Then they send it, because they want to work for others again. */
	private static final long KEPT = 5 * Clock.DAY;

	private Errands() {}

	static Item item(Job.Errand e) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.item())); }
	static String title(Job.Errand e) { return new ItemStack(item(e)).getHoverName().getString(); }
	/** Where they bring it. */
	static GlobalPos goal(Person p, Job job) { return job.errand().orElseThrow().home() ? p.home() : GlobalPos.of(job.dim(), job.chest().orElse(job.meet())); }

	static void tick(MinecraftServer server, Person p, Job job) {
		Job.Errand e = job.errand().orElseThrow();
		long now = Clock.now(server);
		if (!e.back()) { if (now >= e.ready()) Crew.save(server, p.with(job.pack(stacks(new ItemStack(item(e)), e.count())).with(e.returned()))); return; }
		if (job.pack().isEmpty()) { Crew.done(server, p, job); return; }
		ServerLevel level = server.getLevel(job.dim());
		if (e.waiting() > 0) { if (server.getTickCount() % 60 == 0) waiting(server, p, job, e, level, now); return; }
		if (level == null) { goHome(server, p, job, e, now); return; }
		BlockPos goal = goal(p, job).pos();
		Crew.keep(level, goal);
		if (!level.isPositionEntityTicking(goal)) return;
		Worker body = Crew.body(p.id());
		if (body != null && (body.level() != level || body.position().distanceToSqr(Vec3.atCenterOf(goal)) > 48 * 48)) { body.poof(); body.discard(); body = null; }
		if (body == null) { Crew.appear(level, p, Spots.unseen(level, Vec3.atBottomCenterOf(goal), 9, 17, level.random)).loaded(true); return; }
		body.idle = false;
		body.loaded(true);
		Vec3 spot = Spots.stand(level, goal, 2, 2);
		if (!body.go(spot == null ? Vec3.atBottomCenterOf(goal) : spot, 1.4, 1)) return;
		Container chest = job.chest().isEmpty() ? null : Rules.open(level, goal);
		if (chest != null) {
			body.getLookControl().setLookAt(Vec3.atCenterOf(goal));
			body.swing(InteractionHand.MAIN_HAND);
			Digging.chest(level, goal, true);
			Crew.later(server, 14, () -> Digging.chest(level, goal, false));
			List<ItemStack> rest = Digging.put(chest, job.pack());
			Crew.delivered();
			if (rest.isEmpty()) { Crew.done(server, p, job.pack(rest)); return; }
			job = job.pack(rest);
		}
		Crew.save(server, p.with(job.with(e.waits(now))));
		Crew.tell(server, job.customer(), p.name() + " is back", (chest != null ? "The chest is full. " : "") + "Your " + title(e) + " is waiting at " + where(goal) + ".");
	}

	/** They stand there with the rest. Room in the chest helps, and after a game day they go home and keep it there. */
	private static void waiting(MinecraftServer server, Person p, Job job, Job.Errand e, ServerLevel level, long now) {
		if (!e.home() && level != null && job.chest().isPresent() && level.isLoaded(job.chest().get()) && Crew.body(p.id()) != null) {
			Container chest = Rules.open(level, job.chest().get());
			if (chest != null) {
				List<ItemStack> rest = Digging.put(chest, job.pack());
				if (rest.isEmpty()) { Crew.done(server, p, job.pack(rest)); Crew.delivered(); return; }
				// A hopper below makes room again and again. That is too often to write everything each time.
				if (count(rest) != count(job.pack())) { Crew.save(server, p.with(job.pack(rest))); Crew.dug(server); return; }
			}
		}
		if (e.home()) { if (now - e.waiting() > KEPT) Crew.send(server, p, job); }
		else if (now - e.waiting() > Clock.DAY) goHome(server, p, job, e, now);
	}

	private static void goHome(MinecraftServer server, Person p, Job job, Job.Errand e, long now) {
		Crew.save(server, p.with(job.with(e.waits(Math.max(1, now)).goesHome())));
		Crew.leave(server, p.id());
		Crew.tell(server, job.customer(), p.name() + " went home", "Your " + title(e) + " is safe there, at " + where(p.home().pos()) + ".");
	}

	static String where(BlockPos pos) { return pos.getX() + ", " + pos.getY() + ", " + pos.getZ(); }
	static int count(List<ItemStack> all) { return all.stream().mapToInt(ItemStack::getCount).sum(); }

	static List<ItemStack> stacks(ItemStack one, int count) {
		List<ItemStack> all = new ArrayList<>();
		for (int left = count; left > 0; left -= one.getMaxStackSize()) all.add(one.copyWithCount(Math.min(left, one.getMaxStackSize())));
		return List.copyOf(all);
	}

	static double share(Job.Errand e, long now) { return e.back() ? 1 : Math.clamp((now - e.since()) / (double) Math.max(1, e.ready() - e.since()), 0, 1); }
}
