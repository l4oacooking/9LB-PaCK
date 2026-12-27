// Starts a real server from the finished server folder, lets the finished pack join it over the network, and stops both.
// usage: node tools/dev/real-server.cjs <server folder of the pack> <unpacked pack for players>
// It writes eula=true into its own copy, so only use it with the user's yes to Minecraft's rules (given 2026-12-26 for tests on this PC). Only this PC can reach the server.
const fs = require('fs'), path = require('path'), cp = require('child_process');
const [from, pack] = process.argv.slice(2);
if (!pack) { console.error('usage: node tools/dev/real-server.cjs <server folder> <unpacked pack>'); process.exit(2); }
const root = path.join(__dirname, '../..'), dir = path.join(root, '.check/server-real'), log = path.join(root, '.check/server-real.log'), clientLog = path.join(root, '.check/server-client.log'), lunar = require('./like-lunar.cjs');
for (const f of ['world', 'mods', 'config', 'logs']) fs.rmSync(path.join(dir, f), { recursive: true, force: true });
fs.cpSync(from, dir, { recursive: true });
fs.writeFileSync(path.join(dir, 'eula.txt'), 'eula=true\n');
fs.writeFileSync(path.join(dir, 'server.properties'), fs.readFileSync(path.join(from, 'server.properties'), 'utf8') + 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=25599\nspawn-protection=0\nview-distance=8\nlevel-seed=9LB PaCK\n');
fs.mkdirSync(path.join(dir, 'config/voicechat'), { recursive: true });
fs.writeFileSync(path.join(dir, 'config/voicechat/voicechat-server.properties'), 'port=24499\nbind_address=127.0.0.1\n');
const out = fs.createWriteStream(log), server = cp.spawn(lunar.java, [...lunar.limits, '-Xmx2G', '-jar', 'fabric-server.jar', 'nogui'], { cwd: dir });
let text = '', client;
const say = s => server.stdin.write(s + '\n'), end = setTimeout(() => { console.log('took too long, stopping'); stop(); }, 6 * 60000);
const stop = () => { clearTimeout(end); if (client && client.exitCode === null) client.kill(); say('stop'); setTimeout(() => server.kill(), 40000).unref(); };
const seen = (what, then) => { const look = setInterval(() => { if (what.test(text)) { clearInterval(look); then(); } }, 300); look.unref(); };
const read = b => { text += b; out.write(b); };
server.stdout.on('data', read); server.stderr.on('data', read);
seen(/Done \(/, () => {
	console.log('server is up: ' + text.match(/Done \([^)]*\)/)[0]);
	client = cp.spawn('sh', ['tools/dev/gradle-copy.sh', '.', '.check/trial', '.check/server-client.log', '-I', path.join(root, 'tools/dev/pack-client.gradle').replace(/\\/g, '/'), '--no-configuration-cache', '-PpackDir=' + path.resolve(pack).replace(/\\/g, '/'), '-PpackOn=127.0.0.1:25599', 'packClient'], { cwd: root, stdio: ['ignore', 'pipe', 'pipe'] });
	client.stdout.on('data', b => process.stdout.write(b));
	client.on('exit', code => { console.log('client ended with ' + code); say('save-all flush'); setTimeout(stop, 4000); });
});
seen(/joined the game/, () => { console.log('somebody joined'); for (const c of ['time set 6000', 'gamerule advance_time false', 'give @a season:bank_counter', 'give @a minecraft:iron_ingot 64', 'give @a season:market_display', 'list']) say(c); });
server.on('exit', code => {
	clearTimeout(end);
	console.log('server ended with ' + code);
	for (const l of text.split(/\r?\n/).filter(l => /\/(ERROR|FATAL)\]|Exception|season.*WARN|WARN.*season/.test(l)).slice(0, 25)) console.log('  ' + l.slice(0, 260));
	console.log('saved: ' + (fs.existsSync(path.join(dir, 'world/data')) ? fs.readdirSync(path.join(dir, 'world/data')).filter(f => f.startsWith('season')).join(', ') : 'nothing'));
	process.exit(code || 0);
});
