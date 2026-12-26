package dev.season.client.bank;

import dev.season.Season;
import dev.season.bank.BankNet;
import dev.season.bank.PhoneBank;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

/** Keeps what the server said last, for the app and the counter. */
public final class BankClient implements ClientModInitializer {
	/** Null until the server has answered. */
	static BankNet.Account account;
	static final Map<String, BankNet.Rate> RATES = new HashMap<>();
	/** How deep the bank's pockets are compared with 4 players. */
	static double crowd = 1;

	@Override public void onInitializeClient() {
		PhoneApps.add(PhoneBank.APP, "Bank", Season.id("textures/gui/app/bank.png"), 10, BankScreen::new);
		ClientNet.on(BankNet.Account.TYPE, a -> { boolean same = a.same(account); account = a; if (!same && screen() instanceof BankScreen s) s.changed(); });
		ClientNet.on(BankNet.Board.TYPE, b -> {
			crowd = b.crowd();
			RATES.clear();
			b.rates().forEach(r -> RATES.put(r.thing(), r));
		});
		ClientNet.on(BankNet.Counter.TYPE, c -> { if (screen() instanceof CounterScreen s && s.pos().equals(c.pos())) s.show(c); else if (c.open()) Minecraft.getInstance().setScreen(new CounterScreen(c)); });
		ClientNet.on(BankNet.Shut.TYPE, m -> { if (screen() instanceof CounterScreen s && s.pos().equals(m.pos())) s.onClose(); });
		ClientNet.on(BankNet.Say.TYPE, m -> {
			if (screen() instanceof CounterScreen s) s.answered(m); else if (screen() instanceof BankScreen s) { s.say(m.text(), m.bad()); s.answered(m); }
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { account = null; RATES.clear(); crowd = 1; }));
	}

	private static net.minecraft.client.gui.screens.Screen screen() { return Minecraft.getInstance().screen; }
}
