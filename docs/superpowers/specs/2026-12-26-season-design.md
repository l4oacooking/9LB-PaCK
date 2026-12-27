---
type: decision
date: 2026-12-26
project: minecraft-season
status: active
tags: [minecraft, design, economy, tournaments]
---
# Season: the plan

A Fabric mod for Minecraft 1.21.11 for one survival server: 4 to 8 friends, about 14 days, player-made shops at a spawn they build themselves, and real money instead of diamonds. The user said "go ahead" on 2026-12-26; every wish and every rejected idea is in `ideas.md`.

**One jar, twelve parts.** Every part has its own folder, entrypoint, art file and tests, and talks to the others only through `dev.season.api`. How to build: `docs/building.md`.

## Rules for every part
1. It stays vanilla Minecraft: no superpowers, no flying, no new ores or mobs to fight. New things look as if they belong.
2. Everything by right-click, in a menu or on the phone. **Never** a chat message, never a command a player must type. One exception, wished by the user on 2026-12-27: the big games that start by themselves are announced in the chat, with a bar at the top. Tell players things with `Notify`, big moments with `News`.
3. No building ever appears by itself. Players build, then place a block that gives the place its meaning.
4. No crowds of NPCs.
5. No small fixed limits. Every limit has a reason that the menu can say in one sentence.
6. Nobody loses items or money through the mod: not by a crash, a full inventory, a lost connection or an unloaded chunk. One exception: the entry fee of a tournament or race is lost for whoever leaves in the middle, because the server cannot tell a lost connection from a closed game. Money and items change hands in one step on the server.
7. The server decides everything and checks every message. A player in a tournament (`Away.is`) cannot sell, pay, collect or earn anything.
8. Looks matter: walnut, brass and cream, real objects, detailed textures. Menus say what to do when they are empty.
9. Every item a player can make has a recipe. War is on from the start: no peaceful first days.
10. Time is `Clock`: 1 game day = 20 minutes of play, runs only while somebody plays.

## 1. bank
- **Price** of one piece = `base / (1 + (sold / depth)^2)`. `sold` = pieces sold to the bank by everybody: each sale counts fully for 2 game days, then fades in a straight line to nothing at 5 game days. One price for the whole server. Selling many at once goes down the curve piece by piece, so splitting a sale changes nothing.
- `depth` is given for 4 players and grows with how many play: `depth * clamp(players of the last 5 game days, 2, 8) / 4`.
- **Raw things only**, about 120 of them, in `data/season/prices.json`: ores and ingots, logs, crops, stone kinds, mob drops, rare finds (wither skeleton skull $1000 depth 5, nether star, elytra, heart of the sea, echo shard, trident, dragon head, totem...). A diamond is $50 and a stack hardly moves its price (user, 2026-12-27: selling stacks of diamonds is normal, and everybody would be broke otherwise). Emerald starts low on purpose, villagers make it endless. Crafted things (golden carrots, tools, enchanted books, rockets, bread, glass) are refused with "Sell this in a shop". Things that turn into each other share one stock and count in pieces: ingot 9 nuggets, block 9 ingots, raw ore, hay bale 9 wheat, and so on; no loop of crafting and selling may ever make money.
- **Bank counter**: a beautiful walnut and brass counter with a small grille. Cheap recipe from the first day (planks, copper or stone). Right-click: your things on the left that the bank buys, the price of each and how far it is from the usual price; click to sell one stack, all of a kind, or everything. Shows what a sale would bring before it is made.
- **Demand**: every 3 game days the bank needs one thing and pays double (the base doubles, the curve stays) for 1 game day. Notification and news.
- **Loans**, designed by the user: borrow on the phone, pay back 20% more. Nothing is taken from houses and nobody collects: whatever is earned by selling to the bank or in shops first goes to the loan until it is paid. Borrow 5,000, sell for 10,000: the bank keeps 6,000, 4,000 arrive. One loan at a time. Limit: half of everything earned so far, at least $500. Also "Pay back now".
- **App "Bank"**: balance big, history, send money to a friend (pick from a list, type the amount, confirm), prices with search and a small curve of the last 5 game days, loan page, richest players.
- Implements `Prices`.

