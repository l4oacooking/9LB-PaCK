package dev.season.test.arena;

import com.mojang.authlib.GameProfile;
import dev.season.api.Money;
import dev.season.arena.Arena;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A player without a game behind them. They join through Minecraft's own code, with the file they have on the disk, and leave through it.
 * Fabric's own test player is always in creative mode, which would hide half of what can go wrong here.
 */
final class Friend {
	/** Says how somebody is moving or counts by itself; not something one can own. */
	private static final Set<String> PASSING = Set.of("Motion", "OnGround", "fall_distance", "warden_spawn_tracker", "foodTickTimer", "Air", "Fire", "HurtTime", "HurtByTimestamp", "PortalCooldown", "TicksFrozen", "SleepTimer", "Brain", "attributes", "recipeBook", "fabric:attachments");

	final GameProfile profile;
	/** Where they stand at home. */
	final Vec3 at;
	/** Null while they are not on the server. */
	ServerPlayer p;
	/** Everything they had in the moment before they went in. */
	CompoundTag home;
	/** How often they went in and came back while they were on the server. */
	int in, back;
	/** False if something is meant to be different afterwards. */
	boolean same = true;
	private PrepareSpawnTask task;
	private boolean held, fresh;

	Friend(String name, Vec3 at) { this.at = at; profile = new GameProfile(UUID.randomUUID(), name); }

	UUID id() { return profile.id(); }
	long money(MinecraftServer server) { return Money.balance(server, id()); }
	int count(Item item) { int n = 0; for (ItemStack s : p.getInventory()) if (s.is(item)) n += s.getCount(); return n; }

	/** Call it every tick until it is true. */
	boolean joins(MinecraftServer server) {
		if (task == null) { task = new PrepareSpawnTask(server, new NameAndId(profile)); task.start(packet -> {}); }
		if (!task.tick()) return false;
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		p = task.spawnPlayer(connection, CommonListenerCookie.createInitial(profile, false));
		task.close();
		task = null;
		fresh = true;
		return true;
	}

	/** For somebody who joins for the first time. */
	void settleDown(ServerLevel level) {
		if (p.level() != level) throw new IllegalStateException("They did not start in the real world");
		p.setGameMode(GameType.SURVIVAL);
		p.connection.teleport(at.x, at.y, at.z, 30, 10);
		p.connection.resetPosition();
	}

	/** The connection breaks. */
	void loses() {
		if (p == null) return;
		p.connection.onDisconnect(new DisconnectionDetails(Component.literal("Connection lost")));
		p = null;
		held = false;
	}

	/** At the end of every tick: what their own game and the listener of the connection would do, and a look at whether everything has come back. */
	void tick() {
		if (p == null) return;
		boolean holds = Arena.holds(p);
		if (held && !holds) {
			back++;
			List<String> wrong = differences(home, everything());
			if (same && !wrong.isEmpty()) throw new IllegalStateException(profile.name() + " did not get everything back: " + String.join("; ", wrong));
		}
		if (!held && holds) in++;
		held = holds;
		p.hasChangedDimension();
		p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		if (!fresh) {
			ServerLevel level = p.level();
			Vec3 was = p.position();
			p.doTick();
			// Without a game behind them they would fall. Minecraft puts them back in the same way, because the player's game decides where they are.
			if (p.level() == level && p.position().distanceToSqr(was) < 16) p.absSnapTo(was.x, was.y, was.z, p.getYRot(), p.getXRot());
			p.setDeltaMovement(Vec3.ZERO);
		}
		fresh = false;
		if (!holds) home = everything();
	}

	CompoundTag everything() {
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
		p.saveWithoutId(out);
		return out.buildResult();
	}

	/** Everything that is not the same, so also what nobody thought of. */
	static List<String> differences(CompoundTag was, CompoundTag is) {
		List<String> wrong = new ArrayList<>();
		Set<String> keys = new TreeSet<>(was.keySet());
		keys.addAll(is.keySet());
		keys.removeAll(PASSING);
		// Somebody who has never enchanted has 0 here, and Minecraft makes a number up for them whenever their file is read.
		if (was.getIntOr("XpSeed", 0) == 0) keys.remove("XpSeed");
		for (String key : keys) if (!java.util.Objects.equals(was.get(key), is.get(key))) wrong.add(key + " was " + was.get(key) + " and is " + is.get(key));
		CompoundTag extrasWas = was.getCompoundOrEmpty("fabric:attachments").copy(), extrasIs = is.getCompoundOrEmpty("fabric:attachments").copy();
		extrasWas.remove("season:arena_last");
		extrasIs.remove("season:arena_last");
		if (!extrasWas.equals(extrasIs)) wrong.add("what mods keep with them was " + extrasWas + " and is " + extrasIs);
		if (!book(was).equals(book(is))) wrong.add("the recipe book was " + was.get("recipeBook") + " and is " + is.get("recipeBook"));
		// Minecraft writes them in any order, and those that are only looked at once show up with their normal number.
		Map<String, CompoundTag> before = attributes(was), now = attributes(is);
		now.forEach((id, a) -> { if (!before.containsKey(id) && !a.getListOrEmpty("modifiers").isEmpty()) wrong.add(id + " is new: " + a); });
		before.forEach((id, a) -> { if (!a.equals(now.get(id))) wrong.add(id + " was " + a + " and is " + now.get(id)); });
		return wrong;
	}
	/** The recipes are written in any order, too. */
	private static Map<String, Object> book(CompoundTag all) {
		Map<String, Object> out = new HashMap<>();
		CompoundTag book = all.getCompoundOrEmpty("recipeBook");
		for (String key : book.keySet()) out.put(key, book.get(key) instanceof ListTag l ? Set.copyOf(new java.util.HashSet<Tag>(l)) : book.get(key));
		return out;
	}
	private static Map<String, CompoundTag> attributes(CompoundTag all) {
		Map<String, CompoundTag> out = new HashMap<>();
		for (Tag t : all.getListOrEmpty("attributes")) if (t instanceof CompoundTag c) out.put(c.getStringOr("id", "?"), c);
		return out;
	}
}
