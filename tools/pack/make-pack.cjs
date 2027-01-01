// Makes the pack for friends with Lunar, the one for everybody else (Modrinth App, Prism and the like), and the mods folder for the server.
// usage: node tools/pack/make-pack.cjs <season jar> <groovebox jar> <out folder> [--newest]
// mods.json names the other mods and resource packs in exactly the versions that were tried together. A resource pack has the path resourcepacks/<name that stays the same in every version>.zip, and "needs" is the mod without which it stays off. They are fetched from Modrinth, only our own two are inside. --newest looks for newer versions of those below and writes them into mods.json: try the pack before friends get it.
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process'), crypto = require('crypto');
const [season, groovebox, out] = process.argv.slice(2), newest = process.argv.includes('--newest');
if (!out) { console.error('usage: node tools/pack/make-pack.cjs <season jar> <groovebox jar> <out folder>'); process.exit(2); }
const JAR = require('../dev/jdk.cjs') + '/bin/jar';
const run = (exe, args, cwd) => { const r = cp.spawnSync(exe, args, { cwd, encoding: 'utf8' }); if (r.status) throw Error(r.stderr || r.error); };
// Added to what the user already has. Just Enough Items has to be on the server, too: since 1.21.2 a server does not send the recipes by itself. MezzConfig is what it needs.
// Xaero's maps are for everybody, in Lunar too (user, 2027-01-01); not on the server, where they would only show players to each other.
// true = only for the players. Entity Culling is left out on purpose: it hides big things like a cinema screen as soon as the block they belong to is out of sight.
const EXTRA = { 'simple-voice-chat': false, jei: false, mezzconfig: false, immediatelyfast: true, 'xaeros-minimap': true, 'xaeros-world-map': true };
// What Lunar has built in, for those who play without it: FPS, clicks per second, keystrokes, crosshair, armour, zoom and more (AxolotlClient), fog (Sodium Extra), borderless window, food.
const NOT_LUNAR = { axolotlclient: true, 'sodium-extra': true, 'cubes-without-borders': true, appleskin: true };
(async () => {
	const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'season-pack-'));
	const listed = path.join(__dirname, 'mods.json'), list = JSON.parse(fs.readFileSync(listed, 'utf8')), mc = list.minecraft;
	const index = { formatVersion: 1, game: 'minecraft', files: list.files, dependencies: { 'fabric-loader': list.loader, minecraft: mc } };
	/** Resource packs that are in the list already, in their newest version. */
	const renew = async () => { for (const f of index.files.filter(f => f.path.startsWith('resourcepacks/'))) {
		const p = f.downloads[0].split('/data/')[1].split('/')[0], r = await fetch(`https://api.modrinth.com/v2/project/${p}/version?game_versions=%5B%22${mc}%22%5D`, { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(30000) });
		if (!r.ok) throw Error(f.path + ': Modrinth says ' + r.status);
		const v = (await r.json()).find(v => v.version_type === 'release');
		if (!v) throw Error(f.path + ' has nothing for ' + mc);
		const x = v.files.find(x => x.primary) || v.files[0];
		Object.assign(f, { hashes: { sha1: x.hashes.sha1, sha512: x.hashes.sha512 }, downloads: [x.url], fileSize: x.size });
	} };
	const add = async (extra, who) => { for (const [p, onlyDraws] of Object.entries(extra)) {
		const r = await fetch(`https://api.modrinth.com/v2/project/${p}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22${mc}%22%5D`, { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(30000) });
		if (!r.ok) throw Error(p + ': Modrinth says ' + r.status);
		const all = await r.json(), v = all.find(v => v.version_type === 'release') || all[0];
		if (!v) throw Error(p + ' has nothing for ' + mc);
		const f = v.files.find(f => f.primary) || v.files[0];
		// The address on Modrinth names the project, so a version that is already in there is replaced.
		index.files = index.files.filter(x => !x.downloads.some(d => d.includes('/data/' + v.project_id + '/')));
		index.files.push({ who, path: 'mods/' + f.filename, hashes: { sha1: f.hashes.sha1, sha512: f.hashes.sha512 }, env: { client: 'required', server: onlyDraws ? 'unsupported' : 'required' }, downloads: [f.url], fileSize: f.size });
	} };
	Object.assign(index, { versionId: new Date().toISOString().slice(0, 16).replace(/[-:T]/g, '.'), summary: 'Our survival server, by L4oa' });
	const own = path.join(tmp, 'overrides/mods');
	fs.mkdirSync(own, { recursive: true });
	fs.copyFileSync(season, path.join(own, 'season.jar')); fs.copyFileSync(groovebox, path.join(own, 'groovebox.jar'));
	fs.mkdirSync(out, { recursive: true });
	const pack = (file, name, which) => {
		const files = index.files.filter(which).map(({ who, needs, ...f }) => f);
		fs.writeFileSync(path.join(tmp, 'modrinth.index.json'), JSON.stringify({ ...index, files, name }, null, '\t'));
		const to = path.resolve(out, file);
		fs.rmSync(to, { force: true });
		run(JAR, ['cfM', to, 'modrinth.index.json', 'overrides'], tmp);
		console.log(`${to}: ${files.length} files from Modrinth + 2 mods of our own`);
	};
	if (newest) { await add(EXTRA, 'all'); await add(NOT_LUNAR, 'others'); await renew(); fs.writeFileSync(listed, JSON.stringify({ ...list, files: index.files }, null, '\t') + '\n'); }
	pack('9LB PaCK for Lunar.mrpack', '9LB PaCK by L4oa', f => f.who === 'all');
	// Settings everybody starts with: keys that do not clash, no fog, borderless. Changed later, they stay changed.
	fs.cpSync(path.join(__dirname, 'defaults'), path.join(tmp, 'overrides'), { recursive: true });
	pack('9LB PaCK.mrpack', '9LB PaCK by L4oa', () => true);
	// The server gets the files themselves, without those that only draw.
	const mods = path.join(out, 'server/mods');
	fs.mkdirSync(mods, { recursive: true });
	for (const f of index.files) {
		if (f.env && f.env.server === 'unsupported') continue;
		const to = path.join(mods, path.basename(f.path)), ok = () => fs.existsSync(to) && crypto.createHash('sha512').update(fs.readFileSync(to)).digest('hex') === f.hashes.sha512;
		if (ok()) continue;
		const r = await fetch(f.downloads[0], { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(120000) });
		if (!r.ok) throw Error(f.path + ': ' + r.status);
		fs.writeFileSync(to, Buffer.from(await r.arrayBuffer()));
		if (!ok()) throw Error(f.path + ' arrived damaged');
	}
	fs.copyFileSync(season, path.join(mods, 'season.jar')); fs.copyFileSync(groovebox, path.join(mods, 'groovebox.jar'));
	// The official starter; it fetches Minecraft's own server by itself. Agreeing to Minecraft's rules is left to whoever runs it.
	const starter = path.join(out, 'server/fabric-server.jar');
	if (!fs.existsSync(starter)) {
		const v = (await (await fetch('https://meta.fabricmc.net/v2/versions/installer', { signal: AbortSignal.timeout(30000) })).json()).find(x => x.stable).version;
		const r = await fetch(`https://meta.fabricmc.net/v2/versions/loader/${mc}/${index.dependencies['fabric-loader']}/${v}/server/jar`, { signal: AbortSignal.timeout(60000) });
		if (!r.ok) throw Error('Fabric server: ' + r.status);
		fs.writeFileSync(starter, Buffer.from(await r.arrayBuffer()));
	}
	const texts = path.join(__dirname, 'texts'), hand = path.join(out, 'By hand');
	const text = (name, to) => fs.writeFileSync(path.join(to, name), fs.readFileSync(path.join(texts, name), 'utf8').replace(/\r?\n/g, '\r\n'));
	text('READ ME.txt', out);
	// Its instructions, starter, name and picture. A server that is in use already keeps its own settings.
	for (const f of fs.readdirSync(path.join(__dirname, 'server'))) if (f !== 'server.properties' || !fs.existsSync(path.join(out, 'server', f))) fs.copyFileSync(path.join(__dirname, 'server', f), path.join(out, 'server', f));
	fs.mkdirSync(hand, { recursive: true });
	fs.copyFileSync(season, path.join(hand, 'season.jar')); fs.copyFileSync(groovebox, path.join(hand, 'groovebox.jar'));
	fs.rmSync(tmp, { recursive: true, force: true });
	console.log('server: ' + fs.readdirSync(mods).join(', '));
	// The file to double-click for friends with the normal Minecraft Launcher.
	console.log(cp.execFileSync(process.execPath, [path.join(__dirname, 'make-installer.cjs'), path.join(out, '9LB PaCK.mrpack'), out], { encoding: 'utf8' }).trim());
})().catch(e => { console.error(e); process.exit(1); });
