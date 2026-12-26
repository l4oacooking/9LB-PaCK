package dev.season.bank;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the bank buys: {@code data/season/prices.json}, in the order of the file. */
public final class PriceTable {
	private final Map<String, Thing> things = new LinkedHashMap<>();
	private final Map<String, Thing> byItem = new HashMap<>();

	public PriceTable(Reader json) {
		for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(json).getAsJsonObject().entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			Map<String, Integer> pieces = new LinkedHashMap<>();
			o.getAsJsonObject("pieces").entrySet().forEach(p -> pieces.put(p.getKey(), p.getValue().getAsInt()));
			Thing t = new Thing(e.getKey(), o.has("name") ? o.get("name").getAsString() : "", o.get("kind").getAsString(), o.get("price").getAsDouble(), o.get("depth").getAsDouble(),
				o.has("far") && o.get("far").getAsBoolean(), Collections.unmodifiableMap(pieces));
			if (pieces.isEmpty() || t.price() <= 0 || t.depth() <= 0 || pieces.values().stream().anyMatch(n -> n < 1)) throw new IllegalArgumentException("prices.json: " + t.id());
			things.put(t.id(), t);
			for (String item : pieces.keySet()) if (byItem.put(item, t) != null) throw new IllegalArgumentException("prices.json has " + item + " twice");
		}
	}

	/** The table in the mod's jar. */
	public static PriceTable load() {
		try (Reader r = new InputStreamReader(PriceTable.class.getResourceAsStream("/data/season/prices.json"), StandardCharsets.UTF_8)) { return new PriceTable(r); }
		catch (IOException e) { throw new IllegalStateException(e); }
	}

	public Collection<Thing> things() { return Collections.unmodifiableCollection(things.values()); }
	/** Or null. */
	public Thing thing(String id) { return things.get(id); }
	/** What this item belongs to, or null if the bank does not buy it. */
	public Thing of(String item) { return byItem.get(item); }
}
