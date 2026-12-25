import { paraglideVitePlugin } from '@inlang/paraglide-js';
import tailwindcss from '@tailwindcss/vite';
import { sveltekit } from '@sveltejs/kit/vite';
import { mdsvex } from 'mdsvex';
import svg from '@poppanator/sveltekit-svg';
import { defineConfig } from 'vite';
import { paraglide } from './paraglide.config.ts';
import { links } from './links.config.ts';
import { markdown } from './mdsvex.config.ts';
import { kit } from './sveltekit.config.ts';

export default defineConfig({
	define: links,
	server: {
		host: true
	},
	optimizeDeps: {
		include: ['gsap', 'gsap/ScrollTrigger']
	},
	plugins: [
		tailwindcss(),
		mdsvex(markdown),
		sveltekit(kit),
		svg({
			includePaths: ['./src/lib/assets/'],
			svgoOptions: {
				multipass: true,
				plugins: ['preset-default']
			}
		}),
		// The opening screen draws the brand logo part by part (AcerolaSplash): a local copy of the
		// brand's .svg in src/lib/brand, without SVGO, which would drop the groups and ids it animates.
		svg({ includePaths: ['./src/lib/brand/'], svgoOptions: false }),
		paraglideVitePlugin(paraglide)
	]
});
