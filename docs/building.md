# How to build a part

Read `docs/superpowers/specs/2026-12-26-season-design.md`: "Rules for every part" and the section of your part. Then this page. Then `src/main/java/dev/season/api/*.java`, `Season.java` and `src/client/java/dev/season/client/ui/*.java`: short, and they do most of the boring work.

## Your files, and nobody else's
| What | Where |
|---|---|
| Server and shared code | `src/main/java/dev/season/<part>/`, entrypoint `<Part>.java` (already there, already in `fabric.mod.json`) |
| Client code | `src/client/java/dev/season/client/<part>/`, entrypoint `<Part>Client.java` |
| Unit tests | `src/test/java/dev/season/<part>/` |
| Tests on a real server | `src/gametest/java/dev/season/test/<part>/` |
| Art, names, recipes | `tools/art/<part>.cjs` |
| Mixins, only if there is no Fabric event | `src/main/resources/season.<part>.mixins.json`, classes in `dev.season.<part>.mixin` (client: `src/client/resources/season.<part>.client.mixins.json`, `dev.season.client.<part>.mixin`) with `"required": false` and `"injectors": {"defaultRequire": 0}`; name them in your report, they are added to `fabric.mod.json` for you |

Many agents work in this folder at the same time. **Never** change files outside your part: not the api, not `fabric.mod.json`, not `make-assets.cjs`, not another part. If the api lacks something, solve it inside your part and say so in your report. Never import another part (exception: `games` and `races` use `dev.season.arena`). No git, no Gradle, never start Minecraft: the user is playing on this PC. The folder `groovebox` beside this project may be read, never changed. Start every name in registries, payloads, stores and textures with your part's own words, so nothing is taken twice.

## Tools
```
node tools/dev/check.cjs <part>              compiles your part in seconds
node tools/dev/check.cjs <part> --test       and runs its unit tests
node tools/make-assets.cjs <part>            writes the art of your part
node tools/art/preview.cjs <part> <out.png>  draws every texture and model of it into one picture: look at it with Read
node tools/dev/read-mc.cjs . <out folder> <class...>   Minecraft's own code, e.g. net.minecraft.world.entity.npc.Villager
```
Put pictures and Minecraft code into your own scratch folder, never into the project. Git Bash here has no `find`, `sort`, `timeout`, `curl`; use Glob and Grep.

**Never guess Minecraft 1.21.11 from memory**: names moved (`Identifier`, `ValueInput/ValueOutput`, `MouseButtonEvent`, `RenderPipelines.GUI_TEXTURED`, `level.getServer()`). Official Mojang names. Look classes up with `read-mc.cjs`, or see how Groovebox does it (`../groovebox/src`) (blocks with contents, renderers, entities, payloads).

## Shared helpers that came later
Use these instead of an own solution when you change such a place:
- `Fights.in(player)`: fought another player in the last 10 seconds. Nobody is carried out of a fight by an app, a menu or a race.
- `MoneyBags.is(stack)`, `MoneyBags.carries(player)`: the bags of the money cart. Nothing may store or hide them, and nobody is carried away with one.
- `Money.payOut(...)`: like `pay`, but returns how much arrived (less while they pay off a loan), -1 if they could not pay. Say the amount that arrived, and "the rest went to your loan" if it was less. `Money.earn` returns it, too.
- `Money.wealth(server, who)`: balance without what is borrowed.
- `Money.Account.made()`: what bank, bank jobs, missions and finds paid, without money from other players.
- `Players.onLeave((server, id) -> ...)`: always on the server's thread. Fabric's DISCONNECT event is not.
- `Homes.wakeUp(player)`: to the town stone, for somebody without a bed who was sent to the world's spawn without a real death.
- `Give.to` never drops anything on the ground any more: what does not fit waits and comes when there is room, and the player is told.
- `Net.toServer(TYPE, CODEC, cost, handler)`: a cost of 10 for messages that make much work. Everybody has 60 at once and 20 more per second.
- `Players.onJoin` and `onFirstJoin` run when the player is already in the server's list, so `Players.online`, `Notify` and packets to everybody reach them. `onLeave` may not come while the server stops: clear maps in `SERVER_STOPPED`, too.
- Everything in a `Store` is written in one step and copied to `<world>/data/season_backup` at every start and every hour of play; a file that cannot be read comes from the newest copy (`Backups`).
- Client: notifications wrap to 4 lines, and `say(...)` shows the whole text over the title of a menu, so texts no longer have to fit one line there. Keep them short anyway.
- Client: `TopEdge.take(bottom)` in every frame for what stays at the top middle of the screen, `TopEdge.taken()` to stay below it. Notices already do; race display and tournament needle must `take`, the compass of the events hides while something else has the place.

## Style
Tabs, compact, few layers, records for data, comments in plain English that say why. Logic that can be tested without Minecraft goes into classes of its own without Minecraft imports. Lists and maps in `Store` are unchangeable and get replaced. Codecs: every field that could be added later is optional with a default.

## Things that go wrong
- Main code cannot see client classes: use a static hook that the client entrypoint fills (`StallBlock.open`).
- A block with contents: `preRemoveSideEffects` drops them; `getUpdateTag` + `getUpdatePacket` + `sendBlockUpdated` for the client.
- Everything a client sends is checked again on the server: distance (`Net.near`), owner, numbers below 0, too large or overflowing, text length, `Away.is(player)`, alive, not a spectator. Prices are always worked out on the server at the moment of the deal; if it changed for the worse since the player looked, ask again.
- Money and goods in one step: check all, take, then give. `Money.spend` and `Money.pay` say false if it failed.
- Player offline: `Give.to(server, uuid, stack)`, `Notify.send(server, uuid, ...)`, `Money` work with UUIDs.
- Tick work: only what is loaded, spread big work, never the whole world.
- A texture is drawn in the art file above the model that uses it. App icon: `kit.appIcon('<app id>', colour, g => ...)`, then `PhoneApps.add("<app id>", "Title", Season.id("textures/gui/app/<app id>.png"), order, Screen::new)`.
- A menu whose block is gone closes. State that arrives while somebody types must not wipe the text.
- Menus must fit 320x240: use `cw` and `ch`, never fixed sizes.
- Keys B (missions) and U (phone) are taken; no other new keys.

## Tests
Unit tests for all logic with numbers, time, chance or lists. Tests on a real server for the main path and for what could lose items or money, with Fabric's `net.fabricmc.fabric.api.gametest.v1.GameTest` annotation on public methods taking `GameTestHelper`; they are listed in your report and run later, one part after the other. A test must be able to fail.
