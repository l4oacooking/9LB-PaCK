# Makes the sounds of the cars out of nothing but numbers: engines, horn, tyres, bump, door. usage: sounds.py <out folder>   (needs numpy and ffmpeg)
import numpy as np, subprocess, sys, os
R = 44100; out = sys.argv[1]; os.makedirs(out, exist_ok=True); rng = np.random.default_rng(9)
def save(name, x, level=.8):
    x = x / np.abs(x).max() * level; raw = (x * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(R), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', f'{out}/{name}.ogg'], input=raw, check=True)
def band(n, shape):
    "Noise that fits into itself: made in the spectrum, so the end runs into the beginning."
    f = np.fft.rfftfreq(n, 1 / R); return np.fft.irfft(shape(f) * np.exp(2j * np.pi * rng.random(f.size)) * np.sqrt(n), n)
def ring(x, parts):
    "The pipe and the block ring after every firing (circular, so the loop has no click)."
    t = np.arange(x.size) / R; h = sum(a * np.exp(-t * d) * np.sin(2 * np.pi * f * t) for f, a, d in parts); return np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(h), x.size)
def engine(name, firing, pattern, parts, air, hiss):
    n = R * 2; x = np.zeros(n); count = round(firing * 2 / len(pattern)) * len(pattern)
    for i in range(count):
        at = i * n / count + rng.normal(0, 8); x[int(at) % n] += pattern[i % len(pattern)] * rng.uniform(.9, 1.1)
    y = ring(x, parts); y /= np.abs(y).max()
    level = ring(np.abs(x), [(1, 0, 1)]) * 0 + np.convolve(np.concatenate([x[-600:], x]), np.exp(-np.arange(600) / 160), 'full')[600:600 + n]
    breath = band(n, lambda f: np.exp(-((f - air) / (air * .7)) ** 2)); breath /= np.abs(breath).max()
    y = y + hiss * breath * (.35 + level / level.max()); save(name, np.tanh(y * 1.7))
engine('engine', 62, [1, .93, 1.02, .96], [(78, .9, 26), (156, .8, 34), (310, .45, 60), (620, .22, 110), (1150, .08, 200)], 900, .22)
engine('engine_deep', 58, [1, .62, .95, 1.08, .58, 1, .7, 1.05], [(52, 1.1, 18), (104, .9, 26), (205, .5, 48), (410, .25, 90), (880, .09, 170)], 600, .20)
n = R; t = np.arange(n) / R
horn = sum(sum(np.sin(2 * np.pi * f * k * t + k) / k ** .8 * np.exp(-((f * k - 1900) / 1900) ** 2) for k in range(1, 16)) for f in (410, 515)); save('horn', np.tanh(horn), .7)
n = R * 2; t = np.arange(n) / R; wob = 1 + .010 * np.sin(2 * np.pi * 3 * t) + .006 * np.sin(2 * np.pi * 7.5 * t); ph = 2 * np.pi * np.cumsum(930 * wob) / R; ph *= round(ph[-1] / (2 * np.pi)) * 2 * np.pi / ph[-1]
squeal = np.sin(ph) + .5 * np.sin(2 * ph + .4) + .25 * np.sin(3 * ph) + .35 * np.sin(round(1.37 * 930 * 2) * np.pi * t); rough = band(n, lambda f: np.exp(-((f - 1500) / 900) ** 2)); rough /= np.abs(rough).max(); am = band(n, lambda f: (f < 28) * 1.); am = .7 + .3 * am / np.abs(am).max()
save('tyres', (squeal * .33 + rough * 1.1) * am, .6)
n = int(R * .7); t = np.arange(n) / R; bump = 1.2 * np.sin(2 * np.pi * (70 * t - 25 * t * t)) * np.exp(-t * 14) + .7 * rng.normal(0, 1, n) * np.exp(-t * 32) + sum(.25 * np.sin(2 * np.pi * f * t + f) * np.exp(-t * d) for f, d in ((330, 16), (540, 20), (910, 26))); save('bump', np.tanh(bump))
n = int(R * .45); t = np.arange(n) / R; late = np.clip(t - .07, 0, 9); on = t > .07; door = .5 * rng.normal(0, 1, n) * np.exp(-t * 220) + on * (1.1 * np.sin(2 * np.pi * 92 * late) * np.exp(-late * 26) + .5 * rng.normal(0, 1, n) * np.exp(-late * 90) + .3 * np.sin(2 * np.pi * 410 * late) * np.exp(-late * 45)); save('door', np.tanh(door))
