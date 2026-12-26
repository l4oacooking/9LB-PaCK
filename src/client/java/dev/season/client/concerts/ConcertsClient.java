package dev.season.client.concerts;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.concerts.Concerts;
import dev.season.concerts.GateBlockEntity;
import dev.season.concerts.Msg;
import dev.season.concerts.TicketItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** The app "Concerts", posters, ticket gates and the outline of a packed stage. */
public class ConcertsClient implements ClientModInitializer {
	/** From this price on a gate asks for a second click. */
	private static final long MUCH = 100;
	private static BlockPos clicked;
	private static long clickedAt, usedAt;

	@Override public void onInitializeClient() {
		Concerts.client = new Concerts.Client() {
			@Override public void poster(BlockPos at) { Minecraft.getInstance().setScreen(new PosterScreen(at.immutable())); }
			@Override public void gate(BlockPos at) { pay(at.immutable()); }
			@Override public void ticket(ItemStack ticket) {
				TicketItem.Info info = ticket.get(Concerts.TICKET_INFO);
				if (info != null && Live.show(info.stop()) != null) Minecraft.getInstance().setScreen(new StopScreen(info.stop(), ConcertsScreen::new));
				else Live.say(info == null ? "An empty ticket" : "This concert was long ago", false);
			}
			@Override public void truck(ItemStack truck, BlockHitResult hit) { TruckMarks.use(); }
		};
		ClientNet.on(Msg.State.TYPE, Live::set);
		ClientNet.on(Msg.Said.TYPE, m -> Live.say(m.text(), m.bad()));
		ClientNet.on(Msg.GateView.TYPE, m -> { Minecraft mc = Minecraft.getInstance(); if (mc.level != null && mc.level.getBlockEntity(m.at()) instanceof GateBlockEntity g) mc.setScreen(new GateScreen(g, m.people())); });
		ClientNet.on(Msg.Report.TYPE, TruckMarks::on);
		ClientNet.on(Msg.Shape.TYPE, TruckMarks::on);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { Live.clear(); TruckMarks.clear(); }));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> { Live.tick(); if (mc.level != null) TruckMarks.tick(); });
		TruckMarks.init();
		PhoneApps.add("concerts", "Concerts", Season.id("textures/gui/app/concerts.png"), 70, ConcertsScreen::new, ConcertsClient::badge);
		BlockEntityRendererRegistry.register(Concerts.POSTER_ENTITY, c -> new PosterRenderer());
		BlockEntityRendererRegistry.register(Concerts.GATE_ENTITY, c -> new GateRenderer());
	}

	/** Concerts one can go to right now. */
	private static int badge() { return (int) Live.shows().stream().filter(s -> s.stop().open() && s.stop().doors(Live.now()) && s.stop().mine() > 0).count(); }

	private static void pay(BlockPos at) {
		Minecraft mc = Minecraft.getInstance();
		if (!(mc.level.getBlockEntity(at) instanceof GateBlockEntity g)) return;
		// While the button is held down the game clicks again and again; that is no second click.
		boolean held = Util.getMillis() - usedAt < 300;
		usedAt = Util.getMillis();
		if (held) return;
		boolean costs = !g.free(Live.me()) && !g.paid(Live.me()) && g.before(mc.player) > 0;
		if (costs && g.price() > MUCH && !(at.equals(clicked) && Util.getMillis() - clickedAt < 5000)) {
			clicked = at;
			clickedAt = Util.getMillis();
			Live.say("Click again to pay " + Money.text(g.price()), false);
			return;
		}
		clicked = null;
		ClientNet.send(new Msg.GatePay(at, g.price()));
	}
}
