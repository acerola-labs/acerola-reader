import { expect, test } from '@playwright/test';

test.describe('sitemap', () => {
	test('sitemap.xml is a plain urlset with the pages of both locales', async ({ page }) => {
		const response = await page.request.get('/sitemap.xml');
		expect(response.status()).toBe(200);
		expect(response.headers()['content-type']).toContain('xml');

		const body = await response.text();
		const counts = await page.evaluate((xml) => {
			const doc = new DOMParser().parseFromString(xml, 'application/xml');
			if (doc.querySelector('parsererror')) throw new Error('sitemap.xml is not valid XML');
			const locs = [...doc.querySelectorAll('url > loc')].map((loc) => loc.textContent ?? '');
			return {
				index: doc.querySelectorAll('sitemap').length,
				ptBr: locs.filter((loc) => loc.includes('/pt-br/') || loc.endsWith('/pt-br'))
					.length,
				en: locs.filter((loc) => loc.includes('/en/') || loc.endsWith('/en')).length
			};
		}, body);

		expect(counts.index).toBe(0);
		expect(counts.ptBr).toBeGreaterThan(0);
		expect(counts.en).toBe(counts.ptBr);
	});

	for (const locale of ['pt-br', 'en']) {
		test(`/${locale}/sitemap.xml is a valid, non-empty sitemap`, async ({ page }) => {
			const response = await page.request.get(`/${locale}/sitemap.xml`);
			expect(response.status()).toBe(200);

			const body = await response.text();
			const urlCount = await page.evaluate((xml) => {
				const doc = new DOMParser().parseFromString(xml, 'application/xml');
				if (doc.querySelector('parsererror')) throw new Error('sitemap is not valid XML');
				return doc.querySelectorAll('url').length;
			}, body);

			expect(urlCount).toBeGreaterThan(0);
		});
	}
});
