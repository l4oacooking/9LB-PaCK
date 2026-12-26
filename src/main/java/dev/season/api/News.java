package dev.season.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** The newspaper on the phone. Every part publishes what is worth a headline; the part {@code events} shows it. */
public final class News {
	private static final int KEPT = 100;

	/** @param picture an item to show with it, like a trophy or a photo */
	public record Story(long at, String headline, String text, Optional<ItemStack> picture) {
		public static final Codec<Story> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Story::at), Codec.STRING.fieldOf("headline").forGetter(Story::headline),
			Codec.STRING.fieldOf("text").forGetter(Story::text), ItemStack.CODEC.optionalFieldOf("picture").forGetter(Story::picture)).apply(i, Story::new));
	}

	private static final Store<List<Story>> STORIES = new Store<>("news", Story.CODEC.listOf(), List::of);
	private static final List<BiConsumer<MinecraftServer, Story>> READERS = new ArrayList<>();

	private News() {}

	public static void publish(MinecraftServer server, String headline, String text) { publish(server, headline, text, ItemStack.EMPTY); }

	public static void publish(MinecraftServer server, String headline, String text, ItemStack picture) {
		Story story = new Story(Clock.now(server), headline, text, picture.isEmpty() ? Optional.empty() : Optional.of(picture.copyWithCount(1)));
		List<Story> all = new ArrayList<>(STORIES.get(server));
		all.addFirst(story);
		while (all.size() > KEPT) all.removeLast();
		STORIES.set(server, List.copyOf(all));
		READERS.forEach(r -> r.accept(server, story));
	}

	/** Newest first. */
	public static List<Story> all(MinecraftServer server) { return STORIES.get(server); }
	public static void onStory(BiConsumer<MinecraftServer, Story> what) { READERS.add(what); }
}
