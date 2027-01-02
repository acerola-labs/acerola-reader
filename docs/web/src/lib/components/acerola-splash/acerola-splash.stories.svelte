<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaSplash from './acerola-splash.svelte';

	const { Story } = defineMeta({
		title: 'Feedback/AcerolaSplash',
		component: AcerolaSplash,
		tags: ['autodocs'],
		parameters: {
			// It covers the whole window: in the docs page each story gets its own frame.
			docs: {
				story: { inline: false, iframeHeight: 480 },
				description: {
					component:
						'Opening screen: the brand logo is drawn once and the screen fades to the content. Never shown with `prefers-reduced-motion` or without JavaScript.'
				}
			}
		},
		argTypes: {
			ui: { description: '`label`: what screen readers hear while it plays.' }
		}
	});
</script>

<Story name="Default" args={{ ui: { label: 'Carregando' } }} />
