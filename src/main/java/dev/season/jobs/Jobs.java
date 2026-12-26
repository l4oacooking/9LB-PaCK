package dev.season.jobs;

import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Players;
import dev.season.api.Prices;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Jobs from the bank, orders between players, and money on heads. */
public final class Jobs implements ModInitializer {
	public static final String APP = "jobs", BOUNTIES = "bounties";
	static final JobsNet.Say NOT_NOW = new JobsNet.Say("Not now. Come back when you are alive and in the real world.", true, false);
	private static final int EVERY = 20;

	public static final PosterBlock POSTER = Season.block("jobs_poster", PosterBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.SAND).noCollision().instabreak().noOcclusion().ignitedByLava().sound(SoundType.WOOL).pushReaction(PushReaction.DESTROY));
	public static final BlockEntityType<PosterBlockEntity> POSTER_ENTITY = Season.blockEntity("jobs_poster", PosterBlockEntity::new, POSTER);
	public static final DataComponentType<Trophy> TROPHY_STORY = Season.component("jobs_trophy", Trophy.CODEC, Trophy.STREAM);
	public static final TrophyBlock TROPHY = Season.blockOnly("jobs_trophy", TrophyBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY));
	public static final TrophyItem TROPHY_ITEM = Season.hiddenItem("jobs_trophy", p -> new TrophyItem(TROPHY, p), new Item.Properties().useBlockDescriptionPrefix().stacksTo(1).rarity(Rarity.RARE).fireResistant());
	public static final BlockEntityType<TrophyBlockEntity> TROPHY_ENTITY = Season.blockEntity("jobs_trophy", TrophyBlockEntity::new, TROPHY);

	/** What everybody's game knows by now, so that only changes are sent. */
	private static final Map<UUID, JobsNet.State> STATES = new HashMap<>();
	private static final Map<UUID, JobsNet.Heads> HEADS = new HashMap<>();

	@Override public void onInitialize() {
		for (var t : List.of(new Out<>(JobsNet.State.TYPE, JobsNet.State.CODEC), new Out<>(JobsNet.Heads.TYPE, JobsNet.Heads.CODEC), new Out<>(JobsNet.Say.TYPE, JobsNet.Say.CODEC), new Out<>(JobsNet.Price.TYPE, JobsNet.Price.CODEC))) t.register();
		Net.toServer(JobsNet.HandIn.TYPE, JobsNet.HandIn.CODEC, (m, p) -> answer(p, BankJobs.handIn(p, m.id(), m.pay())));
		Net.toServer(JobsNet.Post.TYPE, JobsNet.Post.CODEC, (m, p) -> answer(p, Orders.post(p, m.item(), m.count(), m.pay())));
		Net.toServer(JobsNet.Bring.TYPE, JobsNet.Bring.CODEC, (m, p) -> answer(p, Orders.bring(p, m.id(), m.count(), m.pay())));
		Net.toServer(JobsNet.TakeBack.TYPE, JobsNet.TakeBack.CODEC, (m, p) -> answer(p, Orders.takeBack(p, m.id())));
		Net.toServer(JobsNet.AskPrice.TYPE, JobsNet.AskPrice.CODEC, (m, p) -> Net.send(p, new JobsNet.Price(m.item(), Prices.now(p.level().getServer(), m.item()))));
		Net.toServer(JobsNet.PutBounty.TYPE, JobsNet.PutBounty.CODEC, (m, p) -> answer(p, Bounties.put(p, m.target(), m.amount(), m.secret())));
		Net.toServer(JobsNet.FindOut.TYPE, JobsNet.FindOut.CODEC, (m, p) -> answer(p, Bounties.findOut(p, m.id(), m.price())));
		Net.toServer(JobsNet.PinPoster.TYPE, JobsNet.PinPoster.CODEC, (m, p) -> {
			if (!Net.near(p, m.pos()) || p.isSpectator() || !(p.level().getBlockEntity(m.pos()) instanceof PosterBlockEntity be)) return;
			if (m.who().isEmpty() || Bounties.wanted(p.level().getServer(), m.who().get())) be.pin(m.who());
		});
		Apps.onOpen(APP, Jobs::showJobs);
		Apps.onOpen(BOUNTIES, Jobs::showHeads);
		Players.onJoin(p -> { Goals.look(p); showJobs(p); showHeads(p); });
		Bounties.init();
		ServerEntityEvents.ENTITY_LOAD.register(Goals::born);
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, contents) -> { if (player instanceof ServerPlayer p) Goals.broke(p, state); });
		Players.onLeave((server, id) -> {
			BankJobs.forget(id);
			STATES.remove(id);
			HEADS.remove(id);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> { Bounties.bringHome(server); if (server.getTickCount() % EVERY == 0) second(server, server.getTickCount() / EVERY); });
		// In singleplayer the next world starts in the same program.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Bounties.clear(); Orders.clear(); BankJobs.clear(); STATES.clear(); HEADS.clear(); });
	}

	private record Out<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, T> codec) { void register() { Net.toClient(type, codec); } }

	/** Alive, playing, and not in a tournament: only then things and money change hands. */
	static boolean free(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !Away.is(p); }

	private static void second(MinecraftServer server, int count) {
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			if (Away.is(p)) BankJobs.pause(p.getUUID()); else if (free(p)) BankJobs.tick(p, EVERY);
			Goals.look(p);
		}
		Bounties.tick(server, EVERY);
		refresh(server, count % 5 == 0);
	}

	private static void answer(ServerPlayer p, JobsNet.Say say) {
		// The new state first, so that the menu does not show the old one again.
		refresh(p.level().getServer(), true);
		Net.send(p, say);
	}

	/** Sends what has changed. @param everybody also to who is not looking, for the numbers on the icons */
	private static void refresh(MinecraftServer server, boolean everybody) {
		for (ServerPlayer p : everybody ? List.copyOf(server.getPlayerList().getPlayers()) : Apps.viewers(server, APP)) { JobsNet.State s = state(p); if (!s.equals(STATES.put(p.getUUID(), s))) Net.send(p, s); }
		for (ServerPlayer p : everybody ? List.copyOf(server.getPlayerList().getPlayers()) : Apps.viewers(server, BOUNTIES)) { JobsNet.Heads h = Bounties.heads(p); if (!h.equals(HEADS.put(p.getUUID(), h))) Net.send(p, h); }
	}

	private static JobsNet.State state(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Board b = BankJobs.board(server, p.getUUID());
		// Whole minutes, or it would change every second.
		List<Board.Job> jobs = b.jobs().stream().filter(j -> j.what() != null).map(j -> new Board.Job(j.id(), j.kind(), j.amount(), j.progress(), j.pay(), Bounties.minutes(j.left()))).toList();
		return new JobsNet.State(jobs, b.twice(Clock.realDay()), b.done(), Bounties.minutes(b.soon()), Orders.views(p), Money.balance(server, p.getUUID()));
	}

	static void showJobs(ServerPlayer p) { JobsNet.State s = state(p); STATES.put(p.getUUID(), s); Net.send(p, s); }
	static void showHeads(ServerPlayer p) { JobsNet.Heads h = Bounties.heads(p); HEADS.put(p.getUUID(), h); Net.send(p, h); }
}
