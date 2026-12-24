import { adapter } from './scripts/adapter.ts';
import type { sveltekit } from '@sveltejs/kit/vite';
import { markdown } from './mdsvex.config.ts';

/**
 * SvelteKit options, passed to the sveltekit() plugin (SvelteKit 3 no longer reads
 * svelte.config.js). Shared by vite.config.ts, vitest.config.ts and vitest.stryker.config.ts, so
 * the site and its tests always compile the same way.
 */
export const kit = {
	extensions: ['.svelte', ...markdown.extensions],
	compilerOptions: {
		// shiki puts `tabindex="0"` on <pre> so long code blocks are
		// keyboard-scrollable — a deliberate a11y pattern that Svelte's static
		// checker can't tell apart from a genuine misuse, so it warns anyway.
		warningFilter: (warning) => warning.code !== 'a11y_no_noninteractive_tabindex'
	},
	adapter: adapter(),
	prerender: {
		// Each locale under its prefix (paraglide.config.ts). The locale toggle switches via
		// `setLocale()`, not an `<a href>`, so each locale's root is listed, plus the files the
		// crawler never finds through a link; from a root it follows the localized links.
		entries: [
			'*',
			...['pt-br', 'en'].flatMap((locale): `/${string}`[] => [
				`/${locale}`,
				`/${locale}/sitemap.xml`,
				`/${locale}/llms.txt`
			])
		]
	}
} satisfies Parameters<typeof sveltekit>[0];
