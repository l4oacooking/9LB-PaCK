// Asks Modrinth for the newest version of a mod for this Minecraft version. usage: node tools/pack/look.cjs <project> [<project>...]
(async () => {
	for (const p of process.argv.slice(2)) {
		const r = await fetch(`https://api.modrinth.com/v2/project/${p}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%221.21.11%22%5D`, { headers: { 'User-Agent': 'modpack-builder' }, signal: AbortSignal.timeout(20000) });
		if (!r.ok) { console.log(p + ': ' + r.status); continue; }
		for (const v of (await r.json()).slice(0, 3)) { const f = v.files.find(f => f.primary) || v.files[0]; console.log([p, v.version_number, v.version_type, v.date_published.slice(0, 10), f.filename, f.size, 'needs ' + (v.dependencies.filter(d => d.dependency_type == 'required').map(d => d.project_id).join(',') || 'nothing')].join(' | ')); }
	}
})();
