// Gera as artes de apresentação do Reader (capas dos READMEs e banners por plataforma) a partir do
// showcase.html e dos prints de docs/github/<idioma>/prints/{android,desktop}/.
//
//   node docs/github/source/render-showcase.mjs          os dois idiomas
//   node docs/github/source/render-showcase.mjs en       só um
//
// Arte de um grupo de prints que o idioma ainda não tem é pulada, com aviso.
//
// Sem dependência: abre o Chrome sem janela e fala com ele pelo protocolo de depuração (CDP).
// O Chrome é procurado nos lugares de sempre; CHROME=<caminho> escolhe outro.
import { spawn } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const github = join(here, '..');
const locales = process.argv[2] ? [process.argv[2]] : ['ptbr', 'en'];

/** Each layout of showcase.html → the print groups it needs and the file it replaces. */
const LAYOUTS = {
	'duo-overlap': { needs: ['android', 'desktop'], out: 'showcase/duo-overlap.png' },
	'duo-sidebyside': { needs: ['android', 'desktop'], out: 'showcase/duo-side-by-side.png' },
	'android-solo': { needs: ['android'], out: 'showcase/android-solo.png' },
	'desktop-solo': { needs: ['desktop'], out: 'showcase/desktop-solo.png' },
	'android-01-library': { needs: ['android'], out: 'banners/android/01-library.png' },
	'android-02-reader': { needs: ['android'], out: 'banners/android/02-reader.png' },
	'android-03-history': { needs: ['android'], out: 'banners/android/03-history.png' },
	'desktop-01-library': { needs: ['desktop'], out: 'banners/desktop/01-library.png' },
	'desktop-02-reader': { needs: ['desktop'], out: 'banners/desktop/02-reader.png' },
	'desktop-03-history': { needs: ['desktop'], out: 'banners/desktop/03-history.png' }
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

	for (const locale of locales) {
		for (const [layout, { needs, out }] of Object.entries(LAYOUTS)) {
			const missing = needs.filter((group) => !existsSync(join(github, locale, 'prints', group)));
			if (missing.length) {
				console.log(`${locale}/${out}: pulado, sem prints de ${missing.join(' e ')}`);
				continue;
			}
			const [width, height] = layout.startsWith('android-0') ? SIZES.android : [1920, 1080];
			await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
			const url = new URL(pathToFileURL(join(here, 'showcase.html')).href);
			url.search = new URLSearchParams({ locale, layout }).toString();
			await send('Page.navigate', { url: url.href });
			await send('Runtime.evaluate', {
				expression: `new Promise((done) => { const tick = () => document.body?.dataset.ready ? requestAnimationFrame(() => done(true)) : setTimeout(tick, 50); tick(); })`,
				awaitPromise: true
			});
			const { data } = await send('Page.captureScreenshot', { format: 'png' });
			const file = join(github, locale, out);
			mkdirSync(dirname(file), { recursive: true });
			writeFileSync(file, Buffer.from(data, 'base64'));
			console.log(`${locale}/${out}`);
		}
	}
	ws.close();
} finally {
	browser.kill();
	await sleep(300);
	rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
}
