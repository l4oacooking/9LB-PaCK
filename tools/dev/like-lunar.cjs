// Lunar runs Minecraft on its own Java 21 and without some parts of it. On 2026-12-26 "jdk.random" was missing there: RandomGenerator.getDefault() ended the world a few seconds after joining,
// while every test on the complete Java 23 of this PC passed. So everything we test runs on Lunar's Java, without the parts that nothing asks for by name.
const cp = require('child_process'), fs = require('fs'), os = require('os'), path = require('path');
const walk = (d, n = 0) => n > 4 || !fs.existsSync(d) ? [] : fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name), n + 1) : e.name === 'java.exe' ? [path.join(d, e.name)] : []);
const build = f => (f.match(/jre21\.0\.([\d.]+)/) || [0, '0'])[1].split('.').map(Number);
const java = walk(path.join(os.homedir(), '.lunarclient/jre')).filter(f => /jre21\./.test(f)).sort((a, b) => build(a)[0] - build(b)[0]).pop();
if (!java) throw Error('Lunar has no Java 21 here');
const limits = ['--limit-modules', cp.execFileSync(java, ['--list-modules'], { encoding: 'utf8' }).split(/\r?\n/).map(l => l.split('@')[0].trim()).filter(m => m && m !== 'jdk.random').join(',')];
module.exports = { java, limits };
if (require.main === module) console.log(java + '\n' + limits.join('='));
