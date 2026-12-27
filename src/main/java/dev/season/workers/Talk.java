package dev.season.workers;

import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Players;
import dev.season.api.Prices;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Talking to somebody who works: what they cost, the haggling, the handshake. The player's game only says what was clicked; every price is worked out here. */
public final class Talk {
	public enum Kind { NONE, DIG, GOODS }
	/** FREE = asks for work, OTHER = works for somebody else, DIGGING and FETCHING = works for you, REFUSES = is offended. */
	public enum Status { FREE, OTHER, DIGGING, FETCHING, REFUSES }
	/** COME = comes along, STAY = lives here from now on, BACK = goes back to the village. */
	public enum What { STICK, STOP, BYE, COME, STAY, BACK }

	/** What the player wants. {@code up} and {@code down} make the marked box higher and deeper; below 0 = as it is on the stick. */
	public record Wish(Kind kind, int goods, int stacks, Pace pace, int up, int down) {
		public static final Wish NONE = new Wish(Kind.NONE, 0, 1, Pace.NORMAL, -1, -1);
		static final StreamCodec<RegistryFriendlyByteBuf, Wish> CODEC = StreamCodec.of((b, w) -> { b.writeEnum(w.kind); b.writeVarInt(w.goods); b.writeVarInt(w.stacks); b.writeEnum(w.pace); b.writeVarInt(w.up + 1); b.writeVarInt(w.down + 1); },
			b -> new Wish(b.readEnum(Kind.class), b.readVarInt(), b.readVarInt(), b.readEnum(Pace.class), b.readVarInt() - 1, b.readVarInt() - 1));

		/** Nothing a changed game sends may lead outside the lists. */
		Wish safe() { return new Wish(kind, Math.clamp(goods, 0, Goods.ALL.size() - 1), Math.clamp(stacks, 1, Goods.MOST_STACKS), pace, Math.clamp(up, -1, Box.LONGEST), Math.clamp(down, -1, Box.LONGEST)); }
	}

