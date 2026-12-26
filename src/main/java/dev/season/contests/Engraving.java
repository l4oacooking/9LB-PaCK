package dev.season.contests;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What is written on the brass plate of a trophy. @param day the game day it was won */
public record Engraving(String award, String winner, String contest, long day) {
	public static final Codec<Engraving> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("award").forGetter(Engraving::award), Codec.STRING.fieldOf("winner").forGetter(Engraving::winner),
		Codec.STRING.optionalFieldOf("contest", "").forGetter(Engraving::contest), Codec.LONG.optionalFieldOf("day", 0L).forGetter(Engraving::day)).apply(i, Engraving::new));
	public static final StreamCodec<ByteBuf, Engraving> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Engraving::award, ByteBufCodecs.STRING_UTF8, Engraving::winner, ByteBufCodecs.STRING_UTF8, Engraving::contest,
		ByteBufCodecs.VAR_LONG, Engraving::day, Engraving::new);
}
