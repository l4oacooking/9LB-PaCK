package dev.season.contests;

import java.util.UUID;
import dev.season.api.Players;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Players' heads, to show on a screen who is meant. */
final class Heads {
	private Heads() {}

	/** Who is here brings their skin along; for the others every game asks for it by itself. */
	static ItemStack of(MinecraftServer server, UUID who) {
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		ServerPlayer p = Players.online(server, who);
		head.set(DataComponents.PROFILE, p == null ? ResolvableProfile.createUnresolved(who) : ResolvableProfile.createResolved(p.getGameProfile()));
		return head;
	}
}