## 2. market
- **Shop item** (user, 2026-12-27, instead of the stall): players build their own shops and put `season:market_display` into them, on the floor, at a wall or under a ceiling. Only the thing that is sold can be seen, in 3D, with nothing around it; aiming at it shows name, price and how many are left. 2 from an item frame and a gold nugget. Only the owner can take it away, and it and the stock go into their pockets. Everything below holds for both; stalls that already stand go on working, but cannot be crafted any more.
- **Shop** (the old stall): a stall block, facing the customer, with the goods shown on it. The owner right-clicks to fill it (27 slots), sets the price for a chosen amount of one kind of item; a shop sells one kind per stall, several stalls make a shop. Others right-click to buy 1x, 5x or all. Works while the owner is offline. Shows "sold out". The money arrives as `Source.SHOP`. Only the owner can break it or open the stock; it drops its contents. Explosions do not destroy it.
- **Licences**: 14 groups: wood and planks; stone and bricks; glass and colours; food; farm animals (spawn-ready things like eggs, wool, leather, honey); enchanted books; potions; tools and armour; redstone; rockets and elytra; Nether things; End things; plants and decoration; lights and furniture. The group of an item is decided by one tested class. Raw things the bank buys that are in no group may be sold by anybody.
- Every licence belongs to one player. The first is free, picked at once. Further ones cost $2,000, $5,000, $10,000, then $10,000 more each. Taking a paid one opens bidding for 5 minutes of play: nobody else bids, it costs the price; otherwise the highest bid wins and is paid. Money for a bid is put aside and given back.
- On the phone: sell a licence to a friend for a price (they accept), lend it (both may use it) and take it back, give it up. Not used for 15 game days while the owner was playing: it goes back, with a warning 3 game days before.
- A stall for goods without the licence tells the owner which one they need and opens the app there. Handing things over without a stall is always possible, nobody can stop it.
- **App "Market"**: all stalls of the world with goods, price, owner and where they are (search); licences.

## 3. jobs
- **Jobs from the bank**: up to 6 small orders, like "2 stacks of sand, $110", "20 cooked cod", "breed 10 cows", "travel 2000 blocks by boat", mixed from about 40 kinds that the game can check by itself, a new one 15 minutes of play after one is done (otherwise they would be endless money) or when it was not done for 3 game days. Pay clearly better than selling the same goods to the bank (at least 1.6x of the base price) but limited to the amount. Goods are handed in from the inventory on the phone.
- **Orders from players**: "10 stacks of sand for $500". The money is put aside when it is posted; whoever delivers gets it, the goods reach the poster with `Give`. Part deliveries are paid in part. Can be taken back.
- **Catch-up pay**: the first job of each real day pays double, and the app says so.
- **Bounties on players**, also anonymous, from $200, war from day one: put money on somebody's head. The target is told "Someone put $2,000 on you" (with the name if it is not anonymous). It runs for 3 game days that the target is online. Another player who kills the target gets the money and a **trophy head** of the target with a brass plate; the target does not lose items or experience for that death and wakes up at their respawn place. The one who paid gets nothing for doing it. If the target survives, they get half and the other half is gone. The target can pay 25% of the bounty to learn who it was. Several bounties add up. Tournament deaths do not count.
- **Apps "Jobs" and "Bounties"**; a WANTED poster item to hang up with the face, the sum and the time left.

