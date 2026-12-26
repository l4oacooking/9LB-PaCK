package dev.season.events;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Net;
import dev.season.api.Notify;
import dev.season.api.Players;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Surprises in the real world, and the newspaper that writes about everything. */
public final class Events implements ModInitializer {
	public static final DataComponentType<Long> DOLLARS = Season.component("events_dollars", Codec.LONG, ByteBufCodecs.VAR_LONG);
	public static final DataComponentType<MoneyBagItem.Bag> BAG_DATA = Season.component("events_bag", MoneyBagItem.Bag.CODEC, MoneyBagItem.Bag.STREAM);
	public static final PurseItem PURSE = Season.hiddenItem("events_purse", PurseItem::new, new Item.Properties().stacksTo(1));
	public static final MoneyBagItem BAG = Season.hiddenItem("events_money_bag", MoneyBagItem::new, new Item.Properties().stacksTo(1).fireResistant());
	public static final EntityType<CrateEntity> CRATE = Season.entity("events_crate", EntityType.Builder.<CrateEntity>of(CrateEntity::new, MobCategory.MISC).sized(1.75f, 1.25f).noSave().noSummon().fireImmune().noLootTable().clientTrackingRange(10).updateInterval(4));
	public static final EntityType<CartEntity> CART = Season.entity("events_cart", EntityType.Builder.<CartEntity>of(CartEntity::new, MobCategory.MISC).sized(2.4f, 2.5f).noSave().noSummon().fireImmune().noLootTable().clientTrackingRange(8).updateInterval(2));
	/** Comes before everybody else who has a say in whether somebody dies. The part {@code jobs} may still save them, and then nobody after it would be asked. */
	static final Identifier FIRST = Season.id("events_first");
	/** Keeps the land of a possible place for three seconds, long enough to look at it. */
	static final TicketType LOOK = Registry.register(BuiltInRegistries.TICKET_TYPE, Season.id("events_look"), new TicketType(60, TicketType.FLAG_LOADING));

