package dev.season.missions;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The thing that stands for a mission, for the app and the newspaper. */
public final class Pictures {
	private Pictures() {}

	public static ItemStack of(Kind k) {
		return new ItemStack(switch (k) {
			case BED -> Items.RED_BED;
			case DUCK -> Missions.DUCK;
			case SHADOW -> Items.ENDER_EYE;
			case CAKE -> Items.CAKE;
			case FLOWER -> Items.FLOWER_POT;
			case BOAT -> Items.OAK_BOAT;
			case SNOWBALL -> Items.COD;
			case COMPLIMENT -> Items.OAK_SIGN;
			case BELL -> Items.BELL;
			case SNEAK -> Items.LEATHER_LEGGINGS;
			case PUMPKIN, HAT -> Items.CARVED_PUMPKIN;
			case PHOTO -> Items.SPYGLASS;
			case FOLLOW -> Items.LEATHER_BOOTS;
			case MELON -> Items.MELON;
			case PIG -> Items.SADDLE;
			case FLESH -> Items.ROTTEN_FLESH;
			case STARE -> Items.ENDER_PEARL;
			case SWIM -> Items.WATER_BUCKET;
			case COOKIES -> Items.COOKIE;
			case CHICKENS -> Items.EGG;
			case GOLEM -> Items.SNOW_BLOCK;
			case CREEP -> Items.CLOCK;
			case BOUQUET -> Items.POPPY;
			case CAMPFIRE -> Items.CAMPFIRE;
		});
	}
}
