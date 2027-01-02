<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import FolderIcon from '@lucide/svelte/icons/folder';
	import AcerolaAccordionCard from './acerola-accordion-card.svelte';

	const { Story } = defineMeta({
		component: AcerolaAccordionCard,
		title: 'Components/AcerolaAccordionCard',
		tags: ['autodocs']
	});
</script>

<script lang="ts">
	let expanded = $state(false);
</script>

<Story name="Collapsible" asChild>
	<AcerolaAccordionCard
		data={{ title: 'Relay', description: 'Custom servers' }}
		state={{ expanded }}
		events={{ onToggle: () => (expanded = !expanded) }}
	>
		{#snippet icon()}<FolderIcon size={18} />{/snippet}
		<p class="text-sm text-muted-foreground">Section body</p>
	</AcerolaAccordionCard>
</Story>

<Story name="Always open" asChild>
	<AcerolaAccordionCard
		data={{ title: 'Relay' }}
		state={{ expanded: false }}
		events={{ onToggle: () => {} }}
		ui={{ collapsible: false }}
	>
		<p class="text-sm text-muted-foreground">Section body</p>
	</AcerolaAccordionCard>
</Story>
