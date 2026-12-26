package dev.season.events;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Everything the newspaper can write by itself. One line = headline | story. The names in braces are filled in.
 * Rule for new ones: laugh about the lava, the creeper or the paper itself, never about the person.
 */
public final class Headlines {
	/** @param id which template it is, so that it is not used again soon */
	record Text(String id, String headline, String body) {}

	private static final String DEATHS = """
		# lava
		Lava still hot, {name} confirms|Experts had suspected it for years. Thanks to one brave volunteer it is now certain.
		{name} takes a hot bath, regrets temperature|The bath had no edge, no stairs and no towel. Our reporter recommends water.
		Floor was lava, says {name}|Children's game turns out to be based on real events. {name} lost in the first round.
		# lava.rich
		Local miner falls in lava with {loot}|"I was only going to look over the edge," says {name}. The edge is fine. The {loot} are not.
		Lava lake now worth more than the bank|Somewhere at the bottom lie {loot}, donated by {name}. The lake has not said thank you.
		{name} feeds {loot} to lake|The lake was hungry, the bridge was one block wide, and nobody had put a water bucket in slot nine.
		# fire
		{name} wins prize for warmest coat|It burned for eight seconds. Water was three blocks to the left, eyewitnesses say.
		Campfire hugs back|{name} wanted to sit a little closer. The fire felt the same way.
		Smell of roast worries neighbours|It was not dinner. It was {name}, who is well again and slightly crisp.
		# fall
		Gravity beats {name}, stays undefeated|The match lasted {n} blocks. Gravity did not want to give an interview.
		{name} takes the fast way down|Stairs were available. So was a ladder. {n} blocks later both looked like good ideas.
		Ground arrives sooner than expected|{name} had planned to stop earlier. The ground, {n} blocks below, had other plans.
		{name} forgets to hold shift|Builders everywhere bow their heads for a moment. We have all been there, usually from less than {n} blocks.
		# wall
		Mountain refuses to move for {name}|The mountain was there first. Its lawyer calls the flight path "optimistic".
		{name} lands sideways|Air traffic control reports a perfect flight until the part with the wall.
		# drown
		{name} discovers that water has no air|The discovery took fifteen seconds. The way back to the surface would have taken fourteen.
		Fish shocked by visitor who stayed|"We told {name} to go up for air," says a cod, or would, if cods could talk.
		# hunger
		{name} forgets lunch, breakfast and dinner|Doctors call it an extreme diet. The bank would like to point out that it sells nothing to eat.
		Chicken farm next door goes unnoticed|{name} starved with a view of six chickens. The chickens declined to comment.
		# cactus
		{name} hugs cactus, cactus wins|It looked lonely. It was not. Three dimensional needles are still being removed.
		Desert plant named employee of the month|After its meeting with {name} the cactus did not even stop smiling.
		# berries
		{name} picks berries, berries pick back|Sweet, red and armed. The bush remains free.
		Snack turns into struggle|{name} only wanted one berry. The fox that lives there has seen it all before.
		# suffocate
		{name} becomes part of the wall|Interior designers are divided. The wall says it was a tight fit for everybody.
		Sand falls on {name}, sand not sorry|Digging straight up has critics. Today it has one more.
		# void
		{name} finds the end of the world, keeps going|There is nothing down there. {name} has checked all of it personally.
		Nothing found below bedrock|A thorough investigation by {name} brought no results and no {name}.
		# lightning
		Sky points at {name}|The chance is one in a great many. Congratulations are pouring in, together with the rain.
		{name} fully charged|Neighbours could briefly light three lamps. The electricity bill is still open.
		# crushed
		Heavy news for {name}|It came from above and it was not a letter. A helmet would have made a nice sound.
		Falling block lands exactly on the only person there|The rest of the plain was free. {name} was standing on the X.
		# frozen
		{name} stays cool to the end|The snow looked solid. It was the other kind.
		Leather boots back in fashion|{name} explains why, slowly, with blue lips.
		# blast
		{name} was testing something|The test is over. The result is round and four blocks deep.
		Big bang theory proven near {name}|A bright flash, a loud noise and then a very quiet {name}.
		# bed
		{name} tries to sleep in the wrong dimension|The mattress had been warned. Reviews of the hotel are mixed.
		Bed explodes, {name} loses sleep over it|The Nether remains unsuitable for naps. There is a reason nobody sells pillows there.
		# creeper
		Creeper gives {name} a very short speech|It began with "Sss" and that was already the end of it.
		{name} hears "Sss", thinks it is the kettle|There was no kettle. There is also no longer a wall on the east side.
		Green visitor leaves big impression|{name} was home. The creeper did not even wipe its feet.
		Hug offer from creeper ends as usual|{name} is the latest to accept. Nobody has ever left a second review.
		# zombie
		{name} invited to dinner, was the dinner|The host was slow, green and very interested in our reporter, who had to leave early.
		Zombie praised for patience|It walked towards {name} for a full minute with its arms out. In the end it got its hug.
		Night shift too much for {name}|The zombies were well rested. That, critics say, was the problem.
		# skeleton
		{name} makes a point, skeleton makes four|All of them with feathers at the other end.
		Archery club finds new target|Members describe {name} as "a good size" and hope for a return visit.
		Bone to pick with {name}|A skeleton with excellent aim and no hobbies settles an old argument.
		# spider
		{name} checks the ceiling too late|Eight eyes had seen it coming. {name}'s two had not.
		Spider wants to be friends, does it wrong|It jumped into {name}'s arms from six blocks away. Nobody is angry, only surprised.
		# enderman
		{name} loses staring contest|The tall gentleman blinks never. {name} blinked once.
		Tall stranger dislikes being looked at|{name} only wanted to see which block he was carrying. It was grass.
		# witch
		{name} samples local drinks|The bottles came by air. The witch asks for the empties back.
		Potion tasting ends early|{name} gives it one star. The witch laughed for eleven minutes.
		# blaze
		{name} warms up at the wrong fire|The fire could fly and throw things. In hindsight a clue.
		# ghast
		Giant floating baby cries at {name}|Then it threw something. {name} should have thrown it back.
		# piglin
		{name} forgets the gold|Fashion rules in the Nether are strict. One golden boot would have done.
		Pig-faced gentlemen ask {name} to leave|They asked with crossbows. It was over quickly and nobody got their gold.
		# slime
		{name} beaten by jelly|It got smaller with every hit, and there was more and more of it. Mathematics is to blame.
		# phantom
		{name} should have gone to bed|Three nights without sleep, then something with wings had an opinion about it.
		# silverfish
		{name} opens the wrong stone|Inside was a family. The family was at home.
		# guardian
		Fish with laser wins argument|{name} came with a sword. Nobody had mentioned the laser.
		# warden
		{name} whispers, is heard|The thing in the deep has no eyes and excellent manners: it came at once when called.
		Please be quiet, asks sign nobody put up|{name} opened one chest. The answer came out of the floor.
		# wither
		{name} meets three heads, agrees with none|It was a short talk. All three were speaking at the same time.
		# dragon
		Dragon one, {name} nil|The return match has been announced. The dragon has not started training.
		{name} arrives in the End, ends|The name should have been a hint, says our travel page.
		# golem
		{name} hits villager, meets his big friend|He is made of iron, brings flowers to children and does not discuss things.
		# bee
		{name} robs honey bank|The guards were small, stripy and many. Next time: a campfire underneath.
		# wolf
		Very good dog was having a bad day|{name} started it. The dog has accepted a bone and an apology.
		# llama
		{name} spat out of this world|The llama was standing there innocently. The llama always stands there innocently.
		# goat
		Goat disagrees with {name}'s position|The position was at the edge of a cliff. The goat has corrected it.
		# pillager
		{name} meets travelling salesmen with crossbows|They were not selling anything. That should have been the first hint.
		# player
		{other} and {name} settle it like grown-ups|With weapons. {other} was more grown up.
		{name} loses discussion with {other}|The argument was sharp, about one block long, and enchanted.
		Neighbourly visit gets out of hand|{other} came over to {name}'s place with bad intentions and good armour.
		# player.rich
		{other} finds {loot}, still warm|They were in the pockets of {name}, who would like them back.
		# magic
		{name} did not read the label|It said "harming". In small print, but it said it.
		{name} feels funny, then stops|Doctors suspect something from a bottle, a cloud or a rose.
		# other
		{name} leaves us, comes straight back|Nobody knows exactly how it happened. {name} is asking for the coordinates of the spot.
		Unusual end for {name}|Our reporter arrived late and found only a small cloud and a lot of loose items.
		# rich
		{name} scatters {loot} over the landscape|Finders are kindly asked to look surprised.
		{loot} looking for new owner|Last seen beside what used to be {name}. Five minutes, then they are gone for good.
		""";

