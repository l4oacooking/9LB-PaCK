// Unpacks an .mrpack like a launcher does: fetches the named mods and resource packs, checks them and adds what is inside.
// usage: node tools/dev/unpack-pack.cjs <pack.mrpack> <folder> [folder with mods that were fetched before]
const fs = require('fs'), path = require('path'), cp = require('child_process'), crypto = require('crypto');
const [pack, to, had] = process.argv.slice(2);
if (!to) { console.error('usage: node tools/dev/unpack-pack.cjs <pack.mrpack> <folder> [mods fetched before]'); process.exit(2); }
const JAR = require('./jdk.cjs') + '/bin/jar';
(async () => {
	fs.mkdirSync(path.join(to, 'mods'), { recursive: true });
	const r = cp.spawnSync(JAR, ['xf', path.resolve(pack)], { cwd: to, encoding: 'utf8' });
	if (r.status) throw Error(r.stderr);
	const index = JSON.parse(fs.readFileSync(path.join(to, 'modrinth.index.json'), 'utf8'));
	const good = (f, hash) => fs.existsSync(f) && crypto.createHash('sha512').update(fs.readFileSync(f)).digest('hex') === hash;
	await Promise.all(index.files.map(async f => {
		const file = path.join(to, f.path), before = had && path.join(had, path.basename(f.path));
		if (path.relative(to, file).startsWith('..')) throw Error('leaves the folder: ' + f.path);
		if (good(file, f.hashes.sha512)) return;
		fs.mkdirSync(path.dirname(file), { recursive: true });
		if (before && good(before, f.hashes.sha512)) return fs.copyFileSync(before, file);
		const a = await fetch(f.downloads[0], { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(60000) });
		if (!a.ok) throw Error(f.path + ': ' + a.status);
		fs.writeFileSync(file, Buffer.from(await a.arrayBuffer()));
		if (!good(file, f.hashes.sha512)) throw Error(f.path + ' arrived damaged');
	}));
	fs.cpSync(path.join(to, 'overrides'), to, { recursive: true });
	// Lunar leaves this folder in every game folder. Without it our updater takes this for the normal launcher and adds the mods Lunar has built in.
	if (/for Lunar/i.test(path.basename(pack))) fs.mkdirSync(path.join(to, '.ichor'), { recursive: true });
	const names = new Set(index.files.filter(f => f.path.startsWith('mods/')).map(f => path.basename(f.path)).concat(fs.readdirSync(path.join(to, 'overrides/mods'))));
	const more = fs.readdirSync(path.join(to, 'mods')).filter(n => !names.has(n));
	console.log(`${names.size} mods` + (more.length ? ', and some that are not in the pack: ' + more.join(', ') : ''));
})().catch(e => { console.error(e); process.exit(1); });
