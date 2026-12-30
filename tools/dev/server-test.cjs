// Runs the tests of single parts on a real server without a window, each part in its own small server and its own world.
// usage: node tools/dev/server-test.cjs <copy folder> <part...|all|compile> [--good] [--at-once N] [--minutes N] [--after pid] [--mods <folder>]
// The copy folder is the one of gradle-copy.sh; it only gives the libraries and has to be made once, and again when they change: -I tools/dev/print-run.gradle --no-configuration-cache printRun
// --good takes only the parts that are tested from the project and everything else from .check/good, the last state in which everything worked, so half finished work of others does not matter.
// --only <words> takes only the tests with these words in their name, such as "here_test_*".
// --mods <folder> gives the servers these mods as well, as they are on Modrinth: for what print-run.gradle cannot take, because it was built with a newer Loom (Beautify).
//   node tools/dev/server-test.cjs <copy folder> keep [part...]   compiles and makes the project (or only these parts; "core" is the api) that state
// At most three servers run at once on this PC, whoever starts them; the others wait.
// Small on purpose, because the user may be playing: lowest priority, so it only gets what nothing else needs, one server at a time unless --at-once says more.
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const args = process.argv.slice(2), opt = (n, d) => { const i = args.indexOf('--' + n); return i < 0 ? d : +args.splice(i, 2)[1]; };
const atMods = args.indexOf('--mods'), moreMods = atMods < 0 ? '' : path.resolve(args.splice(atMods, 2)[1]), atOnly = args.indexOf('--only'), only = atOnly < 0 ? '' : args.splice(atOnly, 2)[1];
const atOnce = opt('at-once', 1), minutes = opt('minutes', 9), after = opt('after', 0), flag = n => { const i = args.indexOf('--' + n); if (i >= 0) args.splice(i, 1); return i >= 0; }, useGood = flag('good'), [copy, ...wanted] = args;
if (!copy || !wanted.length) { console.error('usage: node tools/dev/server-test.cjs <copy folder> <part...|all> [--at-once N] [--minutes N] [--after pid]'); process.exit(2); }
os.setPriority(os.constants.priority.PRIORITY_LOW);
const root = path.join(__dirname, '../..'), run = JSON.parse(fs.readFileSync(path.join(copy, 'run-setup.json'), 'utf8')), out = path.join(root, '.check/servers');
const lunar = require('./like-lunar.cjs');
const mod = JSON.parse(fs.readFileSync(path.join(root, 'src/gametest/resources/fabric.mod.json'), 'utf8')), classes = mod.entrypoints['fabric-gametest'], partOf = c => c.split('.')[3];
// The servers get their own classes, made from the project as it is now, so nobody has to wait for Gradle and the project may change while they run.
const snap = path.join(out, 'classes-' + process.pid), from = path.join(path.resolve(copy), 'build'), moved = f => f.split(from).join(path.join(snap, 'build')), cfg = path.join(snap, 'launch.cfg');
fs.mkdirSync(snap, { recursive: true });
process.on('exit', () => fs.rmSync(snap, { recursive: true, force: true }));
const good = path.join(root, '.check/good/src'), keep = wanted[0] === 'keep' && wanted.slice(1), live = new Set(keep || wanted), mixed = useGood || keep && keep.length > 0;
const PART = { main: /^java\/dev\/season\/([a-z]+)\//, client: /^java\/dev\/season\/client\/([a-z]+)\//, gametest: /^java\/dev\/season\/test\/([a-z]+)\// }, CORE = ['api', 'phone', 'ui', 'core'];
const whose = (set, rel) => { const p = (PART[set].exec(rel) || [])[1]; return !p || CORE.includes(p) || set === 'main' && p === 'client' ? 'core' : p; };
const sleep = ms => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms), alive = pid => { try { return process.kill(pid, 0); } catch { return false; } };
// One of three places. A place whose owner is gone is free.
let place;
const enter = () => { const dir = path.join(root, '.check/places'); fs.mkdirSync(dir, { recursive: true }); for (;;) { for (let i = 0; i < 3 && os.freemem() > 2 * 2 ** 30; i++) { const f = path.join(dir, String(i)); try { if (fs.existsSync(f) && !alive(+fs.readFileSync(f, 'utf8') || -1)) fs.rmSync(f); fs.writeFileSync(f, String(process.pid), { flag: 'wx' }); place = f; return; } catch { } } sleep(2000); } };
process.on('exit', () => { if (place) fs.rmSync(place, { force: true }); });
if (!after) enter();
const walk = d => !fs.existsSync(d) ? [] : fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]);
const quote = s => '"' + s.replace(/\\/g, '/') + '"', made = [], libs = run.classpath.filter(f => !f.startsWith(from) && fs.existsSync(f));
// The window and our page in Sodium's video settings need these to compile; a server never loads them.
const all = JSON.parse(fs.readFileSync(path.join(root, '.check/classpath.json'), 'utf8')), onlyToCompile = [...all.main, ...all.client].filter(f => /^(sodium|lwjgl-glfw)-.*\.jar$/.test(path.basename(f)));
const files = set => {
	const from = (base, ok) => walk(path.join(base, set, 'java')).filter(f => f.endsWith('.java') && !/[\\/]test[\\/]show[\\/]/.test(f) && ok(whose(set, path.relative(path.join(base, set), f).replace(/\\/g, '/'))));
	return !mixed ? from(path.join(root, 'src'), () => true) : [...from(path.join(root, 'src'), p => live.has(p)), ...from(good, p => !live.has(p))];
};
for (const set of ['main', 'client', 'gametest']) {
	const to = path.join(snap, 'build/classes/java', set), res = path.join(snap, 'build/resources', set), list = path.join(snap, set + '.args');
	fs.mkdirSync(to, { recursive: true }); fs.mkdirSync(res, { recursive: true });
	fs.writeFileSync(list, ['--release 21 -encoding UTF-8 -proc:none -nowarn -Xmaxerrs 40', '-d ' + quote(to), '-cp ' + quote([...made, ...libs, ...onlyToCompile].join(';')), ...files(set).map(quote)].join('\n'));
	const r = cp.spawnSync(path.join(path.dirname(run.java), 'javac.exe'), ['-J-Xmx700m', '-J-XX:+UseSerialGC', '@' + list], { encoding: 'utf8' });
	if (r.status) { console.error(set + ' does not compile\n' + (r.stderr || r.error)); process.exit(1); }
	made.push(to);
	const own = path.join(root, 'src', set, 'resources'), meta = path.join(res, 'fabric.mod.json');
	if (fs.existsSync(own)) fs.cpSync(own, res, { recursive: true });
	if (set === 'main') fs.writeFileSync(meta, fs.readFileSync(meta, 'utf8').replace('${version}', '0.0.0'));
}
if (wanted[0] === 'compile') { console.log('compiles'); process.exit(0); }
if (keep) {
	for (const set of ['main', 'client', 'gametest']) {
		for (const f of walk(path.join(good, set, 'java'))) if (!mixed || live.has(whose(set, path.relative(path.join(good, set), f).replace(/\\/g, '/')))) fs.rmSync(f);
		for (const f of walk(path.join(root, 'src', set, 'java'))) { const rel = path.relative(path.join(root, 'src', set), f); if (!mixed || live.has(whose(set, rel.replace(/\\/g, '/')))) { const to = path.join(good, set, rel); fs.mkdirSync(path.dirname(to), { recursive: true }); fs.copyFileSync(f, to); } }
	}
	console.log('kept as the state that works: ' + (keep.length ? keep.join(', ') : 'everything')); process.exit(0);
}
fs.writeFileSync(cfg, moved(fs.readFileSync(path.join(copy, '.gradle/loom-cache/launch.cfg'), 'utf8')));
const parts = wanted[0] === 'all' ? [...new Set(classes.map(partOf))] : wanted;
for (const p of parts) if (!classes.some(c => partOf(c) === p)) { console.error('no tests for ' + p); process.exit(2); }
const one = part => new Promise(done => {
	const dir = path.join(out, part), res = path.join(dir, 'mod'), world = path.join(dir, 'run'), log = path.join(dir, 'log.txt'), report = path.join(dir, 'report.xml');
	// Somebody else may be testing the same part. That must not end the other parts.
	try { fs.rmSync(dir, { recursive: true, force: true }); } catch (e) { console.log(`## ${part}: NOT TESTED, its folder is in use (${e.code})`); return done(false); }
	fs.mkdirSync(res, { recursive: true }); fs.mkdirSync(world);
	if (moreMods) fs.cpSync(moreMods, path.join(world, 'mods'), { recursive: true });
	// Everything the tests bring along, but only this part's classes in the list.
	fs.cpSync(path.join(root, 'src/gametest/resources'), res, { recursive: true });
	fs.writeFileSync(path.join(res, 'fabric.mod.json'), JSON.stringify({ ...mod, entrypoints: { 'fabric-gametest': classes.filter(c => partOf(c) === part) } }));
	const cpath = run.classpath.map(f => /[\\/]build[\\/]resources[\\/]gametest$/.test(f) ? res : moved(f)), file = path.join(dir, 'java.args'), q = s => '"' + s.replace(/\\/g, '/') + '"';
	fs.writeFileSync(file, [...run.jvm.filter(a => !a.startsWith('@')).map(a => a.startsWith('-Dfabric.dli.config=') ? '-Dfabric.dli.config=' + cfg : a), '-Dfabric-api.gametest.report-file=' + report.replace(/\\/g, '/'), ...(only ? ['-Dfabric-api.gametest.filter=' + only] : []), '-Xmx1300m', '-XX:+UseSerialGC', '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1'].map(q).join('\n') + '\n-cp ' + q(cpath.join(';')) + '\n');
	const t = Date.now(), fd = fs.openSync(log, 'w'), p = cp.spawn(lunar.java, [...lunar.limits, '@' + file, run.main, ...run.args], { cwd: world, stdio: ['ignore', fd, fd] });
	let late = false; const stop = setTimeout(() => { late = true; p.kill(); }, minutes * 60000);
	p.on('exit', code => {
		clearTimeout(stop); fs.closeSync(fd);
		const x = fs.existsSync(report) ? fs.readFileSync(report, 'utf8') : '', cases = [...x.matchAll(/<testcase\b([^>]*?)(\/>|>([\s\S]*?)<\/testcase>)/g)], bad = cases.filter(c => /<(failure|error)/.test(c[3] || ''));
		console.log(`## ${part}: ${cases.length - bad.length} of ${cases.length} passed in ${Math.round((Date.now() - t) / 1000)} s` + (late ? ', STOPPED after ' + minutes + ' minutes' : !cases.length ? `, NO RESULT (exit ${code}), see .check/servers/${part}/log.txt` : ''));
		for (const c of bad) console.log('  FAILED ' + (/\sname="([^"]*)"/.exec(c[1]) || [])[1] + ': ' + ((/message="([^"]*)"/.exec(c[3]) || [])[1] || c[3].replace(/<[^>]*>/g, '')).trim().slice(0, 300));
		done(!bad.length && cases.length && !late);
	});
});
(async () => {
	// Another run of this tool that has to end first, so there is never more than one server.
	const busy = () => { try { return process.kill(after, 0); } catch { return false; } };
	while (after && busy()) await new Promise(r => setTimeout(r, 3000));
	if (after) enter();
	const queue = [...parts]; let ok = true;
	await Promise.all(Array.from({ length: atOnce }, async () => { while (queue.length) ok = await one(queue.shift()) && ok; }));
	process.exit(ok ? 0 : 1);
})();