	public record Ask(UUID worker, Wish wish) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = Net.type("workers_ask");
		static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, m) -> { b.writeUUID(m.worker); Wish.CODEC.encode(b, m.wish); }, b -> new Ask(b.readUUID(), Wish.CODEC.decode(b)));
		@Override public Type<Ask> type() { return TYPE; }
	}

	public record Push(UUID worker, Haggle.Move move, Wish wish) implements CustomPacketPayload {
		public static final Type<Push> TYPE = Net.type("workers_push");
		static final StreamCodec<RegistryFriendlyByteBuf, Push> CODEC = StreamCodec.of((b, m) -> { b.writeUUID(m.worker); b.writeEnum(m.move); Wish.CODEC.encode(b, m.wish); }, b -> new Push(b.readUUID(), b.readEnum(Haggle.Move.class), Wish.CODEC.decode(b)));
		@Override public Type<Push> type() { return TYPE; }
	}

	/** @param seen the price on the player's screen; if it is dearer by now they are asked again */
	public record Deal(UUID worker, Wish wish, long seen) implements CustomPacketPayload {
		public static final Type<Deal> TYPE = Net.type("workers_deal");
		static final StreamCodec<RegistryFriendlyByteBuf, Deal> CODEC = StreamCodec.of((b, m) -> { b.writeUUID(m.worker); Wish.CODEC.encode(b, m.wish); b.writeVarLong(m.seen); }, b -> new Deal(b.readUUID(), Wish.CODEC.decode(b), b.readVarLong()));
		@Override public Type<Deal> type() { return TYPE; }
	}

	public record Do(UUID worker, What what) implements CustomPacketPayload {
		public static final Type<Do> TYPE = Net.type("workers_do");
		static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.of((b, m) -> { b.writeUUID(m.worker); b.writeEnum(m.what); }, b -> new Do(b.readUUID(), b.readEnum(What.class)));
		@Override public Type<Do> type() { return TYPE; }
	}

	/** The menu closes: they walked off, or it is too far to talk. */
	public record Closed(UUID worker) implements CustomPacketPayload {
		public static final Type<Closed> TYPE = Net.type("workers_closed");
		static final StreamCodec<RegistryFriendlyByteBuf, Closed> CODEC = StreamCodec.of((b, m) -> b.writeUUID(m.worker), b -> new Closed(b.readUUID()));
		@Override public Type<Closed> type() { return TYPE; }
	}

	/** Some words beside the marking stick for a few seconds. */
	public record Hint(String text) implements CustomPacketPayload {
		public static final Type<Hint> TYPE = Net.type("workers_hint");
		static final StreamCodec<RegistryFriendlyByteBuf, Hint> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Hint::text, Hint::new);
		@Override public Type<Hint> type() { return TYPE; }
	}

	public record Kinds(Item item, int count) {}
	/** The marked hole. @param counting they are still looking at it @param left blocks they leave alone @param foreign blocks on somebody else's land @param chest a few words about where things go */
	public record Hole(int w, int h, int d, int up, int down, boolean counting, int blocks, List<Kinds> kinds, int left, int foreign) {}

	/**
	 * All the menu shows.
	 * @param open opens the menu; else it is only brought up to date @param price what they ask now, 0 = no price yet @param full the price before haggling @param problem why there is no deal, or empty @param over nothing more to haggle
	 * @param perStack what a stack of each of the {@link Goods} costs at normal pace, before haggling @param about a few words on the job that runs, and {@code progress} from 0 to 1
	 * @param come,stay,back which of the three this player can tell them now @param tie who they are with, or why they cannot come along, or empty
	 */
	public record View(UUID worker, String name, Trade trade, Mood mood, String line, Status status, boolean open, int deals, boolean stick, String chest, long balance, String about, float progress,
		Wish wish, Optional<Hole> hole, long price, long full, long ticks, String problem, boolean over, List<Long> perStack, boolean come, boolean stay, boolean back, String tie) implements CustomPacketPayload {
		public static final Type<View> TYPE = Net.type("workers_view");
		private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);
		static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
			b.writeUUID(v.worker); b.writeUtf(v.name); b.writeEnum(v.trade); b.writeEnum(v.mood); b.writeUtf(v.line); b.writeEnum(v.status); b.writeBoolean(v.open); b.writeVarInt(v.deals); b.writeBoolean(v.stick); b.writeUtf(v.chest);
			b.writeVarLong(v.balance); b.writeUtf(v.about); b.writeFloat(v.progress); Wish.CODEC.encode(b, v.wish);
			b.writeBoolean(v.hole.isPresent());
			v.hole.ifPresent(h -> {
				b.writeVarInt(h.w); b.writeVarInt(h.h); b.writeVarInt(h.d); b.writeVarInt(h.up); b.writeVarInt(h.down); b.writeBoolean(h.counting); b.writeVarInt(h.blocks); b.writeVarInt(h.left); b.writeVarInt(h.foreign);
				b.writeVarInt(h.kinds.size());
				for (Kinds k : h.kinds) { ITEM.encode(b, k.item); b.writeVarInt(k.count); }
			});
			b.writeVarLong(v.price); b.writeVarLong(v.full); b.writeVarLong(v.ticks); b.writeUtf(v.problem); b.writeBoolean(v.over);
			b.writeVarInt(v.perStack.size());
			for (long l : v.perStack) b.writeVarLong(l);
			b.writeBoolean(v.come); b.writeBoolean(v.stay); b.writeBoolean(v.back); b.writeUtf(v.tie);
		}, b -> {
			UUID worker = b.readUUID(); String name = b.readUtf(); Trade trade = b.readEnum(Trade.class); Mood mood = b.readEnum(Mood.class); String line = b.readUtf(); Status status = b.readEnum(Status.class); boolean open = b.readBoolean();
			int deals = b.readVarInt(); boolean stick = b.readBoolean(); String chest = b.readUtf(); long balance = b.readVarLong(); String about = b.readUtf(); float progress = b.readFloat(); Wish wish = Wish.CODEC.decode(b);
			Optional<Hole> hole = Optional.empty();
			if (b.readBoolean()) {
				int w = b.readVarInt(), h = b.readVarInt(), d = b.readVarInt(), up = b.readVarInt(), down = b.readVarInt(); boolean counting = b.readBoolean(); int blocks = b.readVarInt(), left = b.readVarInt(), foreign = b.readVarInt();
				List<Kinds> kinds = new ArrayList<>();
				for (int i = b.readVarInt(); i > 0; i--) { Item item = ITEM.decode(b); kinds.add(new Kinds(item, b.readVarInt())); }
				hole = Optional.of(new Hole(w, h, d, up, down, counting, blocks, List.copyOf(kinds), left, foreign));
			}
			long price = b.readVarLong(), full = b.readVarLong(), ticks = b.readVarLong(); String problem = b.readUtf(); boolean over = b.readBoolean();
			List<Long> perStack = new ArrayList<>();
			for (int i = b.readVarInt(); i > 0; i--) perStack.add(b.readVarLong());
			return new View(worker, name, trade, mood, line, status, open, deals, stick, chest, balance, about, progress, wish, hole, price, full, ticks, problem, over, List.copyOf(perStack), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readUtf());
		});
		@Override public Type<View> type() { return TYPE; }
	}

	/** Who a player talks to, and what was said last. */
	private static final class Chat {
		final UUID worker;
		/** With the stick, from anywhere. They stay where they are, and maybe nobody is there to see them. */
		final boolean afar;
		/** What the menu showed last. */
		Status shown;
		Wish wish = Wish.NONE;
		String line = "";
		Mood mood = Mood.CALM;
		/** The hand is out, but the hole has to be looked at once more first. */
		Deal shake;
		int stickAt = -200;
		Chat(UUID worker, boolean afar) { this.worker = worker; this.afar = afar; }
	}

	/** What somebody found out about a marked hole. {@code found} is empty while the chunks are being loaded. */
	private static final class Look { final Plan plan; final Box box; Survey found; int at; Look(Plan plan, Box box, int at) { this.plan = plan; this.box = box; this.at = at; } }

	private static final Map<UUID, Chat> CHATS = new HashMap<>();
	private static final Map<UUID, Look> LOOKS = new HashMap<>();
	private static final Random RANDOM = new Random();

	private Talk() {}

	static void init() {
		Net.toClient(View.TYPE, View.CODEC);
		Net.toClient(Closed.TYPE, Closed.CODEC);
		Net.toClient(Hint.TYPE, Hint.CODEC);
		Net.toServer(Ask.TYPE, Ask.CODEC, Talk::on);
		Net.toServer(Push.TYPE, Push.CODEC, Talk::on);
		Net.toServer(Deal.TYPE, Deal.CODEC, Talk::on);
		Net.toServer(Do.TYPE, Do.CODEC, Talk::on);
	}

	public static void on(Ask m, ServerPlayer player) { Chat c = chat(player, m.worker); if (c != null) ask(player, c, m.wish.safe()); }
	public static void on(Push m, ServerPlayer player) { Chat c = chat(player, m.worker); if (c != null) push(player, c, m.move, m.wish.safe()); }
	public static void on(Deal m, ServerPlayer player) { Chat c = chat(player, m.worker); if (c != null) deal(player, c, m.wish.safe(), m.seen); }
	public static void on(Do m, ServerPlayer player) {
		if (m.what == What.BYE) { if (with(player, m.worker)) CHATS.remove(player.getUUID()); return; }
		Chat c = chat(player, m.worker);
		if (c != null) act(player, c, m.what);
	}

	static void forget() { CHATS.clear(); LOOKS.clear(); }
	static void hint(ServerPlayer player, String text) { Net.send(player, new Hint(text)); }
	static boolean with(ServerPlayer player, UUID worker) { Chat c = CHATS.get(player.getUUID()); return c != null && c.worker.equals(worker); }

	static void close(ServerPlayer player, UUID worker) { if (with(player, worker)) { CHATS.remove(player.getUUID()); Net.send(player, new Closed(worker)); } }

	/** Whether they can still hear each other. */
	private static boolean near(ServerPlayer player, Chat c) {
		if (!player.isAlive() || player.isSpectator() || Away.is(player)) return false;
		if (c.afar) return MarkingStick.has(player, c.worker);
		Worker b = Crew.body(c.worker);
		return b != null && b.level() == player.level() && b.distanceToSqr(player) < 10 * 10;
	}

	/** A sound of theirs. From afar it comes out of the stick. */
	private static void voice(ServerPlayer player, Chat c, SoundEvent what, float pitch) {
		Entity from = c.afar || Crew.body(c.worker) == null ? player : Crew.body(c.worker);
		from.level().playSound(null, from.getX(), from.getY(), from.getZ(), what, SoundSource.NEUTRAL, c.afar ? 0.4f : 0.75f, pitch);
	}

	/** The talk a message belongs to, or null if there is none or it has got too far for talking. */
	private static Chat chat(ServerPlayer player, UUID worker) {
		Chat c = CHATS.get(player.getUUID());
		if (c == null || !c.worker.equals(worker) || Crew.person(player.level().getServer(), worker) == null) return null;
		if (!near(player, c)) { close(player, worker); return null; }
		return c;
	}

	// ---- what the player does ----

	/** Right-click on somebody. */
	public static void open(ServerPlayer player, Worker body) {
		Person p = Crew.person(player.level().getServer(), body.person);
		if (p != null && !player.isSpectator() && !Away.is(player)) begin(player, p, false);
	}

	/** Right-click into the sky with the stick. Returns what to tell the player if there is no talk, else an empty text. */
	static String call(ServerPlayer player, UUID worker) {
		Person p = Crew.person(player.level().getServer(), worker);
		long now = now(player);
		if (p == null) return "Nobody answers. Get a stick from somebody in a village.";
		if (p.lostUntil() > now) return p.name() + " is not well. Try again in " + Clock.text(p.lostUntil() - now) + ".";
		if (status(p, player) == Status.REFUSES) return p.name() + " does not answer. Still angry, for " + Clock.text(p.customer(player.getUUID()).doneUntil() - now) + ".";
		begin(player, p, true);
		return "";
	}

	private static void begin(ServerPlayer player, Person p, boolean afar) {
		Chat c = new Chat(p.id(), afar);
		CHATS.put(player.getUUID(), c);
		LOOKS.remove(player.getUUID());
		String name = player.getGameProfile().name();
		Status s = status(p, player);
		c.mood = s == Status.REFUSES ? Mood.ANGRY : p.haggle(player.getUUID(), now(player)).mood();
		say(c, switch (s) {
			case REFUSES -> Lines.When.REFUSES;
			case OTHER -> Lines.When.BUSY;
			case DIGGING -> Lines.When.WORKING;
			case FETCHING -> Lines.When.FETCHING;
			case FREE -> p.onTheWay() ? Lines.When.ON_THE_WAY : afar ? Lines.When.CALLED : p.customer(player.getUUID()).deals() > 0 ? Lines.When.HELLO_FRIEND : Lines.When.HELLO;
		}, s == Status.OTHER ? Players.name(player.level().getServer(), p.job().map(Job::customer).orElseGet(() -> p.guest().orElseThrow().host())) : name);
		if (s == Status.REFUSES) voice(player, c, SoundEvents.VILLAGER_NO, 0.9f); else voice(player, c, SoundEvents.VILLAGER_AMBIENT, 0.85f + RANDOM.nextFloat() * 0.2f);
		show(player, c, true);
	}

	private static void ask(ServerPlayer player, Chat c, Wish wish) {
		boolean other = wish.kind != c.wish.kind, goods = wish.kind == Kind.GOODS && wish.goods != c.wish.goods;
		c.wish = wish;
		Person p = person(player, c);
		if (status(p, player) == Status.FREE) {
			c.mood = p.haggle(player.getUUID(), now(player)).mood();
			if (other && wish.kind == Kind.DIG) say(c, plan(player, p).filter(Plan::complete).isPresent() ? Lines.When.SIDE_DIG : Lines.When.ASK_CORNERS, "");
			else if (other && wish.kind == Kind.GOODS) say(c, Lines.When.SIDE_GOODS, "");
			else if (goods) say(c, Lines.When.OFFER, "");
			if (wish.kind == Kind.DIG && (wish.up >= 0 || wish.down >= 0)) resize(player, p, wish);
		}
		show(player, c, false);
	}

	/** The arrows for height and depth change the plan on the stick, so the glowing box shows it at once. */
	private static void resize(ServerPlayer player, Person p, Wish w) {
		ItemStack stick = MarkingStick.find(player, p.id());
		Plan plan = MarkingStick.plan(stick);
		Box b = plan.corners().orElse(null);
		if (b == null) return;
		int[] more = Box.room(b.h(), w.up < 0 ? plan.up() : w.up, w.down < 0 ? plan.down() : w.down);
		if (more[0] != plan.up() || more[1] != plan.down()) stick.set(Workers.PLAN, plan.tall(more[0], more[1]));
	}

	private static void push(ServerPlayer player, Chat c, Haggle.Move move, Wish wish) {
		c.wish = wish;
		Person p = person(player, c);
		long now = now(player);
		Offer o = offer(player, p, wish, false);
		if (status(p, player) != Status.FREE || o.quote == null || !o.problem.isEmpty()) { show(player, c, false); return; }
		Haggle.Answer a = p.haggle(player.getUUID(), now).push(move, o.quote.floor(), RANDOM, now);
		Person.Customer old = p.customer(player.getUUID());
		boolean done = a.reply() == Haggle.Reply.DONE;
		Crew.save(player.level().getServer(), p.with(player.getUUID(), new Person.Customer(old.deals(), done ? Optional.empty() : Optional.of(a.next()), done ? now + Haggle.DONE_FOR : old.doneUntil())));
		c.mood = a.next().mood();
		say(c, Lines.When.valueOf(a.reply().name()), "");
		Worker body = Crew.body(p.id());
		if (body != null) body.face(a.next().mood(), 100);
		switch (a.reply()) {
			case LOWER, LAST_YES, LAUGHED_LOWER -> voice(player, c, SoundEvents.VILLAGER_YES, 1.05f);
			case ANGRY, DONE -> { voice(player, c, SoundEvents.VILLAGER_NO, 0.7f); if (body != null) body.steam(); }
			default -> voice(player, c, SoundEvents.VILLAGER_NO, 1);
		}
		show(player, c, false);
	}

	private static void deal(ServerPlayer player, Chat c, Wish wish, long seen) {
		c.wish = wish;
		MinecraftServer server = player.level().getServer();
		Person p = person(player, c);
		long now = now(player);
		if (status(p, player) != Status.FREE) { show(player, c, false); return; }
		Offer o = offer(player, p, wish, true);
		if (o.look != null && o.look.found == null) { c.shake = new Deal(c.worker, wish, seen); show(player, c, false); return; }
		if (o.quote == null || !o.problem.isEmpty()) { show(player, c, false); return; }
		long price = o.quote.at(p.haggle(player.getUUID(), now).share());
		if (price > seen) { say(c, Lines.When.CHANGED, ""); show(player, c, false); return; }
		Worker body = Crew.body(p.id());
		ItemStack stick = MarkingStick.find(player, p.id());
		Plan plan = MarkingStick.plan(stick);
		Job job;
		if (wish.kind == Kind.DIG) {
			Optional<BlockPos> chest = plan.chest().filter(x -> Digging.away(o.look.box, net.minecraft.world.phys.Vec3.atCenterOf(x)) <= Digging.CHEST_FAR);
			job = new Job(player.getUUID(), price, wish.pace, plan.dim().orElseThrow(), player.blockPosition(), chest, Optional.of(Job.Dig.start(o.look.box, o.look.found.effort(), o.look.found.blocks())), Optional.empty(), List.of());
		} else {
			job = new Job(player.getUUID(), price, wish.pace, p.home().dimension(), p.home().pos(), Optional.empty(), Optional.empty(), Optional.of(new Job.Errand(Goods.ALL.get(wish.goods).id(), count(wish), now, now + o.ticks, false)), List.of());
		}
		// The money goes and the job is there, both or none of it.
		if (!Money.spend(server, player.getUUID(), price, p.name() + (wish.kind == Kind.DIG ? ": digging" : ": " + Errands.title(job.errand().orElseThrow())))) { say(c, Lines.When.NO_MONEY, ""); voice(player, c, SoundEvents.VILLAGER_NO, 1); show(player, c, false); return; }
		Person.Customer old = p.customer(player.getUUID());
		Crew.save(server, p.with(player.getUUID(), new Person.Customer(old.deals(), Optional.empty(), old.doneUntil())).with(job));
		if (wish.kind == Kind.DIG && !stick.isEmpty()) stick.set(Workers.PLAN, plan.withoutCorners().of(p.id(), p.name()));
		c.mood = Mood.HAPPY;
		say(c, wish.kind == Kind.DIG ? Lines.When.DEAL : Lines.When.DEAL_GOODS, "");
		voice(player, c, SoundEvents.VILLAGER_YES, 1.1f);
		// With goods to get they stay where they are. To a hole they walk, see Digging.
		if (body != null) { body.face(Mood.HAPPY, 200); body.act(Worker.Act.STAND); }
		show(player, c, false);
	}

	private static void act(ServerPlayer player, Chat c, What what) {
		MinecraftServer server = player.level().getServer();
		Person p = person(player, c);
		Status s = status(p, player);
		switch (what) {
			case STICK -> {
				if (s == Status.REFUSES) break;
				ItemStack stick = MarkingStick.find(player, p.id());
				// With full pockets it falls down, and nobody carves a hundred sticks.
				if (stick.isEmpty() && server.getTickCount() - c.stickAt < 100) break;
				c.stickAt = server.getTickCount();
				if (stick.isEmpty()) Give.to(player, MarkingStick.of(p)); else stick.set(Workers.PLAN, MarkingStick.plan(stick).of(p.id(), p.name()));
				say(c, Lines.When.STICK, "");
				if (!c.afar) Crew.body(p.id()).swing(InteractionHand.MAIN_HAND);
			}
			case STOP -> { if (s == Status.DIGGING) { Crew.stop(server, p, p.name() + " stopped digging"); say(c, Lines.When.STOPPED, ""); } }
			case BYE -> {}
			case COME -> { if (can(player, c, p, Guest.Step.COME) == Guest.Can.YES) { Crew.come(player, p, Crew.body(p.id())); c.mood = Mood.HAPPY; say(c, Lines.When.COMES, ""); voice(player, c, SoundEvents.VILLAGER_YES, 1); } }
			case STAY -> {
				if (can(player, c, p, Guest.Step.STAY) != Guest.Can.YES) break;
				boolean stays = Crew.stay(player, p, Crew.body(p.id()));
				say(c, stays ? Lines.When.STAYS : Lines.When.NOT_HERE, "");
				voice(player, c, stays ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO, 1);
			}
			case BACK -> { if (can(player, c, p, Guest.Step.BACK) == Guest.Can.YES) { Crew.back(server, p); say(c, Lines.When.GOES_BACK, ""); voice(player, c, SoundEvents.VILLAGER_YES, 0.9f); } }
		}
		show(player, c, false);
	}

	private static Guest.Can can(ServerPlayer player, Chat c, Person p, Guest.Step step) { return Guest.can(step, p, player.getUUID(), Crew.guests(player.level().getServer(), player.getUUID(), p.id()), !c.afar && Crew.body(p.id()) != null, now(player)); }

	/** Who they are with, or why they do not come along. */
	private static String tie(ServerPlayer player, Person p, Guest.Can come) {
		Guest g = p.guest().orElse(null);
		if (g == null) return come == Guest.Can.FULL ? "You have " + Guest.MOST + " helpers already, and that is plenty for one home. Send one back first." : "";
		if (!g.host().equals(player.getUUID())) return "Lives with " + Players.name(player.level().getServer(), g.host()) + ", and works for everybody.";
		return g.lives() ? "Lives with you." : "On the way with you. Where you say \"Stay here\", " + p.name() + " will live.";
	}

	// ---- what they answer ----

	private static long now(ServerPlayer player) { return Clock.now(player.level().getServer()); }
	private static Person person(ServerPlayer player, Chat c) { return Crew.person(player.level().getServer(), c.worker); }
	private static void say(Chat c, Lines.When when, String name) { c.line = Lines.say(when, RANDOM, name); }
	private static Optional<Plan> plan(ServerPlayer player, Person p) { ItemStack s = MarkingStick.find(player, p.id()); return s.isEmpty() ? Optional.empty() : Optional.of(MarkingStick.plan(s)); }
	private static int count(Wish w) { return w.stacks * new ItemStack(Rules.item(Goods.ALL.get(w.goods))).getMaxStackSize(); }

	static Status status(Person p, ServerPlayer player) {
		if (p.job().isPresent()) {
			Job j = p.job().get();
			return !j.customer().equals(player.getUUID()) ? Status.OTHER : j.dig().isPresent() ? Status.DIGGING : Status.FETCHING;
		}
		// On the way with somebody else.
		if (p.onTheWay() && !p.guest().orElseThrow().host().equals(player.getUUID())) return Status.OTHER;
		return p.refuses(player.getUUID(), now(player)) ? Status.REFUSES : Status.FREE;
	}

	/** @param quote null while there is nothing to put a price on */
	private record Offer(Wages.Quote quote, long ticks, String problem, Look look) {}

	/** What a piece brings at the bank: the usual price or the one of the moment, whichever is higher. */
	static double worth(MinecraftServer server, Item item) { return Math.max(Prices.base(item), Prices.now(server, item)); }
	static double worth(MinecraftServer server, Goods g) { double bank = worth(server, Rules.item(g)); return bank > 0 ? bank : g.worth(); }

	/** @param fresh count the hole again: the deal is made with the world as it is now */
	private static Offer offer(ServerPlayer player, Person p, Wish w, boolean fresh) {
		MinecraftServer server = player.level().getServer();
		if (w.kind == Kind.GOODS) {
			Goods g = Goods.ALL.get(w.goods);
			return new Offer(Wages.goods(worth(server, g), count(w), w.pace, g.group().lovedBy == p.trade()), Wages.goodsTicks(g.seconds(), count(w), w.pace), "", null);
		}
		if (w.kind != Kind.DIG) return new Offer(null, 0, "", null);
		Plan plan = plan(player, p).orElse(Plan.EMPTY);
		ServerLevel level = plan.complete() ? server.getLevel(plan.dim().get()) : null;
		if (level == null) { LOOKS.remove(player.getUUID()); return new Offer(null, 0, "", null); }
		Look look = LOOKS.get(player.getUUID());
		int t = server.getTickCount();
		if (look == null || !look.plan.equals(plan)) {
			Box box = plan.box(level).orElseThrow();
			// Nobody can mark this with the stick, only with a changed game.
			if (!box.fits()) return new Offer(null, 0, "Too big to see the other end", null);
			LOOKS.put(player.getUUID(), look = new Look(plan, box, t));
		}
		if (fresh && look.found != null && t != look.at) { look.found = Survey.ready(level, look.box) ? Survey.count(level, look.box, player.getUUID()) : null; look.at = t; }
		if (look.found == null) return new Offer(null, 0, "", look);
		Survey s = look.found;
		long ticks = Math.round(s.ticks() * w.pace.time);
		return new Offer(Wages.dig(s.effort(), s.worth(), w.pace, p.trade() == Trade.MINER), ticks, s.blocks() == 0 ? "Nothing to dig in there" : ticks > Wages.LONGEST ? "Takes longer than 10 game days" : "", look);
	}

	private static void show(ServerPlayer player, Chat c, boolean open) {
		MinecraftServer server = player.level().getServer();
		Person p = person(player, c);
		if (p == null) return;
		long now = now(player);
		Status s = c.shown = status(p, player);
		Offer o = s == Status.FREE ? offer(player, p, c.wish, false) : new Offer(null, 0, "", null);
		Haggle h = p.haggle(player.getUUID(), now);
		Plan plan = plan(player, p).orElse(null);
		Optional<Hole> hole = o.look == null ? Optional.empty() : Optional.of(hole(o.look));
		String about = "", chest = "";
		float progress = 0;
		if (s == Status.DIGGING) { Job j = p.job().get(); about = Digging.words(j); progress = (float) j.dig().get().share(); }
		else if (s == Status.FETCHING) { Job.Errand e = p.job().flatMap(Job::errand).orElseThrow(); about = Errands.words(e, now); progress = (float) e.share(now); }
		else if (s == Status.OTHER && p.job().isEmpty()) about = "On the way with " + Players.name(server, p.guest().orElseThrow().host()) + ".";
		else if (s == Status.OTHER) { Job j = p.job().get(); about = "Works for " + Players.name(server, j.customer()) + ": " + j.errand().map(e -> Errands.words(e, now)).orElseGet(() -> Digging.words(j)); }
		else if (s == Status.REFUSES) about = "Talks to you again in " + Clock.text(p.customer(player.getUUID()).doneUntil() - now);
		if (plan != null && plan.chest().isPresent()) {
			BlockPos at = plan.chest().get();
			chest = o.look != null && Digging.away(o.look.box, net.minecraft.world.phys.Vec3.atCenterOf(at)) > Digging.CHEST_FAR ? "far" : "chest";
		}
		List<Long> perStack = c.wish.kind != Kind.GOODS || s != Status.FREE ? List.of() : Goods.ALL.stream().map(g -> Wages.goods(worth(server, g), new ItemStack(Rules.item(g)).getMaxStackSize(), Pace.NORMAL, g.group().lovedBy == p.trade()).ask()).toList();
		boolean priced = o.quote != null && o.problem.isEmpty();
		Guest.Can come = can(player, c, p, Guest.Step.COME);
		Net.send(player, new View(p.id(), p.name(), p.trade(), c.mood, c.line, s, open, p.customer(player.getUUID()).deals(), plan != null, chest, Money.balance(server, player.getUUID()), about, progress, c.wish, hole,
			priced ? o.quote.at(h.share()) : 0, priced ? o.quote.ask() : 0, o.ticks, o.problem, h.over(), perStack,
			come == Guest.Can.YES, can(player, c, p, Guest.Step.STAY) == Guest.Can.YES, can(player, c, p, Guest.Step.BACK) == Guest.Can.YES, tie(player, p, come)));
	}

	private static Hole hole(Look l) {
		Survey s = l.found;
		return new Hole(l.box.w(), l.box.h(), l.box.d(), l.plan.up(), l.plan.down(), s == null, s == null ? 0 : s.blocks(), s == null ? List.of() : s.kinds().stream().map(k -> new Kinds(k.item(), k.count())).toList(), s == null ? 0 : s.left(), s == null ? 0 : s.foreign());
	}

	// ---- time ----

	static void tick(MinecraftServer server) {
		int t = server.getTickCount();
		for (Map.Entry<UUID, Chat> e : CHATS.entrySet()) {
			ServerPlayer player = Players.online(server, e.getKey());
			Worker b = Crew.body(e.getValue().worker);
			if (player != null && b != null && !e.getValue().afar && (b.idle || Crew.person(server, e.getValue().worker) instanceof Person p && p.onTheWay() && p.job().filter(j -> j.dig().isPresent()).isEmpty())) b.listen(player);
		}
		boolean counted = false;
		for (Map.Entry<UUID, Look> e : List.copyOf(LOOKS.entrySet())) {
			ServerPlayer player = Players.online(server, e.getKey());
			Look l = e.getValue();
			if (player == null || !CHATS.containsKey(e.getKey())) { LOOKS.remove(e.getKey()); continue; }
			ServerLevel level = server.getLevel(l.plan.dim().orElseThrow());
			// One hole per tick, so that nobody makes the server stutter by asking again and again.
			if (l.found != null || counted || level == null || !Survey.ready(level, l.box)) continue;
			l.found = Survey.count(level, l.box, e.getKey());
			l.at = t;
			counted = true;
			Chat c = CHATS.get(e.getKey());
			if (l.found.blocks() == 0) say(c, l.found.left() > 0 ? Lines.When.TREASURE : Lines.When.NOTHING, "");
			else if (l.found.ticks() * c.wish.pace.time > Wages.LONGEST) say(c, Lines.When.TOO_LONG, "");
			else if (c.shake == null) say(c, Lines.When.OFFER, "");
			Deal shake = c.shake;
			c.shake = null;
			if (shake != null && shake.wish.equals(c.wish) && near(player, c)) deal(player, c, shake.wish, shake.seen); else show(player, c, false);
		}
		if (t % 20 != 0) return;
		for (Map.Entry<UUID, Chat> e : List.copyOf(CHATS.entrySet())) {
			ServerPlayer player = Players.online(server, e.getKey());
			Person p = Crew.person(server, e.getValue().worker);
			if (player == null || p == null) { CHATS.remove(e.getKey()); continue; }
			Chat c = e.getValue();
			if (!near(player, c)) { close(player, p.id()); continue; }
			Status s = status(p, player);
			if (c.shown == Status.FETCHING && s == Status.FREE) { say(c, Lines.When.HERE, ""); c.mood = Mood.HAPPY; }
			if (p.job().isPresent() || s != c.shown) show(player, c, false);
		}
	}
}
