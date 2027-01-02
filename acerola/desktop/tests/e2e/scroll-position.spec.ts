import { expect, test } from '@playwright/test';
import { HISTORY_COMMANDS } from '../../svelte/src/lib/contracts/history/history.commands';
import { STORE_FILE, STORE_KEYS } from '../../svelte/src/lib/constants/store-plugin';
import { installTauriMocks } from '../../svelte/tests/mocks/tauri-playwright';

test.describe('scroll position between screens', () => {
	test.beforeEach(async ({ page }) => {
		await installTauriMocks(
			page,
			{ [HISTORY_COMMANDS.getAll]: [] },
			{ storeSeed: { [STORE_FILE]: { [STORE_KEYS.onboardingCompleted]: true } } }
		);
	});

	test('empty history fits the window, with nothing to scroll', async ({ page }) => {
		await page.goto('/history');
		await expect(page.getByRole('heading', { name: 'Histórico' })).toBeVisible();

		const overflow = await page
			.locator('main')
			.evaluate((node) => node.scrollHeight - node.clientHeight);
		expect(overflow).toBe(0);
	});

	test('a new screen starts at the top after scrolling the previous one', async ({ page }) => {
		await page.goto('/config');
		await expect(page.getByRole('heading', { level: 1 })).toBeVisible();

		const main = page.locator('main');
		await main.evaluate((node) => node.scrollTo(0, 300));
		expect(await main.evaluate((node) => node.scrollTop)).toBeGreaterThan(0);

		await page.locator('a[href="/network"]').click();
		await expect(page).toHaveURL(/\/network$/);
		await expect.poll(() => main.evaluate((node) => node.scrollTop)).toBe(0);
	});
});
