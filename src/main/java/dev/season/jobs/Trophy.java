package dev.season.jobs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What is engraved on the brass plate of a trophy. @param day the game day it happened, counted from 1 */
public record Trophy(String name, String hunter, long sum, long day) {
	public static final Codec<Trophy> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("name").forGetter(Trophy::name), Codec.STRING.fieldOf("hunter").forGetter(Trophy::hunter),
		Codec.LONG.fieldOf("sum").forGetter(Trophy::sum), Codec.LONG.optionalFieldOf("day", 1L).forGetter(Trophy::day)).apply(i, Trophy::new));
	static final StreamCodec<ByteBuf, Trophy> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Trophy::name, ByteBufCodecs.STRING_UTF8, Trophy::hunter, ByteBufCodecs.VAR_LONG, Trophy::sum, ByteBufCodecs.VAR_LONG, Trophy::day, Trophy::new);
}