	private static final String LIFE = """
		# deaths
		{name} dies {n} times, asks for loyalty card|Every tenth one should be free. The respawn point is thinking about a revolving door.
		Respawn point overworked because of {name}|{n} visits since the last issue. The bed has asked for a pay rise.
		{name} goes for the record: {n} deaths|Our statistics page had to be printed in a smaller type.
		# survived
		{name} falls {n} blocks, gets up, keeps walking|Witnesses clapped. The ground apologised.
		{n} blocks down and not a scratch worth mentioning|{name} calls it "a shortcut". The insurance calls it something else.
		{name} tests gravity over {n} blocks|Result: it works. Tester: works too, against all expectations.
		# survived.water
		Bucket saves {name} after {n} blocks|One second later and this page would look different.
		# bed.wrong
		{name} asleep in the bed of {other}|The bed was made, the owner was not informed. The pillow is still warm.
		Who has been sleeping in {other}'s bed?|Three bears were questioned and released. All signs point to {name}.
		{name} tries out mattress at {other}'s|Verdict: soft, nice view, a little too much of {other}'s things around it.
		# sale
		{name} sells for {n}, bank clerk needs to sit down|The coins had to be counted twice. The second time for fun.
		Cash register jams after visit from {name}|{n} in one go. The clerk has asked for a bigger drawer and a holiday.
		{name} arrives with full pockets, leaves with {n}|The queue behind had time to grow a beard.
		# pet
		Farewell, {item}|Beloved friend of {name}. Never asked for much, often stood in the doorway, always came along. The paper lowers its ears.
		{name} mourns {item}|There was nobody more loyal and nobody more often in the way. Bones and flowers may be left at the front door.
		# crash.open
		{name} cracks crate from the sky|Nobody knows who sent it. {name} did not ask for a return address.
		Falling star turns out to be luggage|{name} stood beside it for 45 seconds, whistled, and went home a little richer.
		It rained treasure and {name} had no umbrella|Only a good ear for locks. Rivals arrived in time to see the smoke.
		# crash.lost
		Treasure falls from sky, nobody picks it up|The crate waited politely and then burned down. The sky is said to be offended.
		# cart.robbed
		Money cart robbed in broad daylight|The driver remembers {name}, three knocks and a very sudden emptiness. The llamas saw everything and say nothing.
		{name} knocks three times, cart opens|"I thought it was the ticket inspector," says the driver. {n} in bags is on the move.
		Bank transport loses weight on the road|{name} helped with the unloading. Nobody had asked for help.
		# cart.safe
		Money cart arrives, driver bored|Nobody stopped him, nobody knocked. He would have had a speech ready.
		# cart.paid
		{name} brings lost money back to the bank|And was allowed to keep it. The bank calls this "good customer service".
		{name} arrives at the counter glowing and out of breath|The bag had the bank's own name on it. The clerk preferred not to notice.
		# fish.record
		{name} pulls {n} out of the water|It took both arms and one good story. The fish was bigger in the story.
		Monster in the pond: {n}|{name} says there is a second one. {name} always says there is a second one.
		{name} is king of the fishing hour with {n}|The other fish have been informed and are lying low.
		# fish.none
		Whole hour of fishing, not one fish|The fish held a meeting and agreed on a day off.
		# moon
		{name} empties pockets of {n} monsters|Under a full moon they carry money. Nobody knows what they would have bought.
		Full moon: monsters come with purses, leave without|The most went to {name}. The shops expect a good week.
		# moon.quiet
		Full moon passes, everybody stayed in bed|Monsters with full purses stood in front of locked doors and felt silly.
		# photo
		Photo of the day, seen by {name}|Our own photographer was asleep under a tree. We thank {name} and will wake him up.
		{name} had a camera, we did not|And that is why this picture is in the paper and ours is not. {name} gets a warm handshake.
		Reader sends photo, editor cries a little|It is so beautiful. Or the onions are to blame. In any case: thank you, {name}.
		{name} presses button at the right moment|We usually press it too late, or hold the camera the wrong way round. Please teach us.
		In pictures: {name} was there|Our art critic, a sheep, looked at it for a whole afternoon and did not leave.
		# wither.killed
		{name} beats the thing with three heads|It arrived loudly and left behind one star. Reviews may be written underneath the crater.
		# dragon.killed
		{name} slays dragon, egg left without parents|The End is quiet now, apart from several hundred tall gentlemen who do not want to be looked at.
		""";

