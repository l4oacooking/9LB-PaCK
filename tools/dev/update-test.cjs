// Tries the update of the pack in the real game: an older version starts, finds a newer one on a page that only this PC sees, shows the window, and after it has closed the files have to be the new ones.
// usage: node tools/dev/update-test.cjs <unpacked pack with an older season.jar>      needs .check/release from: node tools/release.cjs "..." --dry --url http://127.0.0.1:8599/
const fs = require('fs'), path = require('path'), cp = require('child_process'), http = require('http'), crypto = require('crypto');
const root = path.join(__dirname, '../..'), dir = path.resolve(process.argv[2]), mods = path.join(dir, 'mods'), from = path.join(root, '.check/release'), pack = JSON.parse(fs.readFileSync(path.join(from, 'pack.json'), 'utf8'));
const sha = f => crypto.createHash('sha512').update(fs.readFileSync(f)).digest('hex');
if (/javaw/i.test(cp.execFileSync('tasklist', ['/FI', 'IMAGENAME eq javaw.exe'], { encoding: 'utf8' }))) { console.error('the user is playing, no game started'); process.exit(3); }
// Something the pack no longer has, and something the player added.
const last = pack.files.at(-1); pack.files.pop(); pack.gone.push(last.name);
fs.copyFileSync(path.join(root, '.check/fetched', last.name), path.join(mods, last.name));
fs.writeFileSync(path.join(mods, 'mine.jar.txt'), 'mine');
console.log('before: season ' + sha(path.join(mods, 'season.jar')).slice(0, 8) + ', new one ' + pack.files[0].sha512.slice(0, 8) + ', must go: ' + last.name);
const asked = [], page = http.createServer((q, a) => { asked.push(q.url); if (q.url === '/pack.json') return a.end(JSON.stringify(pack)); const f = path.join(from, path.basename(q.url)); if (!fs.existsSync(f)) { a.statusCode = 404; return a.end(); } fs.createReadStream(f).pipe(a); }).listen(8599, '127.0.0.1');
const p = cp.spawn('sh', ['tools/dev/gradle-copy.sh', '.', '.check/trial', '.check/update-client.log', '-I', path.join(root, 'tools/dev/pack-client.gradle').replace(/\\/g, '/'), '--no-configuration-cache', '-PpackDir=' + dir.replace(/\\/g, '/'), 'packClient'], { cwd: root, stdio: 'inherit', env: { ...process.env, SEASON_LOOK: 'update', JAVA_TOOL_OPTIONS: '-Dseason.updates=http://127.0.0.1:8599/pack.json' } });
p.on('exit', code => setTimeout(() => {
	page.close();
	const wrong = pack.files.filter(f => !fs.existsSync(path.join(mods, f.name)) || sha(path.join(mods, f.name)) !== f.sha512).map(f => f.name);
	console.log(`game ended with ${code}, asked for: ${asked.join(' ')}`);
	console.log(wrong.length ? 'NOT the new ones: ' + wrong.join(', ') : 'all files are the new ones');
	console.log(fs.existsSync(path.join(mods, last.name)) ? 'STILL THERE: ' + last.name : last.name + ' is gone from mods, kept: ' + fs.existsSync(path.join(dir, '9lb-update/old', last.name)));
	for (const f of ['log.txt', 'last.txt', 'failed.txt']) { const x = path.join(dir, '9lb-update', f); if (fs.existsSync(x)) console.log(f + ': ' + fs.readFileSync(x, 'utf8').trim()); }
	process.exit(wrong.length || fs.existsSync(path.join(mods, last.name)) ? 1 : 0);
}, 6000));
