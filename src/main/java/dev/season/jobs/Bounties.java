package dev.season.jobs;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.portal.TeleportTransition;

/** Money on players' heads: puts it there, watches the time, and when somebody is caught, saves their things and pays the hunter. */
public final class Bounties {
	/** From here on the newspaper writes about it. */
	private static final long BIG = 1000;

	/** How the last hunt for somebody ended, for posters that still hang. @param by who caught them, empty = they got away */
	public record Ended(long sum, String by) {}
	record Book(long next, List<Bounty> open, Map<UUID, Ended> ended) {}

	private static final Codec<Bounty> BOUNTY = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("id").forGetter(Bounty::id), UUIDUtil.STRING_CODEC.fieldOf("target").forGetter(Bounty::target),
		UUIDUtil.STRING_CODEC.fieldOf("payer").forGetter(Bounty::payer), Codec.LONG.fieldOf("amount").forGetter(Bounty::amount), Codec.BOOL.optionalFieldOf("secret", false).forGetter(Bounty::secret),
		Codec.BOOL.optionalFieldOf("known", false).forGetter(Bounty::known), Codec.LONG.fieldOf("left").forGetter(Bounty::left), Codec.LONG.optionalFieldOf("gone", 0L).forGetter(Bounty::gone)).apply(i, Bounty::new));
	private static final Codec<Ended> ENDED = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("sum").forGetter(Ended::sum), Codec.STRING.optionalFieldOf("by", "").forGetter(Ended::by)).apply(i, Ended::new));
	static final Codec<Book> BOOK = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("next").forGetter(Book::next), BOUNTY.listOf().fieldOf("open").forGetter(Book::open),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, ENDED).optionalFieldOf("ended", Map.of()).forGetter(Book::ended)).apply(i, Book::new));
	private static final Store<Book> BOOKS = new Store<>("jobs_bounties", BOOK, () -> new Book(1, List.of(), Map.of()));

	/** Caught in this tick and on their way home. Moving somebody in the middle of a blow would confuse the game, so it waits for the end of the tick. */
	private static final Set<UUID> CAUGHT = new LinkedHashSet<>();

	private Bounties() {}

	static void init() { ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof ServerPlayer p) || totem(p, source) || !caught(p)); }
	static void clear() { CAUGHT.clear(); }

	public static List<Bounty> all(MinecraftServer server) { return BOOKS.get(server).open; }
	private static void set(MinecraftServer server, List<Bounty> open) { Book b = BOOKS.get(server); BOOKS.set(server, new Book(b.next, open, b.ended)); }

	private static void ended(MinecraftServer server, UUID who, Ended how) {
		Book b = BOOKS.get(server);
		Map<UUID, Ended> all = new HashMap<>(b.ended);
		all.put(who, how);
		BOOKS.set(server, new Book(b.next, b.open, Map.copyOf(all)));
	}

	// ---- putting money on somebody ----

	public static JobsNet.Say put(ServerPlayer p, UUID target, long amount, boolean secret) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		if (target.equals(p.getUUID())) return new JobsNet.Say("On yourself? You are not worth it.", true, false);
		if (!Players.all(server).containsKey(target)) return new JobsNet.Say("Nobody here knows them.", true, false);
		if (amount < Bounty.LEAST) return new JobsNet.Say("Nobody gets up for less than " + Money.text(Bounty.LEAST) + ".", true, false);
		String name = Players.name(server, target), by = p.getGameProfile().name(), sum = Money.text(amount);
		if (!Money.spend(server, p.getUUID(), amount, "Bounty on " + name)) return new JobsNet.Say("You do not have " + sum + ".", true, false);
		Book b = BOOKS.get(server);
		List<Bounty> list = new ArrayList<>(b.open);
		list.add(new Bounty(b.next, target, p.getUUID(), amount, secret, false, Bounty.TIME, 0));
		BOOKS.set(server, new Book(b.next + 1, List.copyOf(list), b.ended));
		Notify.send(server, target, "bounties", (secret ? "Someone" : by) + " put " + sum + " on you", "Survive " + Clock.text(Bounty.TIME) + " and half of it is yours.");
		long all = Bounty.sum(Bounty.on(all(server), target));
		// The one who paid gets the same message as everybody else, so nobody can tell from it.
		for (ServerPlayer other : List.copyOf(server.getPlayerList().getPlayers())) if (!other.getUUID().equals(target)) Notify.send(other, "bounties", "Wanted: " + name, "There is " + Money.text(all) + " on their head.");
		if (amount >= BIG) News.publish(server, "WANTED: " + name, (secret ? "Somebody who does not want to be named" : by) + " pays " + sum + " to whoever catches " + name + ". " + name + " was not available for comment.", new ItemStack(Jobs.POSTER));
		return new JobsNet.Say(sum + " on the head of " + name + ".", false, true);
	}

	public static JobsNet.Say findOut(ServerPlayer p, long id, long expected) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		Bounty b = all(server).stream().filter(x -> x.id() == id && x.target().equals(p.getUUID())).findFirst().orElse(null);
		if (b == null || !b.secret() || b.known()) return new JobsNet.Say("There is nothing to find out.", true, false);
		if (b.price() > expected) return new JobsNet.Say("The price has changed. Look again.", true, false);
		String who = Players.name(server, b.payer());
		if (!Money.spend(server, p.getUUID(), b.price(), "Asked around")) return new JobsNet.Say("You do not have " + Money.text(b.price()) + ".", true, false);
		set(server, all(server).stream().map(x -> x.id() == id ? x.found() : x).toList());
		Notify.send(p, "bounties", "It was " + who, who + " put the " + Money.text(b.amount()) + " on you.");
		Notify.send(server, b.payer(), "bounties", p.getGameProfile().name() + " knows it was you", "They paid to find out who put " + Money.text(b.amount()) + " on them.");
		return new JobsNet.Say("It was " + who + ".", false, false);
	}

	// ---- time ----

	/** Somebody who can be caught right now, so that their time runs. */
	private static boolean hunted(ServerPlayer p) { return p.isAlive() && p.gameMode().isSurvival() && !Away.is(p); }

	static void tick(MinecraftServer server, long ticks) {
		if (all(server).isEmpty()) return;
		Set<UUID> hunted = new HashSet<>(), online = new HashSet<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) { online.add(p.getUUID()); if (hunted(p)) hunted.add(p.getUUID()); }
		passed(server, Bounty.pass(all(server), hunted, online, ticks));
	}

	/** Books what the time has brought: half for who has survived, everything back for hunts that never began. Only for this part and its tests. */
	public static void passed(MinecraftServer server, Bounty.Passed passed) {
		set(server, passed.open());
		for (Bounty b : passed.survived()) {
			String name = Players.name(server, b.target());
			long got = Money.earn(server, b.target(), b.half(), Money.Source.BOUNTY, "Survived a bounty");
			Notify.send(server, b.target(), "bounties", "You got away", "Half of the bounty is yours: " + Money.text(got) + ".");
			Notify.send(server, b.payer(), "bounties", name + " got away", "Your " + Money.text(b.amount()) + " are gone, and half of it is theirs.");
			if (Bounty.on(passed.open(), b.target()).isEmpty()) ended(server, b.target(), new Ended(b.amount(), ""));
			if (b.amount() >= BIG) News.publish(server, name + " gets away", "For three days there was " + Money.text(b.amount()) + " on the head of " + name + ". Nobody earned it. " + name + " is said to be buying new shoes.", new ItemStack(Jobs.POSTER));
		}
		for (Bounty b : passed.back()) {
			Money.earn(server, b.payer(), b.amount(), Money.Source.REFUND, "Bounty returned: " + Players.name(server, b.target()));
			Notify.send(server, b.payer(), "bounties", "Your bounty comes back", Players.name(server, b.target()) + " was not here for " + Clock.text(Bounty.GIVE_BACK) + ".");
		}
	}

	// ---- the catch ----

	/** The game asks before it looks for a totem. Who holds one has not been caught yet. */
	private static boolean totem(ServerPlayer p, DamageSource source) {
		return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !CAUGHT.contains(p.getUUID()) && (p.getMainHandItem().has(DataComponents.DEATH_PROTECTION) || p.getOffhandItem().has(DataComponents.DEATH_PROTECTION));
	}

	/** Somebody is about to die. True if they were caught for a bounty and stay alive instead. */
	private static boolean caught(ServerPlayer target) {
		// A second blow in the same tick.
		if (CAUGHT.contains(target.getUUID())) { target.setHealth(target.getMaxHealth()); return true; }
		// The same answer as in the vanilla death message: also somebody who was pushed off a cliff was killed by the one who pushed.
		LivingEntity by = target.getKillCredit();
		if (!(by instanceof ServerPlayer hunter) || hunter == target || Away.is(target) || Away.is(hunter)) return false;
		MinecraftServer server = target.level().getServer();
		List<Bounty> earned = Bounty.earnedBy(all(server), target.getUUID(), hunter.getUUID());
		if (earned.isEmpty()) return false;
		long sum = Bounty.sum(earned);
		String name = target.getGameProfile().name(), who = hunter.getGameProfile().name();
		set(server, Bounty.without(all(server), earned));
		if (Bounty.on(all(server), target.getUUID()).isEmpty()) ended(server, target.getUUID(), new Ended(sum, who));
		rescue(target);
		ItemStack trophy = trophy(target.getGameProfile(), new Trophy(name, who, sum, Clock.now(server) / Clock.DAY + 1));
		Give.to(hunter, trophy);
		long got = Money.earn(server, hunter.getUUID(), sum, Money.Source.BOUNTY, "Caught " + name);
		title(hunter, "Caught!", Money.text(got) + " for " + name, 0xf0d48a);
		title(target, "Caught by " + who, "You keep everything you have", 0xe0705a);
		Notify.send(hunter, "bounties", Money.text(got) + " for " + name, got < sum ? "The bank kept " + Money.text(sum - got) + ". The trophy is yours." : "The trophy is yours. Hang it up at home!");
		Notify.send(target, "bounties", who + " caught you", "The bounty is over. You kept all your things and are back home.");
		// Everybody who is here, and who has paid for it also later.
		Set<UUID> told = new LinkedHashSet<>();
		server.getPlayerList().getPlayers().forEach(p -> told.add(p.getUUID()));
		earned.forEach(b -> told.add(b.payer()));
		told.removeAll(List.of(hunter.getUUID(), target.getUUID()));
		for (UUID other : told) Notify.send(server, other, "bounties", who + " caught " + name, Money.text(sum) + " have found a new owner.");
		News.publish(server, who + " catches " + name, Money.text(sum) + " were on the head of " + name + ". " + who + " has earned them, and has a new decoration for the living room.", trophy);
		target.level().sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + 1, target.getZ(), 40, .4, .7, .4, .04);
		target.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .8f, .7f);
		return true;
	}

	/** As after a respawn, only that they have kept everything. */
	private static void rescue(ServerPlayer p) {
		p.setHealth(p.getMaxHealth());
		p.removeAllEffects();
		p.clearFire();
		p.setTicksFrozen(0);
		p.setAirSupply(p.getMaxAirSupply());
		p.setArrowCount(0);
		p.getFoodData().setFoodLevel(20);
		p.getFoodData().setSaturation(5);
		p.resetFallDistance();
		CAUGHT.add(p.getUUID());
	}

	/** At the end of the tick: brings everybody who was caught to where they would wake up after a death. */
	static void bringHome(MinecraftServer server) {
		if (CAUGHT.isEmpty()) return;
		List<UUID> all = List.copyOf(CAUGHT);
		CAUGHT.clear();
		for (UUID id : all) {
			ServerPlayer p = Players.online(server, id);
			if (p == null || p.isRemoved()) continue;
			if (p.containerMenu != p.inventoryMenu) p.closeContainer();
			p.stopFallFlying();
			p.setHealth(p.getMaxHealth());
			p.clearFire();
			TeleportTransition home = p.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING);
			// Their bed is gone: the game forgets it, too, when somebody respawns.
			if (home.missingRespawnBlock()) p.setRespawnPosition(null, false);
			p.teleport(home);
			Homes.wakeUp(p);
			p.resetFallDistance();
			// As long as after a real respawn.
			p.invulnerableTime = 60;
		}
	}

	public static ItemStack trophy(GameProfile who, Trophy story) {
		ItemStack stack = new ItemStack(Jobs.TROPHY_ITEM);
		stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(who));
		stack.set(Jobs.TROPHY_STORY, story);
		return stack;
	}

	private static void title(ServerPlayer p, String big, String small, int color) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 60, 15));
		p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(small)));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(big).withColor(color)));
	}

	// ---- what others see ----

	/** Rounded up, so that the state does not change every second. */
	static long minutes(long ticks) { return (ticks + Clock.MINUTE - 1) / Clock.MINUTE * Clock.MINUTE; }

	private static List<UUID> byMoney(MinecraftServer server) {
		return all(server).stream().map(Bounty::target).distinct().sorted(Comparator.comparingLong((UUID u) -> -Bounty.sum(Bounty.on(all(server), u)))).toList();
	}

	static JobsNet.Heads heads(ServerPlayer reader) {
		MinecraftServer server = reader.level().getServer();
		UUID me = reader.getUUID();
		List<JobsNet.Wanted> wanted = byMoney(server).stream().map(u -> new JobsNet.Wanted(u, Players.name(server, u), Players.online(server, u) != null, Bounty.on(all(server), u).stream().map(b -> {
			boolean mine = b.payer().equals(me), told = !b.secret() || mine || b.known() && u.equals(me);
			return new JobsNet.Line(b.id(), b.amount(), told ? Players.name(server, b.payer()) : "", mine, minutes(b.left()), !told && u.equals(me) ? b.price() : 0);
		}).toList())).toList();
		List<JobsNet.Person> people = Players.all(server).entrySet().stream().filter(e -> !e.getKey().equals(me)).map(e -> new JobsNet.Person(e.getKey(), e.getValue(), Players.online(server, e.getKey()) != null))
			.sorted(Comparator.comparing((JobsNet.Person x) -> !x.here()).thenComparing(x -> x.name().toLowerCase(java.util.Locale.ROOT))).toList();
		return new JobsNet.Heads(wanted, people, Money.balance(server, me));
	}

	public static boolean wanted(MinecraftServer server, UUID who) { return !Bounty.on(all(server), who).isEmpty(); }

	/** What a poster shows now. @param pinned empty = the one with the most money on their head */
	static PosterBlockEntity.Face face(MinecraftServer server, Optional<UUID> pinned) {
		UUID who = pinned.orElseGet(() -> byMoney(server).stream().findFirst().orElse(null));
		if (who == null) return PosterBlockEntity.Face.NOBODY;
		String name = Players.name(server, who);
		List<Bounty> on = Bounty.on(all(server), who);
		if (!on.isEmpty()) return new PosterBlockEntity.Face(Optional.of(who), name, Bounty.sum(on), minutes(on.stream().mapToLong(Bounty::left).max().orElse(0)), false, "");
		Ended e = BOOKS.get(server).ended.get(who);
		return e == null ? PosterBlockEntity.Face.NOBODY : new PosterBlockEntity.Face(Optional.of(who), name, e.sum, 0, true, e.by);
	}
}
