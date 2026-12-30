// Makes the one file for friends, with Lunar or the normal Minecraft Launcher: they double-click it, and it finds out by itself what they have.
// Our two mods are inside, the others are fetched from where the pack names them and checked. So nobody else's mod is passed on by us.
// usage: node tools/pack/make-installer.cjs <pack.mrpack> <out folder> [--public]
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const [pack, out] = process.argv.slice(2);
if (!out) { console.error('usage: node tools/pack/make-installer.cjs <pack.mrpack> <out folder>'); process.exit(2); }
// A world for the player's server list, { "name": ..., "ip": ... }. The file stays on the PC of whoever has it (.gitignore): the address of a private world does not belong on the internet. Without it the list stays empty.
const secret = path.join(__dirname, 'private.json'), WORLD = process.argv[4] !== '--public' && fs.existsSync(secret) ? JSON.parse(fs.readFileSync(secret, 'utf8')) : null;
const JAR = require('../dev/jdk.cjs') + '/bin/jar', here = f => path.join(__dirname, 'installer', f), NAME = 'Install 9LB PaCK.cmd';
const run = (args, cwd) => { const r = cp.spawnSync(JAR, args, { cwd, encoding: 'utf8' }); if (r.status) throw Error(r.stderr || r.error); };
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), '9lb-'));
run(['xf', path.resolve(pack)], tmp);
const index = JSON.parse(fs.readFileSync(path.join(tmp, 'modrinth.index.json'), 'utf8')), fabric = JSON.parse(fs.readFileSync(here('fabric-profile.json'), 'utf8'));
if (fabric.id !== `fabric-loader-${index.dependencies['fabric-loader']}-${index.dependencies.minecraft}`) throw Error('fabric-profile.json is for ' + fabric.id);
const mods = JSON.parse(fs.readFileSync(path.join(__dirname, 'mods.json'), 'utf8')).files;
// The game fetches the resource packs itself at its first start (client/update/UpdateClient.java), so this file only needs the mods.
const list = index.files.filter(f => !/^resourcepacks\/[^\\/]+\.zip$/.test(f.path)).map(f => { if (!/^mods\/[^\\/]+\.jar$/.test(f.path) || !f.downloads[0].startsWith('https://')) throw Error('unexpected: ' + f.path); const known = mods.find(m => m.path === f.path); return { name: path.basename(f.path), url: f.downloads[0], sha512: f.hashes.sha512, lunar: !known || known.who === 'all' }; });
/** Minecraft's list of servers: a compound with the list "servers". */
const servers = () => {
	const str = s => { const b = Buffer.from(s, 'utf8'), n = Buffer.alloc(2); n.writeUInt16BE(b.length); return Buffer.concat([n, b]); }, text = (k, v) => Buffer.concat([Buffer.from([8]), str(k), str(v)]);
	return Buffer.concat([Buffer.from([10]), str(''), Buffer.from([9]), str('servers'), Buffer.from([10, 0, 0, 0, 1]), text('ip', WORLD.ip), text('name', WORLD.name), Buffer.from([0]), Buffer.from([0])]);
};
const over = path.join(tmp, 'overrides'), walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]);
const settings = walk(over).map(f => [path.relative(over, f), f]).filter(([p]) => !p.startsWith('mods')).map(([p, f]) => ({ path: p, data: fs.readFileSync(f).toString('base64') }));
if (WORLD) settings.push({ path: 'servers.dat', data: servers().toString('base64') });
const lines = b => b.toString('base64').replace(/(.{120})/g, '$1\r\n').trim(), block = (n, b) => `#${n}\r\n${lines(b)}\r\n#END\r\n`, json = o => Buffer.from(JSON.stringify(o), 'utf8');
const script = fs.readFileSync(here('installer.ps1'), 'utf8').replace(/%PROFILE%/g, fabric.id).replace(/%MINECRAFT%/g, fabric.inheritsFrom);
const start = `@echo off
title 9LB PaCK
set "PACK_FILE=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$all = [IO.File]::ReadAllText($env:PACK_FILE); $i = $all.IndexOf('#SCR' + 'IPT'); $j = $all.IndexOf('#SCR' + 'IPTEND'); & ([scriptblock]::Create($all.Substring($i, $j - $i)))"
set "RESULT=%errorlevel%"
pause
exit /b %RESULT%
`;
fs.writeFileSync(path.join(tmp, NAME), start.replace(/\n/g, '\r\n') + '#SCRIPT\r\n' + script.replace(/\r?\n/g, '\r\n') + '#SCRIPTEND\r\n'
	+ block('LIST', json(list)) + block('SETTINGS', json(settings)) + block('FABRIC', fs.readFileSync(here('fabric-profile.json'))) + block('ICON', fs.readFileSync(path.join(__dirname, '../../src/main/resources/assets/season/icon.png')))
	+ block('SEASON', fs.readFileSync(path.join(over, 'mods/season.jar'))) + block('GROOVEBOX', fs.readFileSync(path.join(over, 'mods/groovebox.jar'))));
fs.mkdirSync(out, { recursive: true });
// As a zip, too, because chats and browsers do not let a .cmd through. It also runs from inside the zip, it needs no other file.
const zip = path.resolve(out, 'Install 9LB PaCK.zip');
fs.rmSync(zip, { force: true });
run(['cfM', zip, NAME], tmp);
fs.rmSync(tmp, { recursive: true, force: true });
console.log(`${zip}: ${(fs.statSync(zip).size / 1e6).toFixed(1)} MB, ${list.length} mods to fetch + 2 inside, ${settings.length} settings`);
