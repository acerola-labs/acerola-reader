import { sveltekit } from '@sveltejs/kit/vite';
import { mdsvex } from 'mdsvex';
import { svelteTesting } from '@testing-library/svelte/vite';
import svg from '@poppanator/sveltekit-svg';
import { defineConfig } from 'vitest/config';
import { links } from './links.config.ts';
import { markdown } from './mdsvex.config.ts';
import { kit } from './sveltekit.config.ts';

// Lean config used only by Stryker (stryker.conf.json) — mutation testing only makes sense
// for the `unit` project (pure logic in .ts/.svelte.ts). The `storybook` project in the main
// vitest.config.ts uses a real browser via Playwright, which would only make each mutant
// slower to run without adding meaningful mutation signal.
export default defineConfig({
	define: links,
	plugins: [
		mdsvex(markdown),
		sveltekit(kit),
		svelteTesting(),
		// The .svg?component imports, as in vite.config.ts: icons optimized, the splash logo as it is.
		svg({
			includePaths: ['./src/lib/assets/'],
			svgoOptions: { multipass: true, plugins: ['preset-default'] }
		}),
		svg({ includePaths: ['./src/lib/brand/'], svgoOptions: false })
	],
	test: {
		globals: true,
		environment: 'jsdom',
		include: ['src/**/*.test.ts'],
		setupFiles: ['tests/setup.ts']
	}
});
