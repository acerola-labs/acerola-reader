<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaCode from './acerola-code.svelte';

	const { Story } = defineMeta({
		title: 'Primitives/AcerolaCode',
		component: AcerolaCode,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Code panel with a copy button, for a single snippet or several tabs. The body scrolls past `ui.maxHeight`.'
				}
			}
		},
		argTypes: {
			data: { description: 'A single snippet (`code` + `label`) or `tabs`.' },
			ui: { description: 'Maximum height of the code body: `sm`, `md` (default) or `none`.' }
		}
	});
</script>

<Story name="Default" args={{ data: { label: 'terminal', code: 'npm ci\nnpm run dev' } }} />

<Story
	name="Tabs"
	args={{
		data: {
			tabs: [
				{ id: 'rust', label: 'sync.rs', code: 'fn sync() {}' },
				{ id: 'caddy', label: 'Caddyfile', code: 'reverse_proxy acerola-relay:80' }
			]
		},
		ui: { maxHeight: 'sm' }
	}}
/>