## 4. workers
- **A worker** is a person of their own, not a villager who trades: 3 to 5 live in every village (by the number of houses), beside the road, with a name, a trade tool, a mood and Pakistani clothes (shalwar kameez, three looks for every trade). Villages found before get the missing ones once, when a player comes near. If something took one of them they are back after some game days. Breeding villagers never makes workers. They do not despawn.
- Right-click: a menu with their portrait and what they can do. **Dig**: they hand you a marking stick; right-click two corners, a glowing box shows the volume, sneak + right-click clears it; then depth or height can be changed in the menu. **Gather**: pick from normal things only (logs, stone kinds, sand, gravel, clay, dirt, crops, wool, flowers, coal...), up to 10 stacks. Never diamonds, never rare things; the menu says "I don't do treasure".
- **Price** first: by the volume and hardness, or for goods at least 1.8 times what the bank would pay now *and* 1.8 times the base price. Slow, normal and fast cost 0.8x, 1x and 1.8x and take accordingly.
- **Haggling** with buttons ("A little less", "Half!", "My last offer"): each worker has a hidden patience and a lowest price. Every push may lower it a bit, too many make them angry: the price goes up, and then they are done with you for 2 game days. Faces and short lines show the mood, funny ones. A deal is remembered: good customers get a little discount.
- Money is paid when the deal is made; if the job cannot be finished, the rest is paid back.
- **Digging** is real and visible: they walk there, break block by block from the top down with the right tool in hand and the sounds and cracks, put everything into a chest you choose (or drop it at the edge if there is none or it is full), never dig bedrock, containers, blocks with contents, or anything in somebody else's territory (`Homes`). Ores they find stay in the wall and are marked for you with a small lantern-like glow until you come. Liquids that run in are closed with cobblestone. They keep the chunk they work in loaded, go on after a restart and need no light.
- **Gathering**: they stay where they are. After the time the goods are in the pockets of whoever paid, wherever that player is; what does not fit waits for them. The phone tells it.
- **Coming home** (user, 2026-12-27): "Come with me" and they follow on foot, "Stay here" and they live and work there, "Go back to your village" and they go. Free, at most 3 for each player, never on somebody else's land, and only their player can send them away. Left behind they vanish unseen and come up from behind, also through portals and after boats. If their player is gone for 5 game days they go home. Their place in the village is filled again after 4 game days. They do not open doors.
- They cannot be killed for money or items; hit them and they walk off, offended.

## 5. missions
- **Secret missions**: the phone gives one or two of the online players a silly secret task at a time (nobody is told that one is running, only who has it), every 2 to 4 game days, with 1 game day to do it. Pay $300 to $1,500 by difficulty. Refuse without punishment.
- **Being caught**: the mission key **B** (changeable), only for this. Point at a player within 6 blocks and press it: if they have a mission right now and are close to doing it (in your territory, or within 16 blocks of you while it runs), they are busted: mission over, you get half of the pay. Wrong: it costs you $50 and the key rests for 1 minute. Pressing it on a planted thing in your territory busts whoever planted it. Nothing on the screen may give a mission away; no sound for others.
- At least 14 missions that the game can check: sleep in a friend's bed; hide a rubber duck (given for it) in a friend's territory so that it stays 1 game day; stand right behind a friend for 30 seconds without them looking at you; get a friend to give you a cake; steal nothing but swap a flower in a friend's pot; sit in a boat with a friend for a minute; make a friend hit you with a snowball or fish; put a sign with a compliment at their home; ring a bell in their territory at night; get two friends to sneak at the same time near you; put a carved pumpkin on in front of a friend for 1 minute; take a photo of a friend unseen, only if Groovebox is there; and so on.
- The victim is told afterwards what happened ("Someone slept in your bed"), and the best end up in the news.
- **Home sign**: a nameplate block players put at their home; the 24 blocks around are their territory (`Homes`). One each; the newest counts. Shows the owner's name. **Town stone**: a stone block with a brass plate at the spawn they built; right-click with confirmation makes it the place where everybody without a bed wakes up. Can be moved.
- **App "Missions"**: the current one with the time left, done and busted ones, how the key works; **App "Home"**: homes on a small map, friends and distances.

