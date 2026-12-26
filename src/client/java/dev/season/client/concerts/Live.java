package dev.season.client.concerts;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.ui.SeasonScreen;
import dev.season.concerts.Msg;
import dev.season.concerts.Tour;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** What the server has told about concerts, and the clock that keeps counting in between. */
final class Live {
	/** One concert together with its tour. */
	record Show(Msg.TourView tour, Msg.StopView stop) {}
	/** A menu that wants to know when something has changed. */
	interface Watcher { void changed(); }

	private static final Msg.State NOTHING = new Msg.State(0, List.of(), 0, "", 0, List.of());
	static Msg.State state = NOTHING;
	private static long ticks, since;

	private Live() {}

	static void set(Msg.State s) { state = s; since = ticks; changed(); }
	static void clear() { state = NOTHING; }
	static void changed() { if (Minecraft.getInstance().screen instanceof Watcher w) w.changed(); }
	static void tick() { if (!Minecraft.getInstance().isPaused()) ticks++; }

	static long now() { return state.now() + ticks - since; }
	/** As the server knows them. The account of the launcher can have another number. */
	static UUID me() { Minecraft mc = Minecraft.getInstance(); return mc.player != null ? mc.player.getUUID() : mc.getUser().getProfileId(); }

	static List<Show> shows() { return state.tours().stream().flatMap(t -> t.stops().stream().map(s -> new Show(t, s))).toList(); }
	static Show show(int stop) { return shows().stream().filter(s -> s.stop.id() == stop).findFirst().orElse(null); }
	/** The concert that is on or comes next, of one tour or, with 0 or a tour that is over, of all; or null. */
	static Show next(int wanted) {
		int tour = state.tours().stream().anyMatch(t -> t.id() == wanted && t.active()) ? wanted : 0;
		return shows().stream().filter(s -> s.stop.open() && (tour == 0 || s.tour.id() == tour)).min(Comparator.comparingLong((Show s) -> s.stop.at()).thenComparingInt(s -> s.stop.id())).orElse(null);
	}
	static Msg.TourView mine() { return state.tours().stream().filter(t -> t.host().equals(me()) && t.active()).findFirst().orElse(null); }
	static boolean host(Show s) { return s.tour.host().equals(me()); }
	/** Whether "Home" works. */
	static boolean away() { return state.away() != 0 && now() <= state.until(); }

	/** "in 2 days 5 h", "Doors open", "On stage now", "Over". */
	static String when(Msg.StopView s) {
		return switch (s.state()) {
			case ON -> "On stage now";
			case OVER -> "Over";
			case CANCELLED -> "Cancelled";
			case PLANNED -> s.at() > now() ? "in " + dev.season.concerts.Times.until(s.at() - now()) : "Doors are open";
		};
	}
	static int color(Msg.StopView s) {
		return !s.open() ? dev.season.client.ui.Theme.FAINT : s.state() == Tour.State.ON || s.at() <= now() ? dev.season.client.ui.Theme.GREEN : dev.season.client.ui.Theme.AMBER;
	}
	static String price(long price) { return price == 0 ? "Free" : dev.season.api.Money.text(price); }

	static void act(Msg.Do what, int stop) { ClientNet.send(new Msg.Act(what, stop)); }
	static void buy(Msg.StopView s) { ClientNet.send(new Msg.Buy(s.id(), s.price(), s.mine())); }
	/** Whether the button for a ticket makes sense. Of free tickets everybody takes one. */
	static boolean sells(Show s) { return s.stop.open() && !host(s) && !(s.stop.price() == 0 && (s.stop.mine() > 0 || s.stop.been())); }
	private static long pressed;
	/** False for the second half of a double click. */
	static boolean once() { long t = net.minecraft.util.Util.getMillis(); boolean ok = t - pressed > 500; if (ok) pressed = t; return ok; }

	/** In the open menu if there is one, else above the hotbar. */
	static void say(String text, boolean bad) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof SeasonScreen s) s.say(text, bad);
		else if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
	}
	static net.minecraft.resources.Identifier picture(String name) { return Season.id("textures/gui/concerts/" + name + ".png"); }
}