	/** A line in a list of the best. */
	public record Rank(UUID who, String name, String value) {
		static final StreamCodec<RegistryFriendlyByteBuf, Rank> STREAM = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Rank::who, ByteBufCodecs.STRING_UTF8, Rank::name, ByteBufCodecs.STRING_UTF8, Rank::value, Rank::new);
	}

	/**
	 * What is going on right now.
	 * @param kind crash, cart, fishing, moon or "" @param at where, if {@code kind} has a place @param exact false = only the area is known @param left ticks until it is over
	 * @param falls ticks until the light hits the ground @param unread whether there is a newspaper this player has not seen
	 */
	public record Now(String kind, BlockPos at, boolean exact, long left, long falls, String line, List<Rank> ranks, boolean unread) implements CustomPacketPayload {
		public static final Now NOTHING = new Now("", BlockPos.ZERO, false, 0, 0, "", List.of(), false);
		public static final Type<Now> TYPE = Net.type("events_now");
		static final StreamCodec<RegistryFriendlyByteBuf, Now> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Now::kind, BlockPos.STREAM_CODEC, Now::at, ByteBufCodecs.BOOL, Now::exact, ByteBufCodecs.VAR_LONG, Now::left,
			ByteBufCodecs.VAR_LONG, Now::falls, ByteBufCodecs.STRING_UTF8, Now::line, Rank.STREAM.apply(ByteBufCodecs.list()), Now::ranks, ByteBufCodecs.BOOL, Now::unread, Now::new);
		/** Whether there is a place to go to. */
		public boolean place() { return kind.equals("crash") || kind.equals("cart"); }
		@Override public Type<Now> type() { return TYPE; }
	}

	/** One newspaper. @param numbers all that can be read, newest first @param stories how many are waiting for the next one @param photo whether a photo of this player is waiting for the next one @param editor whether this player may use the editor's desk */
	public record Sheet(Optional<Issue> issue, List<Integer> numbers, int stories, boolean photo, boolean editor) implements CustomPacketPayload {
		public static final Type<Sheet> TYPE = Net.type("events_sheet");
		static final StreamCodec<RegistryFriendlyByteBuf, Sheet> CODEC = StreamCodec.composite(Issue.STREAM.apply(ByteBufCodecs::optional), Sheet::issue, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Sheet::numbers, ByteBufCodecs.VAR_INT, Sheet::stories,
			ByteBufCodecs.BOOL, Sheet::photo, ByteBufCodecs.BOOL, Sheet::editor, Sheet::new);
		@Override public Type<Sheet> type() { return TYPE; }
	}

	/** What the editor says to somebody who has pressed a button. */
	public record Answer(String text) implements CustomPacketPayload {
		public static final Type<Answer> TYPE = Net.type("events_answer");
		static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Answer::text, Answer::new);
		@Override public Type<Answer> type() { return TYPE; }
	}

	/** "Show me that number." */
	public record Turn(int number) implements CustomPacketPayload {
		public static final Type<Turn> TYPE = Net.type("events_turn");
		static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Turn::number, Turn::new);
		@Override public Type<Turn> type() { return TYPE; }
	}

	/** "Print this photo." @param slot of the player's own inventory */
	public record Photo(int slot) implements CustomPacketPayload {
		public static final Type<Photo> TYPE = Net.type("events_photo");
		static final StreamCodec<RegistryFriendlyByteBuf, Photo> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Photo::slot, Photo::new);
		@Override public Type<Photo> type() { return TYPE; }
	}

	/** A button on the editor's desk: crash, cart, fishing, moon, print or stop. */
	public record Desk(String what) implements CustomPacketPayload {
		public static final Type<Desk> TYPE = Net.type("events_desk");
		static final StreamCodec<RegistryFriendlyByteBuf, Desk> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(16), Desk::what, Desk::new);
		@Override public Type<Desk> type() { return TYPE; }
	}

	@Override public void onInitialize() {
		ServerLivingEntityEvents.ALLOW_DEATH.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
		Net.toClient(Now.TYPE, Now.CODEC);
		Net.toClient(Sheet.TYPE, Sheet.CODEC);
		Net.toClient(Answer.TYPE, Answer.CODEC);
		Net.toServer(Turn.TYPE, Turn.CODEC, (m, p) -> sendPaper(p, m.number));
		Net.toServer(Photo.TYPE, Photo.CODEC, (m, p) -> {
			ItemStack s = m.slot >= 0 && m.slot < p.getInventory().getContainerSize() ? p.getInventory().getItem(m.slot) : ItemStack.EMPTY;
			Net.send(p, new Answer(Piece.photo(s) ? Reporter.sendPhoto(p, s) : "There is no photo in that slot any more."));
			sendPaper(p, Reporter.newest(p.level().getServer()));
		});
		Net.toServer(Desk.TYPE, Desk.CODEC, (m, p) -> {
			if (!editor(p)) return;
			String answer = Director.force(p.level().getServer(), m.what);
			if (!answer.isEmpty()) Net.send(p, new Answer(answer));
			for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers()) sendNow(o);
		});
		Apps.onOpen(Reporter.APP, p -> { sendNow(p); sendPaper(p, Reporter.newest(p.level().getServer())); });
		Players.onJoin(Events::joined);
		Reporter.init();
		Fishing.init();
		Moon.init();
		ServerTickEvents.END_SERVER_TICK.register(Director::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Director.forget(); Reporter.forget(); TOLD.clear(); });
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(MoneyBagItem::unpack));
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> { if (entity instanceof ItemEntity e) MoneyBagItem.lying(e); });
		ServerLivingEntityEvents.ALLOW_DEATH.register(FIRST, (entity, source, amount) -> { if (entity instanceof ServerPlayer p) MoneyBagItem.struck(p, source); return true; });
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> { if (entity instanceof ServerPlayer p) MoneyBagItem.dropAll(p); });
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p) || !MoneyBagItem.counter(level.getBlockState(hit.getBlockPos()))) return InteractionResult.PASS;
			if (!Away.is(p) && MoneyBagItem.carries(p) && !MoneyBagItem.livedIn(p.level(), hit.getBlockPos())) {
				p.displayClientMessage(Component.literal("No bags here yet. Find a bank where people live."), true);
				return InteractionResult.SUCCESS_SERVER;
			}
			return MoneyBagItem.hand(p) > 0 || Fishing.sell(p) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
		});
	}

	/** Whoever runs the server, so that friends do not have to wait for days to see whether everything works. */
	static boolean editor(ServerPlayer p) { return p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || p.level().getServer().isSingleplayerOwner(p.nameAndId()); }

	/** What everybody has heard about since the server started, so that whoever comes back is not told twice. */
	private record Told(String event, int paper) {}
	private static final Map<UUID, Told> TOLD = new HashMap<>();
	private static final Map<String, String> MEANWHILE = Map.of("crash", "Something came down from the sky", "cart", "The money cart is on the road", "fishing", "It is the fishing hour", "moon", "The moon is full tonight");

	/** Whoever was away hears what is going on, and that there is a newspaper. */
	private static void joined(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		String runs = Director.running(server);
		Told told = TOLD.getOrDefault(p.getUUID(), new Told("", 0));
		if (Reporter.unread(p) && told.paper != Reporter.newest(server)) Notify.send(p, Reporter.APP, "While you were away: No. " + Reporter.newest(server), Reporter.issues(server).getFirst().pieces().getFirst().headline());
		if (!runs.isEmpty() && !told.event.equals(Director.which(server))) {
			Now now = Director.KINDS.get(runs).now(server, p);
			Notify.send(p, Reporter.APP, MEANWHILE.get(runs), Clock.text(now.left) + " left. " + now.line + ".");
		}
		sendNow(p);
	}

	static void sendNow(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		String runs = Director.running(server);
		TOLD.put(p.getUUID(), new Told(Director.which(server), Reporter.newest(server)));
		Net.send(p, runs.isEmpty() ? new Now("", BlockPos.ZERO, false, 0, 0, "", List.of(), Reporter.unread(p)) : Director.KINDS.get(runs).now(server, p));
	}

	/** The newspaper with this number, or the newest one if it is not there. */
	static void sendPaper(ServerPlayer p, int number) {
		MinecraftServer server = p.level().getServer();
		List<Issue> all = Reporter.issues(server);
		Issue issue = all.stream().filter(i -> i.number() == number).findFirst().orElse(all.isEmpty() ? null : all.getFirst());
		Net.send(p, new Sheet(Optional.ofNullable(issue), all.stream().map(Issue::number).toList(), Reporter.draft(server).size(), Reporter.photoWaits(p), editor(p)));
		if (issue != null && issue == all.getFirst() && Reporter.unread(p)) { Reporter.read(p); sendNow(p); }
	}
}
