// Shows Minecraft's own code for a class, so nothing about it has to be guessed. Reading only; none of it goes into the mod.
// usage: node read-mc.cjs <project folder> <output folder> <class...>     example: node read-mc.cjs . out net.minecraft.client.sounds.SoundEngine
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const [project, out, ...classes] = process.argv.slice(2);
if (!classes.length) { console.error('usage: node read-mc.cjs <project folder> <output folder> <class...>'); process.exit(2); }
const gradle = path.join(os.homedir(), '.gradle/caches'), jdk = require('./jdk.cjs');
const version = fs.readFileSync(path.join(project, 'gradle.properties'), 'utf8').match(/^minecraft_version=(\S+)/m)[1];
const list = p => fs.existsSync(p) ? fs.readdirSync(p).map(f => path.join(p, f)) : [];
const jars = ['minecraft-common', 'minecraft-clientonly', 'minecraft-merged'].flatMap(part => list(path.join(gradle, 'fabric-loom/minecraftMaven/net/minecraft', part))).filter(d => path.basename(d).startsWith(version + '-loom.mappings')).flatMap(list).filter(f => f.endsWith('.jar') && !f.endsWith('-sources.jar'));
const flower = list(path.join(gradle, 'modules-2/files-2.1/org.vineflower/vineflower')).flatMap(list).flatMap(list).filter(f => /vineflower-[\d.]+\.jar$/.test(f)).pop();
if (!jars.length || !flower) { console.error('Run Gradle once for this Minecraft version first (jars ' + jars.length + ', vineflower ' + !!flower + ')'); process.exit(1); }
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'read-mc-'));
for (const c of classes) {
	const p = c.replace(/\./g, '/');
	for (const j of jars) {
		const names = cp.execFileSync(path.join(jdk, 'bin/jar.exe'), ['tf', j], { maxBuffer: 1 << 28 }).toString().split(/\r?\n/).filter(n => n === p + '.class' || n.startsWith(p + '$'));
		if (names.length) cp.execFileSync(path.join(jdk, 'bin/jar.exe'), ['xf', j, ...names], { cwd: tmp });
	}
	if (!fs.existsSync(path.join(tmp, p + '.class'))) console.error('no such class: ' + c);
}
fs.mkdirSync(out, { recursive: true });
cp.spawnSync(path.join(jdk, 'bin/java.exe'), ['-jar', flower, '--log-level=error', ...jars.map(j => '-e=' + j), tmp, path.resolve(out)], { stdio: 'inherit' });
fs.rmSync(tmp, { recursive: true, force: true });
for (const c of classes) { const f = path.join(out, c.replace(/\./g, '/') + '.java'); if (fs.existsSync(f)) console.log(f + '  ' + fs.readFileSync(f, 'utf8').split('\n').length + ' lines'); }
