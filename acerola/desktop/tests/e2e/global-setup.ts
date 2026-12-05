import { chromium, type FullConfig } from '@playwright/test';
import { installTauriMocks } from '../../svelte/tests/mocks/tauri-playwright';

const WARM_UP_ROUTES = ['/home', '/history', '/network', '/config', '/comic/Acerola', '/reader'];

// Vite compiles each route and optimizes its dependencies on the first request, and the reload
// it triggers when new dependencies show up drops whatever page a spec is on. Visiting every
// route once up front keeps that cold-start cost out of the specs.
export default async function globalSetup(config: FullConfig) {
	const browser = await chromium.launch();
	const page = await browser.newPage({ baseURL: config.projects[0].use.baseURL });

	// Commands that list things answer an empty list; the rest answer nothing.
	await installTauriMocks(
		page,
		{},
		{
			fallback: (command) =>
				/get_all|list|templates|chapters|categories|peers|log/.test(command) ? [] : null
		}
	);

	for (const route of WARM_UP_ROUTES) {
		await page.goto(route, { waitUntil: 'networkidle' }).catch(() => undefined);
	}

	await browser.close();
}
