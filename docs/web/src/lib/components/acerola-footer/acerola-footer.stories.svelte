<script lang="ts" module>
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaFooter from './acerola-footer.svelte';

	const { Story } = defineMeta({
		title: 'Navigation/AcerolaFooter',
		component: AcerolaFooter,
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Footer shared by every Acerola site: the brand, the license, the support email and the portfolio of who made it.'
				}
			}
		}
	});
</script>

<Story name="Default" args={{}} />
