// Makes the posters of the mod from real photos (tools/dev/shoot.cjs) and one PDF of all of them.
// usage: node tools/posters/make.cjs <out folder> [id...]     --pdf also makes the PDF
// The game's own small pictures and writing are taken from the Minecraft on this PC (.check/posters/mc) and are not part of the project.
const fs = require('fs'), path = require('path'), cp = require('child_process'), { pathToFileURL } = require('url');
const args = process.argv.slice(2), i = args.indexOf('--pdf'), pdf = i >= 0 && args.splice(i, 1).length > 0, [out, ...only] = args;
if (!out) { console.error('usage: node tools/posters/make.cjs <out folder> [id...] [--pdf]'); process.exit(2); }
const root = path.join(__dirname, '../..'), work = path.join(root, '.check/posters'), mc = path.join(work, 'mc/assets/minecraft/textures'), ours = path.join(root, 'src/main/resources/assets/season/textures'), edge = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const url = f => { if (!fs.existsSync(f)) throw Error('no such file ' + f); return pathToFileURL(f).href; };
const pic = s => { const m = /^(mc|our):(.+)$/.exec(s); return m ? url(path.join(m[1] === 'mc' ? mc : ours, m[2] + '.png')) : /[\\/]shots[\\/]|^[A-Z]:/.test(s) ? url(s) : url(['/best/', '/shots/'].map(d => path.join(root, '.check/show', s.replace('/', d) + '.png')).find(f => fs.existsSync(f)) || s); };
const all = require('./posters.cjs');
const run = (page, extra) => cp.spawnSync(edge, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--allow-file-access-from-files', '--force-device-scale-factor=1', '--user-data-dir=' + path.join(work, 'edge'), '--no-first-run', '--virtual-time-budget=20000', ...extra, pathToFileURL(page).href], { encoding: 'utf8', timeout: 90000 });
fs.mkdirSync(out, { recursive: true }); fs.mkdirSync(work, { recursive: true });
const name = (p, n) => String(n + 1).padStart(2, '0') + ' ' + p.name;
all.forEach((p, n) => {
	if (only.length && !only.includes(p.id)) return;
	const s = JSON.parse(JSON.stringify(p));
	s.font = url(path.join(mc, 'font/ascii.png')); s.hero.src = pic(s.hero.src);
	for (const c of s.pics || []) { const src = c.src; c.src = pic(src); if (c.menu === true) { c.menu = JSON.parse(fs.readFileSync(require('url').fileURLToPath(c.src).replace(/\.png$/, '.json'), 'utf8')); } }
	if (s.facts) for (const f of s.facts.list) f[0] = pic(f[0]);
	for (const c of s.sprites || []) c.src = pic(c.src);
	if (s.title && s.title.icon) s.title.icon = pic(s.title.icon);
	if (s.foot === undefined) s.foot = (n + 1) + '/' + all.length;
	const page = path.join(work, p.id + '.html'), png = path.join(work, p.id + '.png'), jpg = path.join(out, name(p, n) + '.jpg');
	fs.writeFileSync(page, `<!doctype html><meta charset="utf-8"><style>*{margin:0}body{background:#000;width:1920px;height:1080px;overflow:hidden}</style><canvas id="c" width="1920" height="1080" style="display:block"></canvas><script>const SPEC=${JSON.stringify(s)};${fs.readFileSync(path.join(__dirname, 'draw.js'), 'utf8')}</script>`);
	fs.rmSync(png, { force: true });
	const r = run(page, ['--window-size=1920,1080', '--screenshot=' + png]);
	if (!fs.existsSync(png)) { console.error(p.id + ': no picture\n' + r.stderr); process.exitCode = 1; return; }
	cp.execFileSync('ffmpeg', ['-loglevel', 'error', '-y', '-i', png, '-pix_fmt', 'yuvj444p', '-q:v', '2', jpg]);
	console.log(jpg, Math.round(fs.statSync(jpg).size / 1024) + ' KB');
});
if (pdf) {
	const page = path.join(work, 'all.html'), to = path.join(out, '9LB PaCK.pdf'), small = path.join(work, 'pdf');
	// Discord takes files up to 10 MB, so the pages get as good as they can be below that.
	fs.mkdirSync(small, { recursive: true });
	for (let q = 3, sum = Infinity; sum > 9.2 * 2 ** 20 && q < 12; q++) { sum = 0; for (const p of all) { const to = path.join(small, p.id + '.jpg'); cp.execFileSync('ffmpeg', ['-loglevel', 'error', '-y', '-i', path.join(work, p.id + '.png'), '-pix_fmt', 'yuvj444p', '-q:v', String(q), to]); sum += fs.statSync(to).size; } }
	fs.writeFileSync(page, `<!doctype html><meta charset="utf-8"><title>9LB PaCK by L4oa</title><style>@page{size:1920px 1080px;margin:0}*{margin:0}img{display:block;width:1920px;height:1080px;page-break-after:always}img:last-child{page-break-after:auto}</style>` + all.map((p, n) => `<img src="${url(path.join(small, p.id + '.jpg'))}">`).join(''));
	fs.rmSync(to, { force: true });
	run(page, ['--no-pdf-header-footer', '--print-to-pdf=' + path.resolve(to)]);
	console.log(to, Math.round(fs.statSync(to).size / 1024) + ' KB');
}
