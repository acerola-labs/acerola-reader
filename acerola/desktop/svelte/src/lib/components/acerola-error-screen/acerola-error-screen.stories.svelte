<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaErrorScreen from './acerola-error-screen.svelte';

	const { Story } = defineMeta({
		component: AcerolaErrorScreen,
		title: 'Components/AcerolaErrorScreen',
		tags: ['autodocs']
	});

	const mascot = '/brand/acerola-mascot.svg';
	const events = { onRetry: () => {}, onBack: () => {} };
</script>

<Story name="Not found" asChild>
	<AcerolaErrorScreen
		data={{ status: 404, kind: 'notFound', mascot, homeHref: '/home' }}
		{events}
	/>
</Story>

<Story name="Server error" asChild>
	<AcerolaErrorScreen
		data={{ status: 500, kind: 'server', mascot, homeHref: '/home' }}
		{events}
	/>
</Story>

<Story name="Offline" asChild>
	<AcerolaErrorScreen
		data={{ status: 500, kind: 'offline', mascot, homeHref: '/home' }}
		{events}
	/>
</Story>
