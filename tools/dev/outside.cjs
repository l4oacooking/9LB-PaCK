// Compiles one Java file and runs it with Minecraft's own classes and libraries, without starting the game.
// It runs on the Java 21 that Lunar uses for the game, because crashes in native code depend on the version.
// usage: node outside.cjs <copy or project folder> <Main.java> [arguments...]     (Gradle must have built the project once)
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const [project, main, ...args] = process.argv.slice(2);
if (!main) { console.error('usage: node outside.cjs <project folder> <Main.java> [arguments...]'); process.exit(2); }
const home = os.homedir(), gradle = path.join(home, '.gradle/caches'), jdk = require('./jdk.cjs');
const version = fs.readFileSync(path.join(project, 'gradle.properties'), 'utf8').match(/^minecraft_version=(\S+)/m)[1];
const list = p => fs.existsSync(p) ? fs.readdirSync(p).map(f => path.join(p, f)) : [];
const jars = [], missing = [];
const info = JSON.parse(fs.readFileSync(path.join(gradle, 'fabric-loom', version, 'mojang_minecraft_info.json'), 'utf8'));
for (const l of info.libraries) {
	const [group, name, v, kind] = l.name.split(':');
	if (kind && kind !== 'natives-windows') continue;
	const file = `${name}-${v}${kind ? '-' + kind : ''}.jar`, found = list(path.join(gradle, 'modules-2/files-2.1', group, name, v)).map(d => path.join(d, file)).find(f => fs.existsSync(f));
	if (found) jars.push(found); else if (!kind) missing.push(l.name);
}
// The game with readable names, as Loom prepared it.
for (const part of ['minecraft-common', 'minecraft-clientonly', 'minecraft-merged']) for (const d of list(path.join(gradle, 'fabric-loom/minecraftMaven/net/minecraft', part))) if (path.basename(d).startsWith(version + '-loom.mappings')) jars.push(...list(d).filter(f => f.endsWith('.jar') && !f.endsWith('-sources.jar')));
const built = ['build/classes/java/main', 'build/classes/java/client', 'build/resources/main', 'build/resources/client'].map(f => path.resolve(project, f)).filter(fs.existsSync);
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'outside-')), all = [out, ...built, ...jars].join(path.delimiter);
if (missing.length) console.error('not in the Gradle cache: ' + missing.join(', '));
const lunar = list(path.join(home, '.lunarclient/jre')).flatMap(list).filter(f => /zulu21/.test(f)).map(f => path.join(f, 'bin/java.exe')).filter(fs.existsSync).pop();
if (!lunar) console.error("Lunar's Java 21 was not found, using " + jdk);
const run = (exe, a) => { const r = cp.spawnSync(exe, a, { stdio: 'inherit' }); return r.status === null ? 1 : r.status; };
// Classpaths this long only fit into a file.
const q = s => '"' + s.replace(/\\/g, '/') + '"', arg = path.join(out, 'args');
fs.writeFileSync(arg, '-cp ' + q(all) + '\n');
let code = run(path.join(jdk, 'bin/javac.exe'), ['--release', '21', '-encoding', 'UTF-8', '-proc:none', '-nowarn', '-d', out, '@' + arg, main]);
if (!code) code = run(lunar || path.join(jdk, 'bin/java.exe'), ['@' + arg, [(fs.readFileSync(main, 'utf8').match(/^package\s+([\w.]+);/m) || [])[1], path.basename(main, '.java')].filter(Boolean).join('.'), ...args]);
// c0000374 or c0000005 here = native code wrote where it must not. The program then dies without a word.
if (code) console.error('exit code ' + code + ' = 0x' + (code >>> 0).toString(16));
fs.rmSync(out, { recursive: true, force: true });
process.exit(code ? 1 : 0);
