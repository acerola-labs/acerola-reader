<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import { m } from '#lib/paraglide/messages.js';
	import AcerolaSettingsHeader from './acerola-settings-header.svelte';

	const { Story } = defineMeta({
		component: AcerolaSettingsHeader,
		title: 'Components/AcerolaSettingsHeader',
		tags: ['autodocs']
	});
</script>

<Story name="Root screen" asChild>
	<AcerolaSettingsHeader
		data={{
			eyebrow: m['pages.config.eyebrow'](),
			title: m['pages.config.title'](),
			lead: m['pages.config.desc']()
		}}
	/>
</Story>

<Story name="With back button" asChild>
	<AcerolaSettingsHeader
		data={{ title: m['pages.config.templates.nav.title']() }}
		events={{ onBack: () => {} }}
		ui={{ backLabel: m['error.actions.back']() }}
	/>
</Story>
