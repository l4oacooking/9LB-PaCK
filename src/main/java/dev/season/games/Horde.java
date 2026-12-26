package dev.season.games;

import dev.season.games.Waves.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Makes the monsters of the waves: normal ones, only that they see everybody in the arena and stay until they are beaten. */
final class Horde {
	private Horde() {}

	private static EntityType<? extends Mob> type(Kind kind) {
		return switch (kind) {
			case ZOMBIE, GUARD -> EntityType.ZOMBIE;
			case SPIDER -> EntityType.SPIDER;
			case SKELETON -> EntityType.SKELETON;
			case HUSK -> EntityType.HUSK;
			case CAVE_SPIDER -> EntityType.CAVE_SPIDER;
			case STRAY -> EntityType.STRAY;
			case CREEPER -> EntityType.CREEPER;
			case PILLAGER -> EntityType.PILLAGER;
			case WITCH -> EntityType.WITCH;
			case WITHER_SKELETON -> EntityType.WITHER_SKELETON;
			case VINDICATOR -> EntityType.VINDICATOR;
			case EVOKER -> EntityType.EVOKER;
			case RAVAGER -> EntityType.RAVAGER;
		};
	}

	static Mob spawn(ServerLevel level, Kind kind, Vec3 at, float yaw) {
		Mob m = type(kind).create(level, EntitySpawnReason.MOB_SUMMONED);
		if (m == null) return null;
		m.snapTo(at.x, at.y, at.z, yaw, 0);
		m.setYHeadRot(yaw);
		// A few small ones, but nobody rides in: a rider would be one more than the wave says.
		m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), EntitySpawnReason.MOB_SUMMONED, m instanceof Zombie ? new Zombie.ZombieGroupData(kind != Kind.GUARD && level.getRandom().nextFloat() < .08F, false) : null);
		for (Entity rider : java.util.List.copyOf(m.getPassengers())) { rider.stopRiding(); rider.discard(); }
		switch (kind) {
			// Hats that never wear off, or the sun would do the players' work.
			case ZOMBIE -> hat(m, Kits.leather(Items.LEATHER_HELMET, 0x5a4630));
			case SKELETON -> hat(m, Kits.leather(Items.LEATHER_HELMET, 0x7a7466));
			case STRAY -> hat(m, Kits.leather(Items.LEATHER_HELMET, 0x6f8a94));
			case GUARD -> {
				hat(m, Kits.lasting(Items.IRON_HELMET));
				wear(m, EquipmentSlot.CHEST, Kits.lasting(Items.CHAINMAIL_CHESTPLATE));
				wear(m, EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
			}
			default -> {}
		}
		if (m instanceof Raider r) r.setCanJoinRaid(false);
		// A hurt zombie can call others, who would not be counted.
		AttributeInstance call = m.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
		if (call != null) { call.removeModifiers(); call.setBaseValue(0); }
		m.setPersistenceRequired();
		m.setCanPickUpLoot(false);
		AttributeInstance far = m.getAttribute(Attributes.FOLLOW_RANGE);
		// From one chamber to the opposite wall of the largest arena. More would only cost time when they look for a way.
		if (far != null) far.setBaseValue(60);
		return level.addFreshEntity(m) ? m : null;
	}

	private static void hat(Mob m, ItemStack s) { wear(m, EquipmentSlot.HEAD, s); }
	private static void wear(Mob m, EquipmentSlot slot, ItemStack s) { m.setItemSlot(slot, s); m.setDropChance(slot, 0); }
}