	/** Things that make the front page only the first time somebody does them. The names are those of the game's own advancements. */
	private static final String FIRSTS = """
		# story/mine_diamond
		{name} finds first diamonds of the season|They are blue, they are shiny, and everybody has asked where exactly. {name} suddenly remembers nothing.
		Blue stones make {name} popular overnight|Friends who had not called for days are dropping by with cake.
		# story/enter_the_nether
		{name} opens door to very warm place|The door is purple and makes noises. Bring an umbrella, it rains fire.
		# story/enchant_item
		{name} reads aloud from strange book, pickaxe glows|Nobody understood a word. The pickaxe apparently did.
		# story/shiny_gear
		{name} now covered in diamonds|The rest of us are advised not to stand in the sun beside them.
		# story/cure_zombie_villager
		Miracle cure: {name} heals the undead|All it takes is a golden apple, a nasty drink and nerves of steel. The patient has already raised his prices.
		# story/follow_ender_eye
		{name} throws eye, follows it, finds stairs|The stairs lead down. They always lead down.
		# story/enter_the_end
		{name} jumps into hole full of stars|There was no sign, no railing and no way back. Naturally somebody had to.
		# nether/find_bastion
		{name} visits piglin castle|Interior: black. Mood: also black. The gold is lovely.
		# nether/find_fortress
		{name} finds fortress, nobody offers tea|The owners float, burn and throw things. Otherwise quite spacious.
		# nether/obtain_ancient_debris
		{name} digs up very old rubbish worth a fortune|It was lying around for ages. Now everybody is suddenly interested in archaeology.
		# nether/netherite_armor
		{name} wears the bottom of the Nether|It does not burn, it does not float, and it goes with everything.
		# nether/get_wither_skull
		{name} collects heads|There are supposed to be three of them. Neighbours are asked to move their valuables inside.
		# nether/summon_wither
		{name} builds figure out of sand, figure lives|It has three heads and none of them is happy. Please keep your windows closed.
		# nether/create_beacon
		{name} switches on light that reaches heaven|Pilots, if there were any, would be grateful.
		# nether/fast_travel
		{name} takes shortcut through hell|Eight times faster, forty times warmer. Season tickets are not planned.
		# nether/return_to_sender
		Ghast gets its own letter back|{name} returned it unopened and at speed.
		# nether/uneasy_alliance
		{name} takes ghast on holiday, holiday ends badly|It got to see the blue sky. For a moment.
		# nether/ride_strider
		{name} rides across lava on nervous animal|Steering is done with a mushroom on a stick. We have checked this twice.
		# nether/explore_nether
		{name} has seen all of the Nether|Best view: none. Best smell: also none. The photographs are red.
		# nether/distract_piglin
		{name} drops gold, becomes invisible|A cheap trick that works on piglins and, some say, on this editor.
		# nether/all_effects
		{name} is everything at once|Poisoned, strong, slow, fast, blind and glowing. Please do not touch.
		# end/kill_dragon
		{name} slays the dragon|She had lived there for a long time and had not finished her tea. The egg is up for adoption.
		# end/elytra
		{name} comes home with wings|They were hanging in a ship that hangs in the air. Ceilings are getting nervous.
		# end/dragon_egg
		{name} takes egg, egg moves|It is not for breakfast. We have asked.
		# end/levitate
		{name} goes up, up and up|A small shell with bad intentions is to blame. Coming down was not part of the plan.
		# end/find_end_city
		{name} finds city without a single restaurant|Plenty of towers, no benches. The residents throw things that make you float.
		# end/respawn_dragon
		{name} brings the dragon back|We had only just swept up. Some people cannot leave anything alone.
		# adventure/hero_of_the_village
		{name} saves village, gets discount|The bell has been rung, the raiders are gone and bread is cheap today.
		# adventure/totem_of_undying
		{name} dies, thinks better of it|A small golden doll with green eyes has handed in its resignation.
		# adventure/very_very_frightening
		{name} throws lightning at villager|He was only standing there. He is now a witch and wants to talk about it.
		# adventure/sniper_duel
		{name} hits skeleton from fifty blocks|It never knew where it came from. Usually it is the other way round.
		# adventure/bullseye
		{name} hits the exact middle|From thirty blocks, without looking surprised at all.
		# adventure/kill_all_mobs
		{name} has met them all, once|Every kind of monster, one of each. The collection is complete and very quiet.
		# adventure/adventuring_time
		{name} has been everywhere|Every meadow, every swamp, every beach. The shoes will be shown in the museum.
		# adventure/summon_iron_golem
		{name} stacks iron, puts pumpkin on top, makes friend|He says little. He helps with the shopping and throws intruders over the hedge.
		# adventure/two_birds_one_arrow
		{name} saves on arrows|Two phantoms, one shot. The economy page is delighted.
		# adventure/fall_from_world_height
		{name} jumps from the very top to the very bottom|The lift is still being built, so that was one way of doing it.
		# adventure/spyglass_at_dragon
		{name} asks whether that is an aeroplane|It was not an aeroplane.
		# adventure/kill_mob_near_sculk_catalyst
		{name} makes the floor grow|It is blue, it pulses, and it was not there yesterday. Please do not water it.
		# adventure/revaulting
		{name} opens locked box with ominous key|What was inside, {name} does not say. The grin says enough.
		# adventure/overoverkill
		{name} hits something very, very hard|Fifty hearts in one blow, from above, with a piece of iron on a stick.
		# husbandry/tame_an_animal
		{name} no longer lives alone|The new flatmate eats a lot, pays nothing and sits on the chest you need.
		# husbandry/fishy_business
		{name} catches fish, talks about nothing else|It was this big. No, this big.
		# husbandry/bred_all_animals
		{name} plays matchmaker for whole animal kingdom|Every kind, two by two. An ark has not been ordered.
		# husbandry/balanced_diet
		{name} has eaten everything, really everything|Including the rotten flesh and the spider eye. Kissing is off until Tuesday.
		# husbandry/obtain_netherite_hoe
		{name} makes most expensive hoe in history|The potatoes do not notice the difference. {name} does, and that is what counts.
		# husbandry/ride_a_boat_with_a_goat
		{name} goes boating with goat|Whoever it was that wanted this: the goat, apparently.
		# husbandry/whole_pack
		{name} now has all the dogs|All of them. The postman has handed in his notice.
		# husbandry/complete_catalogue
		{name} now has all the cats|Or the cats now have {name}. The contracts are not quite clear.
		# husbandry/axolotl_in_a_bucket
		{name} carries smiling thing in bucket|It is pink, it waves, and it would like to go back in the water please.
		# husbandry/place_dried_ghast_in_water
		{name} waters dry ghast|It looked at us, all grey and sad. After a bath it was quite another person.
		""";

