<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import { BRAND_MASCOT_URL } from '#lib/constants/site.ts';
	import AcerolaErrorScreen from './acerola-error-screen.svelte';

	const { Story } = defineMeta({
		title: 'Feedback/AcerolaErrorScreen',
		component: AcerolaErrorScreen,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'The one screen for every error. The kind picks the text and whether the main action goes home or tries again; the raw error message is never shown.'
				}
			}
		},
		argTypes: {
			data: { description: 'Status, kind, mascot image and home address.' },
			events: { description: '`onRetry` and `onBack`.', control: false },
			ui: { description: '`page` fills the window; `heading` sets the title level.' }
		}
	});

	const base = { mascot: BRAND_MASCOT_URL, homeHref: '/' };
</script>

<Story
	name="NotFound"
	args={{ data: { ...base, status: 404, kind: 'notFound' }, ui: { heading: 'h2' } }}
/>

<Story
	name="ServerError"
	args={{ data: { ...base, status: 500, kind: 'server' }, ui: { heading: 'h2' } }}
/>

<Story
	name="Offline"
	args={{ data: { ...base, status: 0, kind: 'offline' }, ui: { heading: 'h2' } }}
/>
