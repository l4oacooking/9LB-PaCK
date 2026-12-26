// Compiles one part of the mod in seconds, without Gradle, and can run its unit tests. Several can run at the same time.
// usage: node tools/dev/check.cjs <part|base|all> [--test]        parts: the folders in src/main/java/dev/season
// It needs one Gradle run before (tools/dev/check-setup.cjs copies the libraries from it).
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const root = path.join(__dirname, '../..'), work = path.join(root, '.check'), jdk = require('./jdk.cjs') + '/bin/', part = process.argv[2], test = process.argv.includes('--test');
if (!part) { console.error('usage: node tools/dev/check.cjs <part|base|all> [--test]'); process.exit(2); }
// The user may be playing on this PC.
os.setPriority(os.constants.priority.PRIORITY_LOW);
const lib = JSON.parse(fs.readFileSync(path.join(work, 'classpath.json'), 'utf8'));
// Games are written against the four contract files of the arena only. Everything else talks through dev.season.api.
const NEEDS = { games: ['Game', 'Round', 'Match', 'Games'], races: ['Game', 'Round', 'Match', 'Games'] }, BASE = ['api', 'phone'], CBASE = ['ui', 'phone', 'look'];
const walk = d => !fs.existsSync(d) ? [] : fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : e.name.endsWith('.java') ? [path.join(d, e.name)] : []);
const flat = d => fs.existsSync(d) ? fs.readdirSync(d).filter(f => f.endsWith('.java')).map(f => path.join(d, f)) : [];
const J = s => path.join(root, 'src', s, 'java/dev/season'), main = J('main'), client = J('client') + '/client', tests = J('test'), games = J('gametest') + '/test';
const javac = (out, cpath, files, what) => {
	fs.mkdirSync(out, { recursive: true });
	if (!files.length) return true;
	const arg = path.join(out, '../' + path.basename(out) + '.args'), q = s => '"' + s.replace(/\\/g, '/') + '"';
	fs.writeFileSync(arg, ['--release 21 -encoding UTF-8 -proc:none -nowarn -Xmaxerrs 60', '-d ' + q(out), '-cp ' + q(cpath.join(';')), ...files.map(q)].join('\n'));
	const r = cp.spawnSync(jdk + 'javac.exe', ['-J-Xmx600m', '-J-XX:+UseSerialGC', '@' + arg], { encoding: 'utf8' }), text = (r.stdout + r.stderr).split(/\r?\n/).filter(l => !/^(Note|warning):|^\d+ warning/.test(l)).join('\n').trim();
	if (r.status) console.log(`--- ${what}: does not compile\n` + text.replaceAll(root.replace(/\\/g, '/') + '/', '').replaceAll(root + '\\', ''));
	return !r.status;
};
const newest = files => Math.max(0, ...files.map(f => fs.statSync(f).mtimeMs));
// The shared core is compiled once and again only when it changed.
const baseMain = [...flat(main), ...BASE.flatMap(p => walk(path.join(main, p)))], baseClient = [...flat(client), ...CBASE.flatMap(p => walk(path.join(client, p)))];
const base = path.join(work, 'base'), stamp = path.join(base, 'stamp');
if (!fs.existsSync(stamp) || fs.statSync(stamp).mtimeMs < newest([...baseMain, ...baseClient]) || part === 'base') {
	const tmp = path.join(work, 'base-' + process.pid);
	if (!javac(tmp + '/main', lib.main, baseMain, 'core') || !javac(tmp + '/client', [tmp + '/main', ...lib.main, ...lib.client], baseClient, 'core, client side')) { fs.rmSync(tmp, { recursive: true, force: true }); process.exit(1); }
	fs.writeFileSync(tmp + '/stamp', '');
	try { fs.rmSync(base, { recursive: true, force: true }); fs.renameSync(tmp, base); } catch (e) { if (!fs.existsSync(stamp)) throw e; fs.rmSync(tmp, { recursive: true, force: true }); }
	if (part === 'base') { console.log('core compiles'); process.exit(0); }
}
const all = fs.readdirSync(main, { withFileTypes: true }).filter(e => e.isDirectory() && !BASE.includes(e.name)).map(e => e.name);
const parts = part === 'all' ? all : [part], contract = part === 'all' ? [] : (NEEDS[part] || []).map(f => path.join(main, 'arena', f + '.java'));
if (part !== 'all' && !all.includes(part)) { console.error('no such part: ' + part + '. There are: ' + all.join(', ')); process.exit(2); }
const out = path.join(work, 'run-' + part + '-' + process.pid), done = c => { fs.rmSync(out, { recursive: true, force: true }); process.exit(c); };
const m = [path.join(base, 'main'), ...lib.main], c = [path.join(out, 'main'), path.join(base, 'client'), ...m, ...lib.client];
if (!javac(path.join(out, 'main'), m, [...contract, ...parts.flatMap(p => walk(path.join(main, p)))], 'server side')) done(1);
if (!javac(path.join(out, 'client'), c, parts.flatMap(p => walk(path.join(client, p))), 'client side')) done(1);
const g = parts.flatMap(p => walk(path.join(games, p)));
if (!javac(path.join(out, 'game'), [path.join(out, 'client'), ...c], g, 'tests in the game')) done(1);
const t = [...parts, ...(part === 'all' ? ['api'] : [])].flatMap(p => walk(path.join(tests, p)));
if (!test) { console.log(`${part} compiles` + (t.length ? `, ${t.length} test files not run (--test)` : '')); done(0); }
if (!t.length) { console.log(`${part} compiles, but has no unit tests in src/test/java/dev/season/${part}`); done(0); }
if (!javac(path.join(out, 'test'), [path.join(out, 'main'), ...m, ...lib.test], [...t, path.join(__dirname, 'RunTests.java')], 'unit tests')) done(1);
const arg = path.join(out, 'run.args');
fs.writeFileSync(arg, '-Xmx600m -XX:+UseSerialGC -cp "' + [path.join(out, 'test'), path.join(out, 'main'), path.join(root, 'src/main/resources'), ...m, ...lib.test].join(';').replace(/\\/g, '/') + '"');
const lunar = require('./like-lunar.cjs'), r = cp.spawnSync(lunar.java, [...lunar.limits, '@' + arg, 'RunTests', path.join(out, 'test')], { stdio: 'inherit', timeout: 110000 });
if (r.error) console.log('tests stopped: ' + r.error.message);
done(r.status || (r.error ? 1 : 0));
