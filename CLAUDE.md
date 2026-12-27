# Season

## Approach
Private Fabric mod (Minecraft 1.21.11) for a two-week survival server of the user and 4 to 8 friends: money, bank, shops with licences, jobs, bounties, workers, secret missions, tournaments, events, museum, concerts, contests.
One jar with twelve parts and a shared core. Wishes and rejected ideas: `ideas.md`. Rules and every part in detail: `docs/superpowers/specs/2026-12-26-season-design.md`. How to build: `docs/building.md`. How we work, test and release: skill `fabric-mod`.

## Stack & Key Commands
- Java 21 target, Fabric Loom, official Mojang mappings
- Fast check without Gradle: `node tools/dev/check.cjs <part|base|all> [--test]` (needs `.check/`, made by `node tools/dev/check-setup.cjs <copy folder>` after one Gradle run)
- Art: `node tools/make-assets.cjs [part]`, picture of it: `node tools/art/preview.cjs <part> <out.png>`
- Every Gradle command needs `-Dorg.gradle.java.home=<what node tools/dev/jdk.cjs prints>`; the user-wide Gradle setting forces Java 17 and stays as it is.
- Gradle only in a copy: `sh tools/dev/gradle-copy.sh . .check/copy <log> test`
- Pictures of every menu, block and item in a real game window (about 3 minutes, only when the user agreed and does not play): `sh tools/dev/gradle-copy.sh . .check/trial .check/look.log runClientGameTest`, then `tools/dev/sheets.ps1` puts them onto overview sheets. With `SEASON_LOOK=start` in front only the menus before a world (1 minute), with `SEASON_LOOK=panorama` it takes the photos behind the start screen. The same with the finished pack and its other mods: `tools/dev/unpack-pack.cjs` and `tools/dev/pack-client.gradle`.
- Real server plus the finished pack joining it: `node tools/dev/real-server.cjs <server folder of the pack> <unpacked pack>` (the user accepted Minecraft's rules for tests on this PC, 2026-12-26).
- What the user and the friends get lies in `share/` (both packs, `server`, `By hand`, `READ ME.txt`). Packs: `node tools/pack/make-pack.cjs <season jar> <groovebox jar> <out folder>`; texts for friends in `tools/pack/texts`. It also makes `Install 9LB PaCK.zip` (`make-installer.cjs`): one .cmd for friends who do not know how to put in mods (user: no Modrinth App; also for Lunar, with Groovebox). It finds Lunar or the normal launcher, fetches the mods, has our two inside. Normal: own folder `%APPDATA%\.9lbpack`. Lunar: completes a pack `9lb-pack*` that is there already, otherwise `~/.lunarclient/profiles/1.21/mods/fabric-1.21.11`. Without `--public` it also puts the world from `tools/pack/private.json` (only on the user's PC, never in git) into the server list.
- Tests on a real server without a window, part by part: build the copy with `-I <full path>/tools/dev/print-run.gradle --no-configuration-cache printRun`, then `node tools/dev/server-test.cjs .check/copy <part...|all>`; results in `.check/servers/<part>/`. It runs at the lowest priority, so while the user plays it is very slow.
- These server tests run together with the other mods of the real server (Lithium, FerriteCore, Groovebox, JEI ...; all but the voice chat), taken from `share/server/mods` by `print-run.gradle`. Keep it that way: without them the tournament crash of 2026-12-26 was not seen.
- Photos for posters: scenes in `src/gametest/java/dev/season/test/show` (no tests, left out of the normal build), one game at a time with `node tools/dev/shoot.cjs <Scene> [--only word]`, needs `.check/studio` (`gradle-copy.sh` with `-I tools/dev/print-client.gradle ... printClient`). Posters and PDF out of them: `node tools/posters/make.cjs <out> [id...] [--pdf]`, what is on each one: `tools/posters/posters.cjs`. Finished ones: `share/posters`.

- **Give everybody a new version: `node tools/release.cjs "What is new" ["more"]`** (`--patch` for a small one, `--groovebox <jar>` when Groovebox changed, `--dry` to try). It builds, tests, makes the packs, commits, pushes and publishes a release. Only when the user says a version may go out: every friend gets it at their next start.
- Update tried in the real game: `node tools/release.cjs "Try" --dry --url http://127.0.0.1:8599/`, then `node tools/dev/update-test.cjs <unpacked pack with an older season.jar>`. The pictures of its window are in the pack's `screenshots`.
- Never the Gradle task `build`: it also runs all server tests at once. `remapJar test compileGametestJava` is enough.

## Key Paths
- `src/main/java/dev/season/api` = what all parts share (Money, Store, Net, Clock, Notify, News, Give, Homes, Prices, Apps, Away); `src/client/java/dev/season/client/ui` = the look of all menus; `phone` = the phone
- One folder per part in `src/main/java/dev/season`, `src/client/java/dev/season/client`, `src/test/java/dev/season`, `src/gametest/java/dev/season/test`, and `tools/art/<part>.cjs`

## Decisions
- One jar instead of many: friends install one file. Parts never import each other, only `api`; `games` and `races` use the four contract files of `arena`.
- Bank price = `base / (1 + (sold / depth)^2)`, counts what was sold to the bank, never what people own. Full for 2 game days, forgotten by day 5.
- Loan (user's design): 20% on top, taken from the next bank and shop income. No collector. The limit is half of `Money.Account.made` (bank, bank jobs, missions, finds), not of `earned`: friends could raise that by paying each other in circles.
- Tournaments never touch the real world; everything a player has is saved to disk first and given back exactly once.
- Mission key is B, because K switches shaders in the user's setup and J is Groovebox's dance.
- Vanilla feeling (user): no superpowers, no flying. No buildings that appear by themselves. No chat, no commands.
- `../groovebox` is another project: read only. Wanted there: microphone that reaches the whole concert (karaoke microphone is being built), photos on the cinema screen.

- The pack is called **9LB PaCK by L4oa** (user, 2026-12-26; exactly this spelling, never explained what 9LB means). The mod id stays `season`, or saved worlds and items would break.
- Look of Minecraft itself: pictures under `assets/minecraft` from `tools/art/look.cjs` (buttons, menus, logo, background photo, yellow lines in `tools/art/splashes.txt`), layout of the start screen in `client/look/StartScreen.java`. It moves the buttons that Minecraft and other mods made, it never makes its own, so nothing gets lost. Mojang's copyright and version text stay.
- Two packs, made by `tools/pack/make-pack.cjs`: `9LB PaCK for Lunar.mrpack` for friends with Lunar, `9LB PaCK.mrpack` for everybody else (user's wish, 2026-12-26). The second one brings free mods for what Lunar has built in: AxolotlClient (FPS, clicks, keystrokes, crosshair, zoom), its Waypoints (minimap), Sodium Extra (fog), Cubes Without Borders (borderless), AppleSkin. Just Enough Items must also be on the server, or it shows no recipes.
- Left out of the pack on purpose: Entity Culling (hides big things like the cinema screen), minimaps that show players. At joining the server sends the known "fair play" message that turns the cave view of minimaps off (`Season.FAIR_MAP`).
- Keys that must stay free of clashes: U phone, B catch, J Groovebox, V/M/N/H voice chat, K/O/I Iris. The pack's own defaults are in `tools/pack/defaults`.
- Everything saved is copied to `<world>/data/season_backup` at every start and every hour of play (`api/Backups.java`).
- A new player starts with the phone and $100 and nothing else (user, 2026-12-26: no free iron or other things).
- `Players.onLeave` instead of Fabric's DISCONNECT event: that one can come from the network thread.
- Lunar runs the game without some parts of Java: `RandomGenerator.getDefault()` ended the user's first world after seconds (2026-12-26). Use `ThreadLocalRandom`, `Random` or `SplittableRandom`. All test tools now run on Lunar's own Java without that part (`tools/dev/like-lunar.cjs`); keep it that way.
- Never use `LevelChunkSection.copy()`: Lithium (in both packs and on the server) misses that way of making one, and the world ends as soon as grass or dirt changes there. Use the public constructor with copied contents.
- Playing together without a server: the user hosts from Lunar (Esc, Host World, World Privacy: Everyone), friends join at the address in `tools/pack/private.json`. Voice chat gets through as well (seen 2026-12-26). Lunar's folder of the pack is `~/.lunarclient/profiles/9lb-pack-by-l4oa`, with its own `saves`, `logs` and `crash-reports`. A fix that only concerns the world is needed on the host's PC only: put `season.jar` into its `mods` while the game is closed.

- The code is public since 2026-12-27 (user): `github.com/l4oacooking/9LB-PaCK`, account l4oacooking (this folder is set up for it; the user's gh knows more accounts and another one is active). Never in it: the address of the world (`tools/pack/private.json`), `.cc-sessions`, names of friends, paths of this PC.
- Groovebox: its code is in the private repo `l4oacooking/Groovebox` (default branch `real-club`), only the finished `groovebox.jar` is on the public release page (user, 2026-12-27, after being told that everybody can download it).
- The pack updates itself (user's wish, 2026-12-27: never send files again): `update/` and `client/update/`. At every start the game reads `pack.json` of the newest release, fetches what changed, shows a window, and `Swap`, a small program of its own, changes the files after the game has closed, because Windows holds them before. All or nothing, checked by SHA-512, only from our release page and Modrinth, old files are kept in `<game>/9lb-update/old`. A newer version than the released one is left alone, so the user can try things. A file `no-updates.txt` in the game folder turns it off.
- The other mods are pinned in `tools/pack/mods.json`, because an update reaches everybody: `make-pack.cjs ... --newest` looks for newer ones, then try the pack first.

## Pending
- Fixed 2026-12-26: the tournament crash (08:50, `LevelChunkSection.copy()` with Lithium); test `theCopyOfTheTownIsOnlyACopy`. The user has not played a tournament with it yet.
- Small things seen while taking photos, not fixed: the race board does not show the track's name (`client/races/BoardRenderer.java:52`, text lies behind the brass plate, about 1.3 instead of 1.02); long names run over the museum's plates (`client/museum/StandRenderer.java:69`); award on a trophy hard to read (`client/contests/PlateRenderer.java:23`); the side boards of spleef and last one alive still show the old number of players at the end (`arena/LastAlive.java:61`); the tour truck once stayed locked for 40 seconds although it says "a few seconds" (`concerts/Depot.java`). These need a new jar for every player, not only for the host.
- Groovebox bug found, not fixed (that project is read-only from here): `MicrophoneItem` is only loaded in the player's game, so on a separate server the microphone does not exist. It has to be touched in `Groovebox.onInitialize`.
- 2026-12-26: all twelve parts are built, tested on a server and looked at in a real game window, alone and with the whole pack. The user and a friend played about 19 minutes in Lunar, with tournaments. Never tried: the installer on another PC, more than two players, concerts and contests with real people.