	/** Small ads and notes that fill the columns. */
	private static final String FILLER = """
		# ad
		LOST: one minecart, last seen rolling downhill. Whoever hears it, please open the gate.
		FOR SALE: cobblestone. All of it. Please.
		WANTED: somebody who understands comparators. Must not explain, only repair.
		FOUND: one left boot, iron, with foot marks of a creeper. To be collected at the editor's.
		LESSONS in standing still, given by experienced villager. Also evenings.
		FOR RENT: hole in the ground, 1x2, dry, quiet neighbours. No pets, no torches.
		SWAP: six saddles for one horse that listens.
		MISSING since Tuesday: patience of a man who breeds turtles.
		SEEKING serious buyer for 4,112 wheat seeds. Not serious also fine.
		NOTICE: the well at the crossroads is not a toilet. This is the last time.
		CHOIR is looking for a bass. The ghast has turned us down.
		FOR SALE: map of the desert. Beige. Hardly used.
		HAIRDRESSER for sheep, all colours, walk-ins welcome.
		REWARD for whoever tells us which of the levers was the right one.
		DANCE EVENING for iron golems cancelled. Floor is being repaired.
		GIVE AWAY: 27 chickens. They were two.
		WANTED: door. Reason: zombies. Urgent.
		CORRECTION: yesterday we wrote that bedrock is soft. We had asked the wrong person.
		CORRECTION: the bridge is not "nearly finished". We apologise to everybody who used it.
		CORRECTION: the photograph showed a goat and not the mayor.
		TIP of the day: do not dig straight down. Tip of tomorrow: see today.
		TIP of the day: a bucket of water weighs nothing and saves everything.
		TIP of the day: count the creepers. Then count again.
		RECIPE: take three wheat. Put them beside each other. You are now a baker.
		RIDDLE: it is green, it is quiet, it stands behind you. Answer on the next page.
		HOROSCOPE for creepers: a new friendship will not last long.
		HOROSCOPE for miners: today is a good day to turn around.
		HOROSCOPE for villagers: hmm.
		HOROSCOPE for skeletons: you will meet a dog. Leave.
		HOROSCOPE for llamas: say it, do not spit it.
		SPORTS: snail race goes into its third week.
		SPORTS: boat on ice still faster than anything. Referee on foot has given up.
		CULTURE: man plays the same music disc for nine hours, calls it an exhibition.
		ECONOMY: price of dirt stable at nothing.
		SCIENCE: water still flows exactly seven blocks. Nobody knows who counted first.
		LETTERS: "The sun is square." We thank our reader for the hint and will look into it.
		# quote
		A villager who saw everything says: "Hmm." We have been asked to print that word for word.
		Eyewitnesses are asked to come to our office. Please bring your own chair, ours was a pig.
		An expert, asked by this paper, nodded for a long time and then left without a word.
		The authorities, that is a man with a hoe, are looking into it.
		More on this in our next issue, provided the printer finds the letter E again.
		Our photographer was there within minutes. Unfortunately he had only brought a painting.
		The nearest sheep has confirmed the story. The second nearest wanted wheat first.
		Opinions in the village are divided. One half was asleep, the other half was in the field.
		The bank has reacted calmly. The bank reacts calmly to everything, it is a counter.
		Readers who know more are asked to put a sign somewhere we can find it.
		Our legal department is a parrot and advises everybody to say nothing.
		A memorial bench is planned. So far there are two stairs and a trapdoor.
		# weather
		Sunny. Phantoms for the sleepless.
		Dry. Creepers in the shade.
		Rain wherever a roof is missing.
		Fog at the edge, as always.
		Clouds, square, moving west.
		Mild, apart from the lava.
		Wind from nowhere. Sails turn anyway.
		Snow above, regret below.
		Thunder. Please bring your pigs inside.
		Moon tonight: yes.
		Warm. The snow golem says goodbye.
		Partly cloudy, partly endermen.
		# motto
		All the news that fits in a chest
		Made from three sugar canes
		Never wrong for long
		We were there, slightly late
		Trusted by villagers. Hmm.
		Read it before it despawns
		""";

