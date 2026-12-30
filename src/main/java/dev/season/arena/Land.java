package dev.season.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** What a match is played on, from the moment it is being made until it is let go. */
interface Land {
	Game.Field field();
	ServerLevel level();
	/** The middle; null as long as the land is not there. */
	BlockPos center();
	/** Half the width of it. Nobody gets further away. */
	int radius();
	/** Once per tick until it is true. */
	boolean ready();
	int percent();
	void close();
}
