// Once per Minecraft or Fabric version: gathers the libraries check.cjs needs. usage: node tools/dev/check-setup.cjs <copy folder in which Gradle has built the mod>
const fs = require('fs'), os = require('os'), path = require('path');
const copy = process.argv[2], root = path.join(__dirname, '../..'), gradle = path.join(os.homedir(), '.gradle/caches'), work = path.join(root, '.check');
const prop = n => fs.readFileSync(path.join(root, 'gradle.properties'), 'utf8').match(new RegExp('^' + n + '=(\\S+)', 'm'))[1], version = prop('minecraft_version');
const list = p => fs.existsSync(p) ? fs.readdirSync(p).map(f => path.join(p, f)) : [], walk = d => list(d).flatMap(f => fs.statSync(f).isDirectory() ? walk(f) : [f]);
const jarsOf = (g, n, v) => walk(path.join(gradle, 'modules-2/files-2.1', g, n, ...(v ? [v] : []))).filter(f => f.endsWith('.jar') && !/-(sources|javadoc|natives-[\w-]+)\.jar$/.test(f));
const libs = JSON.parse(fs.readFileSync(path.join(gradle, 'fabric-loom', version, 'mojang_minecraft_info.json'), 'utf8')).libraries.map(l => l.name.split(':')).filter(l => !l[3]).flatMap(([g, n, v]) => jarsOf(g, n, v).slice(0, 1));
const game = p => list(path.join(gradle, 'fabric-loom/minecraftMaven/net/minecraft', p)).filter(d => path.basename(d).startsWith(version + '-loom.mappings')).flatMap(list).filter(f => f.endsWith('.jar') && !f.endsWith('-sources.jar'));
fs.mkdirSync(path.join(work, 'mods'), { recursive: true });
const mods = walk(path.join(copy, '.gradle/loom-cache/remapped_mods')).filter(f => f.endsWith('.jar') && !/-sources\.jar$/.test(f)).map(f => { const to = path.join(work, 'mods', path.basename(f)); fs.copyFileSync(f, to); return to; });
const isClient = f => /-client(only)?[-.]|sodium/.test(path.basename(f));
const latest = (g, n) => jarsOf(g, n).sort().slice(-1);
const test = [['org.junit.jupiter', 'junit-jupiter-api'], ['org.junit.jupiter', 'junit-jupiter-engine'], ['org.junit.jupiter', 'junit-jupiter-params'], ['org.junit.platform', 'junit-platform-commons'], ['org.junit.platform', 'junit-platform-engine'], ['org.junit.platform', 'junit-platform-launcher'], ['org.opentest4j', 'opentest4j'], ['org.apiguardian', 'apiguardian-api']].flatMap(a => latest(...a));
const loader = jarsOf('net.fabricmc', 'fabric-loader', prop('loader_version')), mixin = [...latest('net.fabricmc', 'sponge-mixin'), ...latest('io.github.llamalad7', 'mixinextras-fabric')];
const java = walk(path.join(os.homedir(), '.lunarclient/jre')).filter(f => /zulu21.*[\\/]bin[\\/]java\.exe$/.test(f)).pop() || require('./jdk.cjs') + '/bin/java.exe';
const out = { main: [...game('minecraft-common'), ...loader, ...mixin, ...mods.filter(f => !isClient(f)), ...libs], client: [...game('minecraft-clientonly'), ...mods.filter(isClient)], test, java };
fs.writeFileSync(path.join(work, 'classpath.json'), JSON.stringify(out, null, 1));
console.log(`${out.main.length} for the server side (${mods.length} Fabric parts), ${out.client.length} for the client, ${test.length} for tests, java ${java}`);
