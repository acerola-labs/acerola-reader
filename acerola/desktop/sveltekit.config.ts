import adapter from '@sveltejs/adapter-static';
import type { sveltekit } from '@sveltejs/kit/vite';

/**
 * SvelteKit options, passed to the sveltekit() plugin in vite.config.ts (SvelteKit 3 no longer
 * reads svelte.config.js).
 */
export const kit = {
	adapter: adapter({ fallback: 'index.html' }),
	files: {
		assets: 'svelte/static',
		routes: 'svelte/src/routes',
		appTemplate: 'svelte/src/app.html'
	}
} satisfies Parameters<typeof sveltekit>[0];
