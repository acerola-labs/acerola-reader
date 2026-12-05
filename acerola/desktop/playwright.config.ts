import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
	testDir: './tests/e2e',
	globalSetup: './tests/e2e/global-setup.ts',
	timeout: 10_000,
	workers: 1,
	// NOTE: `globalSetup` warms the dev server up (Vite's on-demand compilation), so no spec
	// pays for a cold start; a retry on CI is reported as "flaky", never silent.
	retries: process.env.CI ? 2 : 0,
	expect: {
		timeout: 5_000
	},
	use: {
		baseURL: 'http://127.0.0.1:1420',
		trace: 'retain-on-failure'
	},
	webServer: {
		command: 'npm run dev',
		url: 'http://127.0.0.1:1420',
		reuseExistingServer: !process.env.CI,
		timeout: 120_000
	},
	projects: [
		{
			name: 'chromium',
			use: { ...devices['Desktop Chrome'] }
		}
	]
});
