<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaSection from './acerola-section.svelte';

	const { Story } = defineMeta({
		title: 'Layout/AcerolaSection',
		component: AcerolaSection,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Landing page section: eyebrow, title, optional lead and content. `data.id` is the anchor.'
				}
			}
		}
	});
</script>

{#snippet template()}
	<AcerolaSection
		data={{
			id: 'features',
			eyebrow: 'Princípios',
			title: 'A biblioteca é sua',
			lead: 'Seus quadrinhos e o progresso de leitura ficam nos seus aparelhos.'
		}}
	>
		<div class="rounded-tile bg-card p-5">Conteúdo da seção</div>
	</AcerolaSection>
{/snippet}

<Story name="Default" {template} />