## 6. arena
- Runs tournaments. Anybody starts one on the phone at any time: pick the game, own items or equal, entry fee (may be 0). Everybody online gets a notification and a small "Join" window with a 60 second countdown; joining and leaving are one click. Starts early when everybody has answered. Not enough players: money back.
- **The real world is never touched.** Two dimensions, `season:arena_wild` (natural land, a fresh place 10,000 blocks further for every match) and `season:arena_void`. SPAWN_COPY copies the area around the world's respawn point block by block over some ticks into the void dimension (containers empty, no entities, no portals) and keeps the light right. After a match its chunks are cleared or never used again.
- **Safekeeping**: before a player goes in, everything they are is written to disk in one step: inventory, armour, offhand, cursor and crafting slots, ender chest, experience, health, food, effects, game mode, place, respawn point, statistics that matter. They get it back on leaving, on a lost connection, after a crash and on the next join, exactly once: no way to double or lose anything. Pets and vehicles stay behind. This has the most tests of all.
- Inside: no portals, no ender pearls out of the border, ender chests closed, nothing from inside comes home; deaths never count in the real world; no advancements, no phone selling (`Away`). Keep what they see right: border, title, side board, compass bar, spectators with a list of the living.
- Prize = all entry fees plus $100 from the bank for every player who was in it for 3 minutes (less for less time, so nobody starts and leaves for money), at most once per 2 game days per kind of game with bank money, so that nobody farms it. Winner in the news.
- Implements `Match`. First two games: **Last one alive** (WILD or SPAWN_COPY, own items or equal; whoever dies goes on as a hunter with a compass to the living, cannot win; the border shrinks; the last one takes the pot) and **Hunger games** (WILD, start with nothing on a ring around chests in the middle, 30 seconds of peace, more chests around, one refill, shrinking border).
- **App "Tournaments"**: games with rules, start, who won what, a list of the best.

## 7. games (on the arena)
- **Manhunt**: one runner, everybody else hunts with a compass. The runner has a head start of 60 seconds and wins by staying alive for 12 minutes. The roles are drawn; with 6 or more there are two runners.
- **Item race**: WILD; the same list of 5 things to find for everybody, from easy to hard, checked in the inventory, ticks appear on the side board.
- **Hide and seek**: SPAWN_COPY; hiders get 60 seconds, the seekers cannot see meanwhile; found by a hit; found ones seek too. Hiders glow for a moment every 2 minutes after half of the time.
- **Monster waves**: together; 10 waves that get harder, a short rest with a chest in between; all win if they last, the prize grows with the wave.
- **Falling floor**: VOID; three floors of blocks that fall away shortly after you step on them; the last one standing wins.

## 8. races (on the arena, and in the real world)
- **Parkour and boat races on tracks that players build in the real world**: a start plate, numbered checkpoint plates and a finish plate, linked with a track book. Right-click the start: a race with countdown for everybody standing there, or alone against the clock. Falling or a button sends you back to the last checkpoint. Best times on a board block at the track and in the app. The builder gets 20% of the entry if they ask for one. Here people keep their own things and nothing is copied. Elytra, pearls and wind charges make a run invalid.
- **Spleef** (VOID): snow floors in layers, a shovel, snowballs from broken snow, last one standing.
- **Build battle** (VOID): each player a plot of their own, one theme from about 60, 10 minutes, creative-like supply of blocks but only for this, then everybody is shown each plot and votes 1 to 5 (not for their own); the best wins.
- **Pig race** (VOID): a straight sand track with fences, saddled pigs and carrots on a stick, three laps, boosts.

## 9. events
- **Surprise events** in the real world, about every 3 to 5 game days while 2 or more play, never in anybody's territory, never leaving a building or a crater behind:
  **Treasure crash**: a light falls from the sky, everybody gets a compass bar to the area 300 to 800 blocks from the middle of the players; a smoking crate with a lock that takes 45 seconds of standing beside it; the loot is worth it but nothing game-breaking; the crate is gone afterwards.
  **Money cart**: a llama-drawn or horse-drawn cart with one driver travels between two places for 10 minutes; stop it (block the road, hit the lock 3 times) and grab money bags, which must be carried to a bank counter; whoever carries one is slowed a little and glows; dying drops it.
  **Fishing hour** and **night of the full moon**: for one hour of play the first 64 fish of every player bring triple at the bank with a prize for the biggest; more hostile mobs that carry money.
