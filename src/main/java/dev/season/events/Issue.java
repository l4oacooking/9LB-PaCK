package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** One newspaper, as it was printed. @param quote a line under the big story @param ads small ads, enough to fill the columns */
public record Issue(int number, long day, String weather, String motto, String quote, List<Piece> pieces, List<Figure> figures, List<String> ads) {
	/** A line in the box with numbers: "Most jumps", "Lina", "4,312". */
	public record Figure(String what, String who, String value) {
		static final Codec<Figure> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("what").forGetter(Figure::what), Codec.STRING.fieldOf("who").forGetter(Figure::who), Codec.STRING.fieldOf("value").forGetter(Figure::value)).apply(i, Figure::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Figure> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Figure::what, ByteBufCodecs.STRING_UTF8, Figure::who, ByteBufCodecs.STRING_UTF8, Figure::value, Figure::new);
	}

	public static final Codec<Issue> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("number").forGetter(Issue::number), Codec.LONG.fieldOf("day").forGetter(Issue::day), Codec.STRING.optionalFieldOf("weather", "").forGetter(Issue::weather),
		Codec.STRING.optionalFieldOf("motto", "").forGetter(Issue::motto), Codec.STRING.optionalFieldOf("quote", "").forGetter(Issue::quote), Piece.CODEC.listOf().fieldOf("pieces").forGetter(Issue::pieces),
		Figure.CODEC.listOf().optionalFieldOf("figures", List.of()).forGetter(Issue::figures), Codec.STRING.listOf().optionalFieldOf("ads", List.of()).forGetter(Issue::ads)).apply(i, Issue::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Issue> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Issue::number, ByteBufCodecs.VAR_LONG, Issue::day, ByteBufCodecs.STRING_UTF8, Issue::weather, ByteBufCodecs.STRING_UTF8, Issue::motto,
		ByteBufCodecs.STRING_UTF8, Issue::quote, Piece.STREAM.apply(ByteBufCodecs.list()), Issue::pieces, Figure.STREAM.apply(ByteBufCodecs.list()), Issue::figures, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Issue::ads, Issue::new);

	/** What the page setter needs, without any Minecraft in it. */
	public Paper.Page page() {
		List<Paper.Article> articles = new java.util.ArrayList<>();
		for (Piece p : pieces) articles.add(new Paper.Article(p.headline(), articles.isEmpty() && !quote.isEmpty() ? p.body() + "\n" + quote : p.body(), p.art(), p.who().orElse(null), p.picture().orElse(null), p.picture().filter(Piece::photo).isPresent(), p.group().startsWith("death")));
		return new Paper.Page(number, day, weather, motto, articles, figures.stream().map(f -> new Paper.Number(f.what, f.who, f.value)).toList(), ads);
	}
}
