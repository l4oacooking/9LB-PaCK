package dev.season.update;

import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Asks everybody who wants to join which version of the pack they have. Without that, somebody with an older one gets an error nobody understands.
 * The first two numbers must be the same: 0.3.1 and 0.3.4 may play together, 0.2.0 and 0.3.0 may not. So {@code tools/release.cjs --patch} is only for versions that change no block, item or message.
 */
public final class SameVersion implements ModInitializer {
	public static final Identifier ASK = Identifier.fromNamespaceAndPath(Season.ID, "version");
	private static final int LONGEST = 32;

	public static String mine() { return FabricLoader.getInstance().getModContainer(Season.ID).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0"); }

	@Override public void onInitialize() {
		ServerLoginConnectionEvents.QUERY_START.register((login, server, sender, wait) -> sender.sendPacket(ASK, PacketByteBufs.create().writeUtf(mine())));
		ServerLoginNetworking.registerGlobalReceiver(ASK, (server, login, known, answer, wait, sender) -> {
			String no = why(mine(), known ? answer.readUtf(LONGEST) : "");
			if (!no.isEmpty()) login.disconnect(Component.literal(no));
		});
	}

	/** Why they cannot play together, or nothing. @param theirs empty if the game of the one who joins does not know the question */
	static String why(String host, String theirs) {
		if (theirs.isEmpty()) return "This world needs 9LB PaCK " + host + ".\n\nYou have an older one or none. Close the game, start it again and press \"Update now\".";
		int d = Pack.compare(two(theirs), two(host));
		if (d == 0) return "";
		return d < 0 ? "Your 9LB PaCK is older: you have " + theirs + ", this world has " + host + ".\n\nClose the game, start it again and press \"Update now\"."
			: "Your 9LB PaCK is newer: you have " + theirs + ", this world has " + host + ".\n\nWhoever hosts it has to update: close the game, start it again and press \"Update now\".";
	}

	private static String two(String version) {
		String[] s = version.split("[.+-]", 4);
		return s.length < 2 ? version : s[0] + "." + s[1];
	}
}