- **Newspaper on the phone**: app "News" that looks like a real front page on paper: a name, the date in game days, one big story, small ones, photos and item pictures. Headlines are made from what really happened (first diamonds, silly deaths like "Local man falls in lava with 40 diamonds", first Wither, first elytra, big sales, long falls, most deaths of the day, somebody sleeping in the wrong bed) with at least 60 funny templates that never insult anybody for real. One issue per 2 game days with notification; every story once.

## 10. museum
- **Museum desk**: players build any house, place the desk and that is the museum (one per world, can be moved). **Display stands** (pedestal, glass case, wall frame) within 48 blocks belong to it. Putting a thing on a stand for the first time ever in this world: the finder gets paid ($20 for common to $2,000 for the rarest) and a brass plate with name and day. Taking a displayed thing back is possible for the finder, the plate stays; no second pay for the same kind. No duplicates of one kind count.
- The desk and the **app "Museum"** show the collection by wings (ores, Nether, End, plants, discs, heads, music, food, banners...) of about 250 things, what is missing, who found most, and milestones (25, 50, 100, 200) that pay everybody and make news.
- **Treasure hunts made by players**: bury a **treasure chest** (a locked block), get the **treasure map** for it: an old hand-drawn looking map with an X, drawn from the real land, that shows the surroundings without coordinates; optional riddle text. Sell it in a stall or give it away. Whoever holds the map and digs up the chest gets what is inside, others find it locked; the one who hid it can take it back. In the app: hunts that are open, and who found what.

## 11. concerts
- **Concert tour** on the phone: name, up to 5 stops, each with a place (stand there and press "Here"), a time (in game days and hours from now, shown as countdown for everybody) and a ticket price. Everybody sees upcoming concerts, buys **tickets** (a pretty item with name, stop and a tear-off part). When it starts, a ticket holder presses "Go" and is brought to the stage, and "Home" brings them back exactly where they were (within the concert time and only in the real world; both are saved). The money goes to the one who plays, after the concert has begun; cancelled = everybody gets it back.
- **Concert poster**: hangs on a wall, shows the next stop with a countdown, right-click buys a ticket.
- **Ticket gate**: a brass turnstile for cinemas and clubs: the owner sets a price; pay with a right-click and go through once; the owner and invited friends go free. It cannot be jumped or walked around in its own gap, breaking it is for the owner only.
- **Tour truck**: marks an area up to 24x12x24 with two corners, packs everything in it (blocks with their contents and settings, also Groovebox booths, lights, LED walls) into one item and unfolds it elsewhere, turned as one likes, with a glowing outline first; refuses if the place is not free, never eats or doubles a block, does not pack other people's chests, bedrock, portals or tournaments. Everything stays on disk until it is unfolded.
- App "Concerts".

## 12. contests
- **Awards day and karaoke contest**, started on the phone like a tournament, but in the real world, because the theatre is there: nothing is copied. A **stage plate** block marks the stage.
- **Showcase screen**: a wall of screen blocks (any rectangle up to 9x6) that shows one item or photo huge, so that everybody in the hall sees it: Groovebox's polaroid photos through the item's own picture, trophies, anything. The host pages through on the phone.
- **Awards day**: categories (best photo, best building, funniest death, richest, most helpful, biggest thief, own ones), everybody hands in a photo or item and names; then the show: category, candidates one after the other on the screen, secret vote on the phone, drum roll, envelope, confetti (vanilla fireworks), winner. **Golden trophy** with the category and the name on it, to put up at home.
- **Karaoke contest**: singers sign up, the order is drawn, everybody votes 1 to 10 after each song (not for oneself), jury table on the screen, winner gets the pot of the entries and a trophy. Singing itself is Groovebox's karaoke; this part never touches Groovebox's code and works without it.
- App "Contests".
