import { anchors } from '@mdsvex/plugin-anchors';
import { external_links } from '@mdsvex/plugin-external-links';
import type { MdsvexOptions } from 'mdsvex';
import { createHighlighter } from 'shiki';

// The highlighter runs synchronously inside mdsvex, so every language the docs use is loaded here.
const languages = ['bash', 'js', 'ts', 'svelte', 'kotlin', 'rust', 'toml', 'json', 'yaml', 'css'];
const shiki = await createHighlighter({
	themes: ['github-light', 'github-dark'],
	langs: languages
});

const escapeHtml = (text: string) =>
	text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

/**
 * Shiki with both themes as CSS variables: `--shiki-light`/`--shiki-dark` on each token, which
 * src/theme/layout.css switches with the `.dark` class. The <pre> takes `tabindex="0"` so a long
 * block scrolls with the keyboard, and `data-language` for the bar of doc-layout.svelte.
 */
function highlightCode(code: string, lang: string) {
	return shiki.codeToHtml(code, {
		lang: shiki.getLoadedLanguages().includes(lang) ? lang : 'text',
		themes: { light: 'github-light', dark: 'github-dark' },
		defaultColor: false,
		transformers: [
			{
				pre(node) {
					node.properties['data-language'] = lang || 'plaintext';
					delete node.properties.style;
				}
			}
		]
	});
}

/** Markdown tables get the same scrolling box as Table.Root, so a wide one never breaks the page. */
const tableContainer: NonNullable<MdsvexOptions['plugins']>[number] = {
	name: 'table-container',
	parse: {
		table: {
			parse(node) {
				node.wrap_from('html', {
					tag: 'div',
					attributes: { class: 'table-container', 'data-slot': 'table-container' }
				}).close();
			}
		}
	}
};

/** The markdown of the docs (src/content/docs/<locale>/*.md), as Svelte components. */
export const markdown = {
	extensions: ['.md'],
	templates: { default: new URL('./src/lib/mdsvex/doc-layout.svelte', import.meta.url) },
	smart_punctuation: true,
	heading_ids: true,
	plugins: [
		anchors({ attrs: { class: 'heading-anchor' } }),
		// A link out of the docs opens in a new tab, so the reader never loses their place.
		external_links({ target: '_blank' }),
		tableContainer
	],
	highlight: (code, { lang, inline }) => {
		if (inline) return null;
		// Mermaid renders client-side (doc-layout.svelte), from the text of this element.
		if (lang === 'mermaid') return `<div class="mermaid not-prose">${escapeHtml(code)}</div>`;
		// The box of the brand code panel (src/theme/layout.css); doc-layout.svelte adds its bar.
		return `<div data-code-box>${highlightCode(code, lang)}</div>`;
	}
} satisfies MdsvexOptions;
