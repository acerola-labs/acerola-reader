import { storybookTest } from '@storybook/addon-vitest/vitest-plugin';
import { sveltekit } from '@sveltejs/kit/vite';
import { mdsvex } from 'mdsvex';
import { svelteTesting } from '@testing-library/svelte/vite';
import { playwright } from '@vitest/browser-playwright';
import path from 'path';
import { defineConfig } from 'vitest/config';
import svg from '@poppanator/sveltekit-svg';
import { links } from './links.config.ts';
import { markdown } from './mdsvex.config.ts';
import { kit } from './sveltekit.config.ts';

export default defineConfig({
	define: links,
	plugins: [
		mdsvex(markdown),
		sveltekit(kit),
		svg({
			includePaths: ['./src/lib/assets/'],
			svgoOptions: {
				multipass: true,
				plugins: ['preset-default']
			}
		}),
		// Same as vite.config.ts: the opening screen's logo keeps its groups and ids.
		svg({ includePaths: ['./src/lib/brand/'], svgoOptions: false })
	],
	optimizeDeps: {
		include: ['gsap', 'gsap/ScrollTrigger']
	},
	test: {
		projects: [
			{
				extends: true,
				plugins: [svelteTesting()],
				test: {
					name: 'unit',
					globals: true,
					environment: 'jsdom',
					include: ['src/**/*.test.ts'],
					setupFiles: ['tests/setup.ts']
				}
			},
			{
				extends: true,
				plugins: [
					storybookTest({
						configDir: path.join(import.meta.dirname, '.storybook')
					})
				],
				test: {
					name: 'storybook',
					setupFiles: ['tests/setup.browser.ts'],
					browser: {
						enabled: true,
						headless: true,
						provider: playwright({}),
						instances: [{ browser: 'chromium' }]
					}
				}
			}
		],
		coverage: {
			provider: 'v8',
			reporter: ['text', 'lcov', 'html'],
			reportsDirectory: './coverage',
			include: ['src/**/*.{ts,svelte}'],
			exclude: [
				'src/**/*.test.ts',
				'src/**/*.stories.svelte',
				'src/lib/paraglide/**',
				'src/lib/components/ui/**',
				'src/**/*.d.ts'
			],
			thresholds: {
				// Switched from a placeholder to the real measured baseline (unit + storybook
				// combined, which is what `npm run test:coverage` runs) after writing the
				// tests/stories, with some slack per metric.
				lines: 40,
				statements: 37,
				functions: 43,
				branches: 33
			}
		}
	}
});
