package dev.season.arena;

import dev.season.api.Net;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/**
 * Nobody flies in a game in which people fight each other; see {@link Game#noFlying}. An elytra can be worn, but it does not open, neither here nor in the player's own game, so nothing flickers. Nobody gets onto a happy ghast.
 * Whoever is hunted cannot fly from the moment they are told, also at home. If they are in the air just then, they may glide down first.
 */
public final class Wings {
	public static final String ELYTRA = "No elytra in this game", GHAST = "No happy ghast in this game", CHESTPLATE = "Elytra do not work in this game. Put on a chestplate.";
	/** So long somebody may still glide who was in the air when it began for them. Without rockets everybody is down long before. */
	private static final int LAST_FLIGHT = 30 * 20;

	/** Who must not fly, and their game knows it. */
	private static final Set<UUID> CLIPPED = new HashSet<>();
	/** Who is still on their last flight, and since which tick. */
	private static final Map<UUID, Integer> LANDING = new HashMap<>();
	/** Whose flight was ended in the air: the next fall does not hurt. */
	private static final Set<UUID> SOFT = new HashSet<>();

	private Wings() {}

	static void init() {
		EntityElytraEvents.ALLOW.register(e -> !(e instanceof ServerPlayer p) || !CLIPPED.contains(p.getUUID()));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, by, amount) -> !by.is(DamageTypeTags.IS_FALL) || !SOFT.contains(e.getUUID()));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer p) || !(entity instanceof HappyGhast) || !Arena.staysDown(p)) return InteractionResult.PASS;
			p.displayClientMessage(Component.literal(GHAST), true);
			return InteractionResult.FAIL;
		});
		// The last flight goes down and not up again.
		UseItemCallback.EVENT.register((player, level, hand) -> LANDING.containsKey(player.getUUID()) && player instanceof ServerPlayer && player.getItemInHand(hand).is(Items.FIREWORK_ROCKET) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** Wears something to glide with where a chestplate could be. */
	public static boolean wears(LivingEntity e) { return LivingEntity.canGlideUsing(e.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST); }

	static void tick(MinecraftServer server) {
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			UUID who = p.getUUID();
			if (SOFT.contains(who) && (p.onGround() || p.isInWater())) SOFT.remove(who);
			boolean down = Arena.staysDown(p);
			if (down && !CLIPPED.contains(who)) {
				if (p.isFallFlying() && !Arena.isInside(p)) {
					int since = LANDING.computeIfAbsent(who, u -> server.getTickCount());
					// Above lava or nothing they may go on until there is ground below.
					if (server.getTickCount() - since < LAST_FLIGHT || !groundBelow(p)) continue;
					SOFT.add(who);
				}
				LANDING.remove(who);
				CLIPPED.add(who);
				p.stopFallFlying();
				Net.send(p, new Talk.Wings(true));
			} else if (!down) {
				LANDING.remove(who);
				if (CLIPPED.remove(who)) Net.send(p, new Talk.Wings(false));
			}
		}
	}

	private static boolean groundBelow(ServerPlayer p) {
		BlockPos.MutableBlockPos b = p.blockPosition().mutable();
		for (; b.getY() >= p.level().getMinY(); b.move(0, -1, 0)) {
			Spots.Kind k = Fields.kind(p.level(), b);
			if (k != Spots.Kind.FREE) return k != Spots.Kind.LIQUID;
		}
		return false;
	}

	static void left(Player p) { CLIPPED.remove(p.getUUID()); LANDING.remove(p.getUUID()); SOFT.remove(p.getUUID()); }
	static void clear() { CLIPPED.clear(); LANDING.clear(); SOFT.clear(); }
}
