<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaCallout, { type AcerolaCalloutType } from './acerola-callout.svelte';

	const { Story } = defineMeta({
		title: 'Feedback/AcerolaCallout',
		component: AcerolaCallout,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Notice inside the documentation, toned by its type. Only `danger` is announced as an alert.'
				}
			}
		}
	});

	const types: AcerolaCalloutType[] = ['note', 'tip', 'caution', 'danger'];
</script>

{#snippet template()}
	<div class="max-w-xl p-6">
		{#each types as type (type)}
			<AcerolaCallout {type}>
				<p>O Acerola usa um relay só para os aparelhos se encontrarem.</p>
			</AcerolaCallout>
		{/each}
	</div>
{/snippet}

<Story name="AllTypes" {template} />
