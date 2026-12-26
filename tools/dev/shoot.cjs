// Starts the game once for one scene of src/gametest/java/dev/season/test/show and collects its photos. Without Gradle, so many scenes can be written at the same time.
// usage: node tools/dev/shoot.cjs <Scene> [--minutes N] [--only word] [--compile]
//   photos: .check/show/<Scene>/shots, log: .check/show/<Scene>/log.txt. SEASON_ONLY (--only) is handed to the scene, so it can take just some of its photos.
// Needs .check/studio once: sh tools/dev/gradle-copy.sh . .check/studio .check/studio.log -I "$(pwd -W)/tools/dev/print-client.gradle" --no-configuration-cache printClient
// Only one game at a time, the others wait. Never starts while the user plays.
const fs = require('fs'), path = require('path'), cp = require('child_process');
const args = process.argv.slice(2), opt = (n, d) => { const i = args.indexOf('--' + n); return i < 0 ? d : args.splice(i, 2)[1]; }, only = opt('only', ''), minutes = +opt('minutes', 5), i = args.indexOf('--compile'), compile = i >= 0 && args.splice(i, 1), [scene] = args;
if (!/^[A-Z]\w+$/.test(scene || '')) { console.error('usage: node tools/dev/shoot.cjs <Scene> [--minutes N] [--only word] [--compile]'); process.exit(2); }
const root = path.join(__dirname, '../..'), studio = path.join(root, '.check/studio'), run = JSON.parse(fs.readFileSync(path.join(studio, 'run-client.json'), 'utf8')), src = path.join(root, 'src/gametest/java/dev/season/test/show');
const dir = path.join(root, '.check/show', scene), classes = path.join(dir, 'classes'), res = path.join(dir, 'mod'), world = path.join(dir, 'run'), shots = path.join(dir, 'shots'), log = path.join(dir, 'log.txt');
const q = s => '"' + s.replace(/\\/g, '/') + '"', sleep = ms => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms), alive = pid => { try { return process.kill(pid, 0); } catch { return false; } };
fs.mkdirSync(shots, { recursive: true });
for (const d of [classes, res]) { fs.rmSync(d, { recursive: true, force: true }); fs.mkdirSync(d, { recursive: true }); }
const cpath = [classes, res, ...run.classpath.filter(f => !/[\\/]build[\\/](classes[\\/]java|resources)[\\/]gametest$/.test(f))];
const files = fs.readdirSync(src).filter(f => f === 'Studio.java' || f === 'Actor.java' || f.startsWith(scene)).map(f => path.join(src, f));
fs.writeFileSync(path.join(dir, 'javac.args'), ['--release 21 -encoding UTF-8 -proc:none -nowarn -Xmaxerrs 40', '-d ' + q(classes), '-cp ' + q(cpath.join(';')), ...files.map(q)].join('\n'));
const c = cp.spawnSync(path.join(path.dirname(run.java), 'javac.exe'), ['-J-Xmx500m', '@' + path.join(dir, 'javac.args')], { encoding: 'utf8' });
if (c.status) { console.error('does not compile\n' + c.stderr); process.exit(1); }
if (compile) { console.log('compiles'); process.exit(0); }
fs.writeFileSync(path.join(res, 'fabric.mod.json'), JSON.stringify({ schemaVersion: 1, id: 'season-test', version: '1.0.0', environment: '*', entrypoints: { 'fabric-client-gametest': ['dev.season.test.show.' + scene] } }));
const lock = path.join(root, '.check/show/game.lock'); let told = false;
for (;;) {
	try { if (fs.existsSync(lock) && !alive(+fs.readFileSync(lock, 'utf8') || -1)) fs.rmSync(lock); fs.writeFileSync(lock, String(process.pid), { flag: 'wx' }); break; } catch { if (!told) console.log('waiting for the game of another scene'); told = true; sleep(1500); }
}
process.on('exit', () => fs.rmSync(lock, { force: true }));
if (/javaw/i.test(cp.execFileSync('tasklist', ['/FI', 'IMAGENAME eq javaw.exe'], { encoding: 'utf8' }))) { console.error('the user is playing, no game started'); process.exit(3); }
fs.rmSync(world, { recursive: true, force: true }); fs.mkdirSync(world, { recursive: true });
fs.writeFileSync(path.join(dir, 'java.args'), [...run.jvm.filter(a => !a.startsWith('@') && !a.includes('testModResourcesPath')), '-Dfabric.client.gametest.disableNetworkSynchronizer=true', '-Dseason.shots=' + shots.replace(/\\/g, '/'), '-Xmx3G'].map(q).join('\n') + '\n-cp ' + q(cpath.join(';')) + '\n');
const t = Date.now(), fd = fs.openSync(log, 'w'), p = cp.spawn(run.java, ['@' + path.join(dir, 'java.args'), run.main, ...run.args, '--username', 'L4oa'], { cwd: world, env: { ...process.env, SEASON_ONLY: only }, stdio: ['ignore', fd, fd] });
let late = false; const stop = setTimeout(() => { late = true; p.kill(); }, minutes * 60000);
p.on('exit', code => {
	clearTimeout(stop); fs.closeSync(fd);
	const text = fs.readFileSync(log, 'utf8'), wrong = [...text.matchAll(/^.*SCENE WRONG.*$/gm)].map(m => m[0].slice(0, 400));
	console.log(`${scene}: exit ${code}${late ? ' STOPPED after ' + minutes + ' minutes' : ''} in ${Math.round((Date.now() - t) / 1000)} s, photos: ` + fs.readdirSync(shots).filter(f => /png$/.test(f) && fs.statSync(path.join(shots, f)).mtimeMs > t).join(' '));
	for (const m of text.matchAll(/^.*SCENE (?:NOTE|WRONG).*$/gm)) console.log(m[0].slice(0, 400));
	if (code && !wrong.length) console.log(text.split(/\r?\n/).filter(l => /Exception|Error|^\s+at dev\.season/.test(l)).slice(0, 14).join('\n'));
	process.exit(code || late ? 1 : 0);
});