	private static final Map<String, List<Text>> STORIES = new HashMap<>();
	private static final Map<String, List<String>> LINES = new HashMap<>();
	private static final List<String> FIRST_IDS;

	static {
		read(DEATHS);
		read(LIFE);
		FIRST_IDS = List.copyOf(read(FIRSTS));
		String key = "";
		for (String line : FILLER.lines().map(String::strip).filter(s -> !s.isEmpty()).toList())
			if (line.startsWith("# ")) key = line.substring(2); else LINES.computeIfAbsent(key, k -> new ArrayList<>()).add(line);
	}

	private Headlines() {}

	private static Collection<String> read(String all) {
		Map<String, Boolean> keys = new LinkedHashMap<>();
		String key = "";
		for (String line : all.lines().map(String::strip).filter(s -> !s.isEmpty()).toList()) {
			if (line.startsWith("# ")) { keys.put(key = line.substring(2), true); continue; }
			int cut = line.indexOf('|');
			List<Text> texts = STORIES.computeIfAbsent(key, k -> new ArrayList<>());
			texts.add(new Text(key + "#" + texts.size(), line.substring(0, cut), line.substring(cut + 1)));
		}
		return keys.keySet();
	}

	/** The advancements that make news the first time. */
	public static List<String> firsts() { return FIRST_IDS; }
	static boolean has(String key) { return STORIES.containsKey(key); }
	static List<Text> of(String key) { return STORIES.getOrDefault(key, List.of()); }
	static int count() { return STORIES.values().stream().mapToInt(List::size).sum(); }
	static Collection<String> keys() { return STORIES.keySet(); }

