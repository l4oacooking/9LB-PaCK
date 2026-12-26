package dev.season.bank;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The bank: prices that fall with what is sold, a counter to sell at, loans, and an app on the phone. */
public final class Bank implements ModInitializer {
	public static final CounterBlock COUNTER = Season.block("bank_counter", CounterBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f).sound(SoundType.WOOD).noOcclusion()
		.pushReaction(PushReaction.DESTROY).lightLevel(s -> s.getValue(CounterBlock.HALF) == DoubleBlockHalf.UPPER ? 9 : 0));

	private static final List<String[]> HEADLINES = List.of(new String[] {"Bank begs for %s", "\"We are not desperate\", says the desperate bank. It pays double for one game day."},
		new String[] {"Vault runs out of %s", "Nobody saw who took the last one. The bank pays double for one game day."}, new String[] {"%s wanted, no questions asked", "Double price at every bank counter for one game day."},
		new String[] {"Banker dreams of %s", "He woke up and doubled the price for one game day."}, new String[] {"The great hunt for %s", "Bring it to a bank counter within one game day and get twice the money."});

	/** Who has heard of the current wish. Saved, so that nobody hears it twice after a restart. */
	private static final Store<List<UUID>> TOLD = new Store<>("bank_told", UUIDUtil.STRING_CODEC.listOf(), List::of);

	@Override public void onInitialize() {
		Rates.init();
		Loans.init();
		BankNet.init();
		PhoneBank.init();
		Players.onFirstJoin(p -> Notify.send(p, PhoneBank.APP, "Your account is open", "You start with " + Money.text(Money.START) + ". Build a bank counter and sell raw things there."));
		Players.onJoin(p -> { Rates.seen(p.level().getServer()); if (Rates.wish(p.level().getServer()) != null) tell(p); });
		ServerTickEvents.END_SERVER_TICK.register(Bank::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> { Teller.closed(); PhoneBank.closed(); });
		// The game saves the pockets of somebody who leaves at once, but accounts only every few minutes. Without this, a crash in between would lose the money for what they sold.
		// Everybody else's pockets are saved with the accounts, or after a crash those who stayed would have the money and the things they sold for it.
		Players.onLeave((server, id) -> { server.getPlayerList().saveAll(); server.overworld().getDataStorage().scheduleSave(); });
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 5 == 0) Teller.tick(server);
		if (server.getTickCount() % 20 != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
		if (server.getTickCount() % 1200 == 0) Rates.seen(server);
		if (Rates.nextWish(server) != null) {
			TOLD.set(server, List.of());
			server.getPlayerList().getPlayers().forEach(Bank::tell);
			Thing t = Rates.TABLE.thing(Rates.wish(server).thing());
			String[] story = HEADLINES.get(server.overworld().getRandom().nextInt(HEADLINES.size()));
			News.publish(server, story[0].formatted(Rates.title(t)), story[1], new ItemStack(Rates.main(t)));
		}
		PhoneBank.tick(server);
	}

	private static void tell(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		List<UUID> told = new ArrayList<>(TOLD.get(server));
		if (told.contains(p.getUUID())) return;
		told.add(p.getUUID());
		TOLD.set(server, List.copyOf(told));
		Wish w = Rates.wish(server);
		Notify.send(p, PhoneBank.APP, "The bank needs " + Rates.title(Rates.TABLE.thing(w.thing())), "Double price for " + Clock.text(w.until() - Clock.now(server)) + ".");
	}
}
