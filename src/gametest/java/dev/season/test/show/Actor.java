package dev.season.test.show;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * A test player that everybody can see: a real player of the server without a game behind them. They walk, fall, jump over steps, look, hit and use things like a player does.
 * Everything here is for the server's thread, so call it inside Studio.server(...) or from Actor.each.
 */
public final class Actor {
	public final GameProfile profile;
	/** Null until they have joined. */
	public ServerPlayer p;
	/** Called every tick after they have moved, for whoever wants to think for them. Null: they only do what walk and look say. */
	public Consumer<Actor> each;
	/** Blocks per tick: walking .216, running .281. */
	public double speed = .216;
	/** False: no gravity and no pushing, for somebody who sits or hangs somewhere. */
	public boolean falls = true;
	private Vec3 goal;
	private Entity follow, watch;
	private double fall;
	private PrepareSpawnTask task;
	private boolean fresh;

	/** look: 0 to 17, one of Minecraft's own skins (9 people, each with wide or slim arms). */
	Actor(String name, int look) {
		UUID id = UUID.nameUUIDFromBytes((name + "0").getBytes());
		for (int i = 1; Math.floorMod(id.hashCode(), 18) != look; i++) id = UUID.nameUUIDFromBytes((name + i).getBytes());
		profile = new GameProfile(id, name);
	}

	public UUID id() { return profile.id(); }

	boolean joins(MinecraftServer server) {
		if (p != null) return true;
		if (task == null) { task = new PrepareSpawnTask(server, new NameAndId(profile)); task.start(packet -> {}); }
		if (!task.tick()) return false;
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		p = task.spawnPlayer(connection, CommonListenerCookie.createInitial(profile, false));
		task.close();
		task = null;
		fresh = true;
		p.setGameMode(GameType.SURVIVAL);
		return true;
	}

	void leaves() { if (p != null) { p.connection.onDisconnect(new DisconnectionDetails(Component.literal("Bye"))); p = null; } }

	/** Puts them there at once, looking at yaw (0 south, 90 west, 180 north, -90 east). */
	public Actor at(double x, double y, double z, float yaw) {
		p.connection.teleport(x, y, z, yaw, 0);
		p.connection.resetPosition();
		p.setYHeadRot(yaw);
		p.setYBodyRot(yaw);
		p.setDeltaMovement(Vec3.ZERO);
		goal = null; follow = null; fall = 0;
		return this;
	}
	/** Goes there on foot, in a straight line, and jumps over single blocks. */
	public Actor walk(double x, double z) { goal = new Vec3(x, 0, z); follow = null; p.setSprinting(false); speed = .216; return this; }
	public Actor run(double x, double z) { walk(x, z); p.setSprinting(true); speed = .281; return this; }
	public Actor chase(Entity who) { goal = null; follow = who; p.setSprinting(true); speed = .281; return this; }
	public Actor stop() { goal = null; follow = null; p.setSprinting(false); return this; }
	public boolean there() { return goal == null && follow == null; }
	public Actor look(double x, double y, double z) { watch = null; face(new Vec3(x, y, z)); return this; }
	/** Keeps looking at somebody. */
	public Actor watch(Entity who) { watch = who; return this; }
	private void face(Vec3 to) {
		Vec3 d = to.subtract(p.getEyePosition());
		p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
		p.setYHeadRot(p.getYRot());
	}
	public Actor holds(ItemStack s) { p.setItemInHand(InteractionHand.MAIN_HAND, s); return this; }
	public Actor holds(Item i) { return holds(new ItemStack(i)); }
	public Actor offHand(Item i) { p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(i)); return this; }
	/** Helmet, chestplate, leggings, boots; null leaves one out. */
	public Actor wears(Item head, Item chest, Item legs, Item feet) {
		EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
		Item[] items = { head, chest, legs, feet };
		for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], items[i] == null ? ItemStack.EMPTY : new ItemStack(items[i]));
		return this;
	}
	/** Moves the arm, as with a hit that hits nothing. */
	public Actor swing() { p.swing(InteractionHand.MAIN_HAND, true); return this; }
	public Actor hit(LivingEntity who) { face(who.getEyePosition()); p.attack(who); p.swing(InteractionHand.MAIN_HAND, true); return this; }
	public Actor sneak(boolean on) { p.setShiftKeyDown(on); p.setPose(on ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING); return this; }
	public Actor jump() { if (p.onGround()) fall = .42; return this; }

	void tick() {
		if (p == null) return;
		p.hasChangedDimension();
		p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		if (fresh) { fresh = false; return; }
		var level = p.level();
		Vec3 was = p.position();
		p.doTick();
		if (p.level() != level || p.position().distanceToSqr(was) > 16) { fall = 0; return; }
		p.absSnapTo(was.x, was.y, was.z, p.getYRot(), p.getXRot());
		if (!p.isAlive() || p.isSpectator() || p.isPassenger()) return;
		Vec3 to = follow != null ? follow.position() : goal, step = Vec3.ZERO;
		if (to != null) {
			Vec3 way = new Vec3(to.x - was.x, 0, to.z - was.z);
			double far = way.length();
			if (far < (follow != null ? 1.6 : .25)) { if (follow == null) goal = null; }
			else {
				step = way.scale(Math.min(speed, far) / far);
				p.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
				if (watch == null) p.setYHeadRot(p.getYRot());
			}
		}
		if (falls) {
			// Pushes and hits still move them.
			Vec3 push = p.getDeltaMovement().multiply(1, 0, 1);
			p.setDeltaMovement(push.scale(p.onGround() ? .55 : .9));
			fall = p.isInWater() ? Math.max(-.05, fall) + .03 : p.onGround() && fall <= 0 ? -.08 : (fall - .08) * .98;
			p.move(MoverType.SELF, new Vec3(step.x + push.x, fall, step.z + push.z));
			if (p.horizontalCollision && p.onGround() && to != null) fall = .42;
			if (p.verticalCollision && !p.onGround() && fall > 0) fall = 0;
		}
		if (watch != null && watch.isAlive()) face(watch.getEyePosition());
		if (each != null) each.accept(this);
	}
}
