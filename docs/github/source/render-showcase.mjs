// Gera as artes de apresentação do Reader (capas dos READMEs, banners por plataforma e as imagens
// do vídeo de brag) a partir do showcase.html e dos prints de docs/github/ptbr/{android,desktop}/prints/.
//
//   node docs/github/source/render-showcase.mjs
//
// Sem dependência: abre o Chrome sem janela e fala com ele pelo protocolo de depuração (CDP).
// O Chrome é procurado nos lugares de sempre; CHROME=<caminho> escolhe outro.
import { spawn } from 'node:child_process';
import { copyFileSync, existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const github = join(here, '..');
const brag = (locale) => join(github, locale, 'brag/composition/assets/images');

/** Each layout of showcase.html → its size and every file it replaces. */
const OUTPUTS = {
	'duo-overlap': [
		'ptbr/acerola-duo-overlap.png',
		...['ptbr', 'en'].map((l) => join(brag(l), 'acerola-duo-overlap.png'))
	],
	'duo-sidebyside': ['ptbr/acerola-duo-sidebyside.png'],
	'android-solo': [
		'ptbr/android/banner/acerola-android-solo.png',
		...['ptbr', 'en'].map((l) => join(brag(l), 'acerola-android-solo.png'))
	],
	'desktop-solo': [
		'ptbr/desktop/banner/acerola-desktop-solo.png',
		...['ptbr', 'en'].map((l) => join(brag(l), 'acerola-desktop-solo.png'))
	],
	'android-01-home': ['ptbr/android/banner/01-home.png'],
	'android-02-reader': ['ptbr/android/banner/02-reader.png'],
	'android-03-history': ['ptbr/android/banner/03-customization.png'],
	'desktop-01-home': ['ptbr/desktop/banner/01-home.png'],
	'desktop-02-reader': ['ptbr/desktop/banner/02-reader.png'],
	'desktop-03-history': ['ptbr/desktop/banner/03-history.png']
};
const SIZES = { android: [1080, 1920] };

const chrome = [
	process.env.CHROME,
	'C:/Program Files/Google/Chrome/Application/chrome.exe',
	'/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
	'/usr/bin/google-chrome',
	'/usr/bin/chromium'
].find((path) => path && existsSync(path));
if (!chrome) throw new Error('Chrome not found: set CHROME=<path>');

const profile = mkdtempSync(join(tmpdir(), 'showcase-'));
const browser = spawn(chrome, [
	'--headless=new',
	'--remote-debugging-port=0',
	`--user-data-dir=${profile}`,
	'--allow-file-access-from-files',
	'about:blank'
]);

try {
	let port;
	for (let i = 0; i < 100 && !port; i++) {
		await sleep(100);
		const file = join(profile, 'DevToolsActivePort');
		if (existsSync(file)) port = readFileSync(file, 'utf8').split('\n')[0];
	}
	const targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
	const ws = new WebSocket(targets.find((t) => t.type === 'page').webSocketDebuggerUrl);
	await new Promise((resolve) => ws.addEventListener('open', resolve, { once: true }));

	let id = 0;
	const send = (method, params = {}) =>
		new Promise((resolve, reject) => {
			const n = ++id;
			const onMessage = ({ data }) => {
				const msg = JSON.parse(data);
				if (msg.id !== n) return;
				ws.removeEventListener('message', onMessage);
				if (msg.error) reject(new Error(msg.error.message));
				else resolve(msg.result);
			};
			ws.addEventListener('message', onMessage);
			ws.send(JSON.stringify({ id: n, method, params }));
		});

	for (const [layout, outs] of Object.entries(OUTPUTS)) {
		const [width, height] = layout.startsWith('android-0') ? SIZES.android : [1920, 1080];
		await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
		const url = new URL(pathToFileURL(join(here, 'showcase.html')).href);
		url.search = new URLSearchParams({ layout }).toString();
		await send('Page.navigate', { url: url.href });
		await send('Runtime.evaluate', {
			expression: `new Promise((done) => { const tick = () => document.body?.dataset.ready ? requestAnimationFrame(() => done(true)) : setTimeout(tick, 50); tick(); })`,
			awaitPromise: true
		});
		const { data } = await send('Page.captureScreenshot', { format: 'png' });
		const [first, ...rest] = outs.map((out) => (out.startsWith('ptbr/') ? join(github, out) : out));
		writeFileSync(first, Buffer.from(data, 'base64'));
		for (const copy of rest) copyFileSync(first, copy);
		console.log(`${layout} → ${outs.length} arquivo(s)`);
	}
	ws.close();
} finally {
	browser.kill();
	await sleep(300);
	rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
}