	/** A template for this kind of story that was not used lately, or the one that was used longest ago. @param used oldest first */
	static Text pick(String key, List<String> used, Random random) {
		List<Text> all = of(key), fresh = all.stream().filter(t -> !used.contains(t.id)).toList();
		if (all.isEmpty()) throw new IllegalArgumentException("no story about " + key);
		if (!fresh.isEmpty()) return fresh.get(random.nextInt(fresh.size()));
		return all.stream().min(java.util.Comparator.comparingInt(t -> used.lastIndexOf(t.id))).orElseThrow();
	}

	/** Puts the words into the braces. */
	static String fill(String text, Map<String, String> words) {
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < text.length(); ) {
			int open = text.indexOf('{', i), close = open < 0 ? -1 : text.indexOf('}', open);
			if (close < 0) { out.append(text, i, text.length()); break; }
			out.append(text, i, open).append(words.getOrDefault(text.substring(open + 1, close), "somebody"));
			i = close + 1;
		}
		return out.toString();
	}

	/** The headline with its words. It starts with a capital letter, but players are spelled the way they spell themselves. */
	static String headline(Text t, Map<String, String> words) {
		String s = fill(t.headline, words);
		return t.headline.startsWith("{name}") || t.headline.startsWith("{other}") ? s : s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1);
	}

	/** Some lines of a kind of filler, none of them twice and none that is in {@code used}, as long as there are others. */
	static List<String> lines(String kind, int count, Collection<String> used, Random random) {
		List<String> all = new ArrayList<>(LINES.getOrDefault(kind, List.of()));
		java.util.Collections.shuffle(all, random);
		all.sort(java.util.Comparator.comparing(used::contains));
		return List.copyOf(all.subList(0, Math.min(count, all.size())));
	}
}
