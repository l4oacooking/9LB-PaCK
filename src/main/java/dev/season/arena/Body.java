package dev.season.arena;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Give;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** A real player for the {@link Vault}. "Everything" is what Minecraft itself saves in the player's file, so nothing can be forgotten, also not what other mods add to it. */
final class Body implements Vault.Person<CompoundTag> {
	/** Saved in the same file as the player's things; see {@link Vault}. */
	static final AttachmentType<Long> LAST = AttachmentRegistry.create(Season.id("arena_last"), b -> b.persistent(Codec.LONG).copyOnDeath());
	/** Nobody shows up in the bar that points at other players, so nobody can be found with it. */
	private static final AttributeModifier HIDDEN = new AttributeModifier(Season.id("arena_hidden"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

	private final ServerPlayer p;
	private final MinecraftServer server;
	/** Where they come back to, if that is not where they are now. */
	private Spot home;

	Body(ServerPlayer p) { this.p = p; server = p.level().getServer(); }
	/** With all they have now, but at another place: whoever is hunted comes back to where they were when they were told. Null changes nothing. */
	Body(ServerPlayer p, Spot home) { this(p); this.home = home; }
	static void init() {}

	@Override public UUID id() { return p.getUUID(); }
	@Override public long last() { return ((AttachmentTarget) p).getAttachedOrElse(LAST, 0L); }
	@Override public void last(long number) { ((AttachmentTarget) p).setAttached(LAST, number); }

	@Override public CompoundTag everything() {
		ProblemReporter.Collector problems = new ProblemReporter.Collector();
		CompoundTag all = write(problems);
		// An item that cannot be written would be missing afterwards. Better not to go in at all.
		if (!problems.isEmpty()) throw new IllegalStateException("Something of " + p.getPlainTextName() + " cannot be saved: " + problems.getTreeReport());
		if (home != null) {
			all.store("Dimension", Level.RESOURCE_KEY_CODEC, home.level.dimension());
			all.store("Pos", Vec3.CODEC, home.at);
			all.store("Rotation", Vec2.CODEC, new Vec2(home.yaw, home.pitch));
		}
		return all;
	}
	private CompoundTag write(ProblemReporter problems) {
		TagValueOutput out = TagValueOutput.createWithContext(problems, p.registryAccess());
		p.saveWithoutId(out);
		return out.buildResult();
	}

	@Override public void become(CompoundTag all) {
		ServerLevel to = all.read("Dimension", Level.RESOURCE_KEY_CODEC).map(server::getLevel).orElse(null);
		Vec3 at = all.read("Pos", Vec3.CODEC).orElse(null);
		Vec2 look = all.read("Rotation", Vec2.CODEC).orElse(Vec2.ZERO);
		if (to == null || at == null) {
			// Their dimension belonged to a mod that is gone.
			to = server.overworld();
			at = Vec3.atBottomCenterOf(to.getRespawnData().pos());
		}
		at = free(to, at);
		CompoundTag tag = all.copy();
		tag.store("Pos", Vec3.CODEC, at);
		tag.remove("Dimension");

		strip();
		ServerPlayer moved = p.teleport(new TeleportTransition(to, at, Vec3.ZERO, look.x, look.y, TeleportTransition.DO_NOTHING));
		if (moved == null || p.level() != to) throw new IllegalStateException(p.getPlainTextName() + " cannot be moved to " + to.dimension().identifier());
		ProblemReporter.Collector problems = new ProblemReporter.Collector();
		p.load(TagValueInput.create(problems, p.registryAccess(), tag));
		if (!problems.isEmpty()) Season.LOG.error("Some things of {} could not be read, they are still in the folder season_arena/done of the world: {}", p.getPlainTextName(), problems.getTreeReport());
		wear();
		// Hearts that come from something they wear were not there yet while loading.
		tag.getFloat("Health").ifPresent(p::setHealth);
		// They were crawling or swimming in a gap that is too low to stand in. Standing in it would hurt.
		if (!to.noBlockCollision(null, box(Pose.STANDING, at))) p.setPose(Pose.SWIMMING);
		tell(to);
	}

	/** Load changes everything on the server without a word to the player's game. */
	private void tell(ServerLevel level) {
		p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
		p.connection.resetPosition();
		p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, p.gameMode().getId()));
		p.onUpdateAbilities();
		server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), List.of(p)));
		level.updateSleepingPlayerList();
		server.getPlayerList().sendActivePlayerEffects(p);
		server.getPlayerList().sendAllPlayerInfo(p);
		p.connection.send(new ClientboundSetExperiencePacket(p.experienceProgress, p.totalExperience, p.experienceLevel));
	}

	/** Takes everything off that loading would not replace. */
	private void strip() {
		p.setCamera(p);
		p.stopRiding();
		p.ejectPassengers();
		p.stopUsingItem();
		p.setSprinting(false);
		if (p.isSleeping()) p.stopSleepInBed(true, true);
		p.closeContainer();
		p.inventoryMenu.setCarried(ItemStack.EMPTY);
		p.inventoryMenu.getCraftSlots().clearContent();
		p.removeAllEffects();
		p.clearFire();
		p.getInventory().clearContent();
		if (p.fishing != null) p.fishing.discard();
		dropPearls();
		// Loading only adds to these and never takes any away: whatever a round has done to their speed, size or reach would go home with them.
		for (AttributeInstance.Packed a : p.getAttributes().pack()) {
			AttributeInstance here = p.getAttribute(a.attribute());
			if (here == null) continue;
			here.removeModifiers();
			p.getAttributes().resetBaseValue(a.attribute());
		}
	}

	/** What they wear and hold counts again at once. Minecraft only looks at it when it changes, and a copy of the same helmet is no change. */
	private void wear() {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack worn = p.getItemBySlot(slot);
			if (!worn.isEmpty() && !worn.isBroken()) worn.forEachModifier(slot, (what, by) -> {
				AttributeInstance a = p.getAttribute(what);
				if (a == null) return;
				a.removeModifier(by.id());
				a.addTransientModifier(by);
			});
		}
	}

	@Override public void save() throws IOException {
		boolean host = server.isSingleplayerOwner(p.nameAndId());
		// The things of whoever opened the world are in level.dat, which only a full save writes.
		if (host) server.saveEverything(true, false, false);
		// Minecraft's own save only logs when it fails and does not wait for the disk, so this one is written here.
		Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
		Files.createDirectories(dir);
		// By now they have everything back. Something that cannot be written must not keep them out for ever; it is still in the folder "done".
		ProblemReporter.Collector problems = new ProblemReporter.Collector();
		Safe.put(dir.resolve(p.getStringUUID() + ".dat"), Safe.pack(write(problems)));
		if (!problems.isEmpty()) Season.LOG.error("Some things of {} cannot be saved: {}", p.getPlainTextName(), problems.getTreeReport());
		if (host) {
			Path level = server.getWorldPath(LevelResource.LEVEL_DATA_FILE);
			long there = NbtIo.readCompressed(level, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Data").getCompoundOrEmpty("Player")
				.getCompoundOrEmpty(AttachmentTarget.NBT_ATTACHMENT_KEY).getLongOr(LAST.identifier().toString(), 0);
			if (there != last()) throw new IOException("level.dat was not written");
		}
	}

	private static AABB box(Pose pose, Vec3 at) { return (pose == Pose.SWIMMING ? EntityDimensions.scalable(0.6F, 0.6F) : EntityType.PLAYER.getDimensions()).makeBoundingBox(at).deflate(1e-4); }

	/** Somebody may have built something where they stood: then straight up to the next free place. */
	private Vec3 free(ServerLevel level, Vec3 at) {
		level.getChunk(BlockPos.containing(at));
		if (level.noBlockCollision(null, box(Pose.SWIMMING, at))) return at;
		AABB box = box(Pose.STANDING, at);
		for (int up = 0; at.y + up <= level.getMaxY() + 1; up++) if (level.noBlockCollision(null, box.move(0, up, 0))) return at.add(0, up, 0);
		return at;
	}

	/**
	 * What somebody looks like inside, made of what they have at home: fresh and healthy, in survival mode, with copies of their things or empty hands.
	 * Only what is named here comes along, so nothing can slip in unnoticed.
	 */
	static CompoundTag dress(CompoundTag home, ServerLevel level, Vec3 at, float yaw, boolean own) {
		CompoundTag in = new CompoundTag();
		NbtUtils.addCurrentDataVersion(in);
		for (String key : List.of("UUID", "recipeBook", "seenCredits", "Tags", "CustomName", "CustomNameVisible", "Glowing", "data", "Team")) if (home.contains(key)) in.put(key, home.get(key).copy());
		if (own) for (String key : List.of("Inventory", "equipment", "SelectedItemSlot", "XpP", "XpLevel", "XpTotal", "XpSeed")) if (home.contains(key)) in.put(key, home.get(key).copy());
		in.store("playerGameType", GameType.LEGACY_ID_CODEC, GameType.SURVIVAL);
		in.store("Dimension", Level.RESOURCE_KEY_CODEC, level.dimension());
		in.store("Pos", Vec3.CODEC, at);
		in.store("Rotation", Vec2.CODEC, new Vec2(yaw, 0));
		return in;
	}

	/** The same for a game right where they are: with their own things, looking the same way, with a copy of their ender chest and whatever they have drunk. */
	static CompoundTag dress(CompoundTag home, Spot at) {
		CompoundTag in = dress(home, at.level, at.at, at.yaw, true);
		for (String key : List.of("EnderItems", "active_effects", "LastDeathLocation")) if (home.contains(key)) in.put(key, home.get(key).copy());
		in.store("Rotation", Vec2.CODEC, new Vec2(at.yaw, at.pitch));
		return in;
	}

	/** Right after going in. */
	void freshen() {
		if (p.gameMode() != GameType.SURVIVAL) p.setGameMode(GameType.SURVIVAL);
		p.setHealth(p.getMaxHealth());
		AttributeInstance shown = p.getAttribute(Attributes.WAYPOINT_TRANSMIT_RANGE);
		if (shown != null) shown.addOrUpdateTransientModifier(HIDDEN);
	}

	/**
	 * Everything that is only half with them goes into their pockets, because it would be lost or doubled otherwise: what they hold with the mouse, what lies in the crafting slots,
	 * a thrown trident, a flying pearl, leads. What does not fit waits for them until they are back.
	 */
	void pocket() {
		p.stopRiding();
		if (p.isSleeping()) p.stopSleepInBed(true, true);
		p.stopUsingItem();
		if (p.fishing != null) p.fishing.discard();
		List<ItemStack> loose = new ArrayList<>(), pockets = new ArrayList<>();
		// Closing a menu puts its things into the inventory and drops what does not fit. With empty pockets everything fits.
		int main = net.minecraft.world.entity.player.Inventory.INVENTORY_SIZE;
		for (int i = 0; i < main; i++) { pockets.add(p.getInventory().getItem(i)); p.getInventory().setItem(i, ItemStack.EMPTY); }
		try {
			p.closeContainer();
			p.inventoryMenu.removed(p);
		} finally {
			for (int i = 0; i < main; i++) {
				ItemStack got = p.getInventory().getItem(i);
				if (!got.isEmpty()) loose.add(got);
				p.getInventory().setItem(i, pockets.get(i));
			}
		}
		for (ThrownTrident t : p.level().getEntities(EntityType.TRIDENT, t -> t.getOwner() == p && t.pickup == AbstractArrow.Pickup.ALLOWED)) { loose.add(t.getPickupItemStackOrigin().copy()); t.discard(); }
		// A pearl that flies away comes back into the pocket; one that floats in bubbles is somebody's way home and stays.
		for (ThrownEnderpearl pearl : List.copyOf(p.getEnderPearls())) if (pearl.getDeltaMovement().horizontalDistanceSqr() > 1e-4) { loose.add(pearl.getItem().copyWithCount(1)); pearl.discard(); }
		for (Leashable l : Leashable.leashableLeashedTo(p)) { l.removeLeash(); loose.add(new ItemStack(Items.LEAD)); }
		for (ItemStack s : loose) if (!p.getInventory().add(s) || !s.isEmpty()) if (!s.isEmpty()) Give.to(server, p.getUUID(), s);
	}

	/** Where somebody stands. */
	record Spot(ServerLevel level, Vec3 at, float yaw, float pitch) {
		/** Where somebody comes back to, or null if that world is gone. */
		static Spot of(MinecraftServer server, CompoundTag all) {
			ServerLevel level = all == null ? null : all.read("Dimension", Level.RESOURCE_KEY_CODEC).map(server::getLevel).orElse(null);
			Vec2 look = level == null ? Vec2.ZERO : all.read("Rotation", Vec2.CODEC).orElse(Vec2.ZERO);
			return level == null ? null : all.read("Pos", Vec3.CODEC).map(at -> new Spot(level, at, look.x, look.y)).orElse(null);
		}
		static Spot of(ServerPlayer p) { return new Spot(p.level(), p.position(), p.getYRot(), p.getXRot()); }
	}

	/**
	 * For somebody who joined after a crash and got their things back. Right after joining, Minecraft still spawns what else was in their file: the boat or horse they sat on inside,
	 * with everything in its chest, and pearls that were flying there. It puts them on it wherever that was. All of it was only a copy, so it goes, and they go back to where they belong.
	 */
	void settle(Spot home) {
		Entity mount = p.getRootVehicle();
		if (mount != p) {
			List<Entity> gone = mount.getPassengersAndSelf().filter(e -> !(e instanceof Player)).toList();
			// Not stopRiding: that looks for a place to get off, and would make land in the real world a million blocks away for it.
			p.removeVehicle();
			// Not discard: a boat with a chest would drop what is in it.
			gone.forEach(e -> e.setRemoved(Entity.RemovalReason.UNLOADED_WITH_PLAYER));
		}
		dropPearls();
		if (mount != p || p.level() != home.level) p.teleport(new TeleportTransition(home.level, home.at, Vec3.ZERO, home.yaw, home.pitch, TeleportTransition.DO_NOTHING));
	}

	/** Pearls thrown inside must not carry anybody back in. Those at home stay where they are; Minecraft keeps them for the player. */
	private void dropPearls() { for (ThrownEnderpearl pearl : List.copyOf(p.getEnderPearls())) if (Fields.isArena(pearl.level())) pearl.discard(); }

	/** Nobody may look through the eyes of somebody who is about to leave, or they would be taken along. */
	static void lookAway(ServerPlayer from) {
		for (ServerPlayer o : from.level().players()) if (o != from && o.getCamera() == from) o.setCamera(o);
	}

	static boolean ready(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !p.hasDisconnected() && !p.isRemoved(); }
}
