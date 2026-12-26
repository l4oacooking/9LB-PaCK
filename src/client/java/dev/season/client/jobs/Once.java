package dev.season.client.jobs;

import dev.season.client.ClientNet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;

/** Sends what a click asks for only once: a double click may not order, pay or deliver twice. The next click counts when the server has answered. */
final class Once {
	/** A double click is faster than this. If the server never answers, one can try again after the longer time. */
	static final long DOUBLE = 400, LOST = 10_000;
	private long at = -LOST;
	private boolean waiting;

	boolean ready() { return Util.getMillis() - at > (waiting ? LOST : DOUBLE); }

	void send(CustomPacketPayload m) {
		if (!ready()) return;
		at = Util.getMillis();
		waiting = true;
		ClientNet.send(m);
	}

	void answered() { waiting = false; }
}
