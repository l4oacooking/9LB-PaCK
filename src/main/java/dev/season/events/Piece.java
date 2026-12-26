package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * One story, finished and ready to print.
 * @param weight the heaviest one becomes the big story @param group what kind it is, so that a page is not full of the same @param art name of the engraving
 * @param who whose face belongs to it @param picture a thing to show instead of the engraving. If its mod is gone, the engraving is back
 */
public record Piece(long at, int weight, String group, String headline, String body, String art, Optional<UUID> who, Optional<ItemStack> picture) {
	static final Codec<Piece> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Piece::at), Codec.INT.optionalFieldOf("weight", 30).forGetter(Piece::weight), Codec.STRING.optionalFieldOf("group", "").forGetter(Piece::group),
		Codec.STRING.fieldOf("headline").forGetter(Piece::headline), Codec.STRING.fieldOf("body").forGetter(Piece::body), Codec.STRING.optionalFieldOf("art", "press").forGetter(Piece::art),
		UUIDUtil.STRING_CODEC.optionalFieldOf("who").forGetter(Piece::who), ItemStack.CODEC.lenientOptionalFieldOf("picture").forGetter(Piece::picture)).apply(i, Piece::new));
	private static final Identifier PHOTO = Identifier.fromNamespaceAndPath("groovebox", "photo");

	/** Photos come from Groovebox, if it is there. An empty one, like from the creative menu, does not count. */
	public static boolean photo(ItemStack s) { return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(PHOTO) && !s.getComponentsPatch().isEmpty(); }

	static final StreamCodec<RegistryFriendlyByteBuf, Piece> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Piece::at, ByteBufCodecs.VAR_INT, Piece::weight, ByteBufCodecs.STRING_UTF8, Piece::group, ByteBufCodecs.STRING_UTF8, Piece::headline,
		ByteBufCodecs.STRING_UTF8, Piece::body, ByteBufCodecs.STRING_UTF8, Piece::art, UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs::optional), Piece::who, ItemStack.STREAM_CODEC.apply(ByteBufCodecs::optional), Piece::picture, Piece::new);
}
