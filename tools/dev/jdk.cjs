// Where the Java for building is on this PC (21 or newer). GRADLE_JDK wins, then the usual folders, then JAVA_HOME.
// usage: require('./jdk.cjs') gives the folder; node tools/dev/jdk.cjs prints it.
const fs = require('fs'), path = require('path');
const exe = d => ['java.exe', 'java'].some(f => fs.existsSync(path.join(d, 'bin', f))) && ['jar.exe', 'jar'].some(f => fs.existsSync(path.join(d, 'bin', f)));
const age = d => { try { return +/JAVA_VERSION="(\d+)/.exec(fs.readFileSync(path.join(d, 'release'), 'utf8'))[1]; } catch { return 0; } };
const usual = ['Java', 'Eclipse Adoptium', 'Microsoft', 'Zulu', 'Amazon Corretto'].map(v => path.join(process.env.ProgramFiles || 'C:/Program Files', v))
	.flatMap(d => fs.existsSync(d) ? fs.readdirSync(d).map(f => path.join(d, f)) : []);
// 23 is what everything was tried with; Loom does not know every newer one.
const good = [...usual, process.env.JAVA_HOME].filter(d => d && exe(d) && age(d) >= 21 && age(d) <= 24).sort((a, b) => Math.abs(age(a) - 23) - Math.abs(age(b) - 23));
const found = process.env.GRADLE_JDK || good[0];
if (!found) { console.error('No Java 21 to 24 for building was found. Install one (for example "Eclipse Temurin JDK 21") or set GRADLE_JDK to its folder.'); process.exit(2); }
module.exports = found.replace(/\\/g, '/');
if (require.main === module) console.log(module.exports);
