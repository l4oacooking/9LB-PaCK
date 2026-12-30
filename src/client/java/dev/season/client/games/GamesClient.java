package dev.season.client.games;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.games.GamesNet.Blindfold;
import dev.season.games.GamesNet.Card;
import dev.season.games.GamesNet.Race;
import dev.season.games.GamesNet.Sheet;
import dev.season.games.RaceListItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;

/** What the games show: the card with your role, the blindfold of the seekers, the list of the item race and the card of bingo. */
public final class GamesClient implements ClientModInitializer {
	static Race race = Race.NONE;
	static Sheet bingo = Sheet.NONE;

	@Override public void onInitializeClient() {
		ClientNet.on(Card.TYPE, RoleCard::show);
		ClientNet.on(Blindfold.TYPE, m -> Cloth.put(m.ticks()));
		ClientNet.on(Race.TYPE, m -> { race = m; if (Minecraft.getInstance().screen instanceof RaceListScreen s) s.changed(); });
		ClientNet.on(Sheet.TYPE, m -> { SmallCard.news(bingo, m); bingo = m; if (Minecraft.getInstance().screen instanceof BingoScreen s) s.changed(); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { race = Race.NONE; bingo = Sheet.NONE; Cloth.off(); RoleCard.off(); }));
		RaceListItem.open = () -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.screen != null) return;
			if (!bingo.squares().isEmpty()) mc.setScreen(new BingoScreen()); else if (!race.goals().isEmpty()) mc.setScreen(new RaceListScreen());
		};
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Season.id("games_bingo"), (g, delta) -> SmallCard.draw(g));
		// The card lies on top of the cloth: a seeker has to see what they are.
		HudElementRegistry.addLast(Season.id("games_cloth"), (g, delta) -> Cloth.draw(g));
		HudElementRegistry.addLast(Season.id("games_card"), (g, delta) -> RoleCard.draw(g));
	}
}
