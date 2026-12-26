// Counts the unit tests of the last run: node test-count.cjs <copy folder>
const fs = require('fs'), d = require('path').join(process.argv[2] || '.', 'build/test-results/test');
let n = 0, skipped = 0, failed = 0;
for (const f of fs.readdirSync(d)) if (f.endsWith('.xml')) {
	const m = fs.readFileSync(d + '/' + f, 'utf8').match(/tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"/);
	n += +m[1]; skipped += +m[2]; failed += +m[3] + +m[4];
}
console.log(`unit tests ${n}, skipped ${skipped}, failed ${failed}`);
process.exit(failed ? 1 : 0);
