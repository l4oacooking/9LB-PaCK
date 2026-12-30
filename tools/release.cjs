// Gives a new version to everybody: raises the version, builds and tests, makes the packs, and puts it on the release page. The games of all players find it there at their next start (client/update/UpdateClient.java).
// usage: node tools/release.cjs "What is new" ["one more line" ...] [--patch] [--groovebox <jar>] [--dry [--url <address>]]
//   --patch      0.2.0 becomes 0.2.1 instead of 0.3.0. Only if no block, item or message between game and server has changed: such versions may still play together (update/SameVersion.java)
//   --groovebox  a new Groovebox jar; otherwise the one in share/By hand, or the one of the last release
//   --dry        makes everything in .check/release, but uploads nothing. --url: where a test serves that folder.
// Needs: Node, a JDK (tools/dev/jdk.cjs) and gh, signed in to the account below.
const fs = require('fs'), path = require('path'), cp = require('child_process'), crypto = require('crypto');
// The user may be playing on this PC; everything started from here runs behind the game, too.
require('os').setPriority(require('os').constants.priority.PRIORITY_BELOW_NORMAL);
const REPO = 'l4oacooking/9LB-PaCK', PAGE = `https://github.com/${REPO}/releases`;
const args = process.argv.slice(2), flag = n => { const i = args.indexOf('--' + n); return i >= 0 && !!args.splice(i, 1); }, value = n => { const i = args.indexOf('--' + n); return i < 0 ? '' : args.splice(i, 2)[1]; };
const url = value('url'), groove = value('groovebox'), dry = flag('dry'), patch = flag('patch'), news = args;
if (!news.length || news.some(n => n.startsWith('--'))) { console.error('usage: node tools/release.cjs "What is new" ["one more line" ...] [--patch] [--groovebox <jar>] [--dry]'); process.exit(2); }
const root = path.join(__dirname, '..'), out = path.join(root, '.check/release'), share = path.join(root, 'share'), at = (...p) => path.join(root, ...p);
const run = (exe, a, o = {}) => { const r = cp.spawnSync(exe, a, { cwd: root, encoding: 'utf8', maxBuffer: 1e8, ...o }); if (r.status !== 0) throw Error([exe, ...a].join(' ') + '\n' + (r.stdout || '') + (r.stderr || r.error || '')); return (r.stdout || '').trim(); };
const sha = f => crypto.createHash('sha512').update(fs.readFileSync(f)).digest('hex');
const get = async (u, may) => { const r = await fetch(u, { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(120000) }); if (!r.ok) { if (may && r.status === 404) return null; throw Error(u + ': ' + r.status); } return Buffer.from(await r.arrayBuffer()); };
const JAR = require('./dev/jdk.cjs') + '/bin/jar', isMod = f => f.path.startsWith('mods/');
const idOf = jar => { const dir = fs.mkdtempSync(path.join(require('os').tmpdir(), '9lb-id-')); try { run(JAR, ['xf', path.resolve(jar), 'fabric.mod.json'], { cwd: dir }); return /"id"\s*:\s*"([^"]+)"/.exec(fs.readFileSync(path.join(dir, 'fabric.mod.json'), 'utf8'))[1]; } finally { fs.rmSync(dir, { recursive: true, force: true }); } };
(async () => {
	const props = at('gradle.properties'), before = fs.readFileSync(props, 'utf8'), old = /^version=(.+)$/m.exec(before)[1].trim(), n = old.split('.').map(Number);
	const version = patch ? `${n[0]}.${n[1]}.${n[2] + 1}` : `${n[0]}.${n[1] + 1}.0`;
	console.log(`${old} -> ${version}`);
	fs.writeFileSync(props, before.replace(/^version=.+$/m, 'version=' + version));
	let done = false;
	process.on('exit', () => { if (!done) fs.writeFileSync(props, before); });
	// The address of a private world must never get onto the internet.
	const secret = at('tools/pack/private.json');
	if (fs.existsSync(secret)) { const ip = JSON.parse(fs.readFileSync(secret, 'utf8')).ip, r = cp.spawnSync('git', ['grep', '-l', '--untracked', '-F', ip], { cwd: root, encoding: 'utf8' }); if (r.stdout.trim()) throw Error('the address of the private world is in ' + r.stdout.trim()); }

	console.log(run('sh', ['tools/dev/gradle-copy.sh', '.', '.check/copy', '.check/release.log', 'remapJar', 'test', 'compileGametestJava']));
	fs.rmSync(out, { recursive: true, force: true }); fs.mkdirSync(out, { recursive: true });
	const season = path.join(out, 'season.jar'), groovebox = path.join(out, 'groovebox.jar'), mine = path.join(share, 'By hand/groovebox.jar');
	fs.copyFileSync(at('.check/copy/build/libs', `season-${version}.jar`), season);
	const last = await get(PAGE + '/latest/download/pack.json', true), prev = last ? JSON.parse(last) : { files: [], gone: [] };
	if (groove || fs.existsSync(mine)) fs.copyFileSync(groove || mine, groovebox); else fs.writeFileSync(groovebox, await get(PAGE + '/latest/download/groovebox.jar'));
	if (idOf(groovebox) !== 'groovebox') throw Error('that is not Groovebox');

	console.log(run(process.execPath, ['tools/pack/make-pack.cjs', season, groovebox, share]));
	console.log(run(process.execPath, ['tools/pack/make-installer.cjs', path.join(share, '9LB PaCK.mrpack'), out, '--public']));
	fs.renameSync(path.join(out, 'Install 9LB PaCK.zip'), path.join(out, 'Install-9LB-PaCK.zip'));
	fs.copyFileSync(path.join(share, '9LB PaCK.mrpack'), path.join(out, '9LB-PaCK.mrpack')); fs.copyFileSync(path.join(share, '9LB PaCK for Lunar.mrpack'), path.join(out, '9LB-PaCK-for-Lunar.mrpack'));

	// The list the games ask for.
	const listed = JSON.parse(fs.readFileSync(at('tools/pack/mods.json'), 'utf8')), store = at('.check/fetched'), base = url || `${PAGE}/download/v${version}/`;
	fs.mkdirSync(store, { recursive: true });
	const fetched = async f => {
		const name = path.basename(f.path), have = path.join(store, name);
		if (!fs.existsSync(have) || sha(have) !== f.hashes.sha512) fs.writeFileSync(have, await get(f.downloads[0]));
		if (sha(have) !== f.hashes.sha512) throw Error(name + ' arrived damaged');
		return { name, ...(isMod(f) ? { id: idOf(have) } : { needs: f.needs }), sha512: f.hashes.sha512, size: f.fileSize, url: f.downloads[0], who: f.who };
	};
	const files = [season, groovebox].map(f => ({ name: path.basename(f), id: idOf(f), sha512: sha(f), size: fs.statSync(f).size, url: base + path.basename(f), who: 'all' }));
	files.push(...await Promise.all(listed.files.filter(isMod).map(fetched)));
	// A list of their own: games with 0.3.0 or older refuse the whole pack.json if anything but a mod is among the files. They get the mods, and at the start after that the new game fetches the rest.
	const resourcepacks = await Promise.all(listed.files.filter(f => !isMod(f)).map(fetched));
	const left = (list, before = [], were = []) => { const now = new Set(list.map(f => f.name)); return [...new Set([...before, ...were.map(f => f.name)])].filter(f => !now.has(f)); };
	const gone = left(files, prev.gone, prev.files), resourcepacksGone = left(resourcepacks, prev.resourcepacksGone, prev.resourcepacks);
	fs.writeFileSync(path.join(out, 'pack.json'), JSON.stringify({ version, minecraft: listed.minecraft, loader: listed.loader, news, gone, files, resourcepacksGone, resourcepacks }, null, '\t') + '\n');
	console.log(`pack.json: ${files.length} mods, ${gone.length} old ones, ${resourcepacks.length} resource packs`);
	if (dry) { console.log('only a try, nothing uploaded: ' + out); return; }

	done = true;
	// On the user's PC gh knows several accounts; this one is meant. Elsewhere the one that is signed in.
	const t = cp.spawnSync('gh', ['auth', 'token', '--user', REPO.split('/')[0]], { encoding: 'utf8' }), env = { ...process.env, ...(t.status === 0 ? { GH_TOKEN: t.stdout.trim() } : {}) };
	run('git', ['add', '-A']);
	run('git', ['commit', '-m', `Version ${version}`, '-m', news.map(s => '- ' + s).join('\n'), '-m', 'Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>']);
	run('git', ['push', 'origin', 'HEAD'], { env });
	const notes = `${news.map(s => '- ' + s).join('\n')}\n\n**You have the pack already?** Just start the game, it updates itself.\n\n**New here?** Download \`Install-9LB-PaCK.zip\` below, open it and double-click the file inside. It works for Lunar Client and for the normal Minecraft Launcher (Windows). For other launchers import \`9LB-PaCK.mrpack\`.`;
	console.log(run('gh', ['release', 'create', 'v' + version, '--repo', REPO, '--target', run('git', ['rev-parse', 'HEAD']), '--title', '9LB PaCK ' + version, '--notes', notes, ...['Install-9LB-PaCK.zip', '9LB-PaCK-for-Lunar.mrpack', '9LB-PaCK.mrpack', 'season.jar', 'groovebox.jar', 'pack.json'].map(f => path.join(out, f))], { env }));
	// The same way the games go.
	let live;
	// "latest" needs a moment.
	for (let i = 0; i < 20 && live?.version !== version; i++) { if (i) await new Promise(r => setTimeout(r, 3000)); live = JSON.parse(await get(PAGE + '/latest/download/pack.json', true) || '{}'); }
	if (live.version !== version) throw Error('it is online, but the page still shows ' + live.version);
	for (const f of live.files.slice(0, 2)) if (crypto.createHash('sha512').update(await get(f.url)).digest('hex') !== f.sha512) throw Error(f.name + ' on the page is not the right one');
	console.log(`${version} is online, and what players get was checked: ${PAGE}/latest`);
})().catch(e => { console.error(e.message); process.exit(1); });
