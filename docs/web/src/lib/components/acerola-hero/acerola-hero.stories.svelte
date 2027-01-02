<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import { BRAND_MASCOT_URL } from '#lib/constants/site.ts';
	import AcerolaHero from './acerola-hero.svelte';

	const { Story } = defineMeta({
		title: 'Marketing/AcerolaHero',
		component: AcerolaHero,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Brand moment of the landing page: Titan One lettering, stamp, mascot, tapes, stickers and the scroll cue. Motion stops with `prefers-reduced-motion`.'
				}
			}
		}
	});
</script>

{#snippet template()}
	<AcerolaHero
		data={{
			mascot: BRAND_MASCOT_URL,
			word: 'Acerola',
			tape: [
				['Sem nuvem', 'Sem conta', 'Código aberto'],
				['Sincronização P2P direta', 'A biblioteca é sua']
			],
			next: 'features',
			scroll: 'Role para explorar'
		}}
		ui={{
			stickers: [
				{ text: 'P2P', tone: 'info' },
				{ text: 'Sem nuvem', tone: 'success' },
				{ text: 'MPL-2.0', tone: 'warning' }
			]
		}}
	>
		<p class="m-0 text-2xl font-black tracking-tight">Leia seus quadrinhos em qualquer lugar</p>
	</AcerolaHero>
{/snippet}

<Story name="Default" {template} />
