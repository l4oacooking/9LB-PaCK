package dev.season.bank;

import java.util.Map;

/**
 * Something the bank buys, in all its forms. Forms that players can turn into each other share one stock and are counted in pieces: an iron ingot is 9 pieces, a nugget 1, a block 81.
 * @param name a title of its own, or empty for the name of the first form
 * @param price the usual price of the first form in dollars
 * @param depth how many of the first form 4 players can sell until the price is half
 * @param far hard to get in the first days, so the bank never asks for it
 * @param pieces item id without "minecraft:" to pieces, the main form first
 */
public record Thing(String id, String name, String kind, double price, double depth, boolean far, Map<String, Integer> pieces) {
	public String main() { return pieces.keySet().iterator().next(); }
	public int mainPieces() { return pieces.values().iterator().next(); }
	public double piecePrice() { return price / mainPieces(); }
	public double pieceDepth() { return depth * mainPieces(); }
	/** Sold one by one on purpose, never with "everything". */
	public boolean rare() { return kind.equals("rare"); }
}
