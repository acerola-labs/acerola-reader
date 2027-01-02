<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaSettingRow from '#lib/components/acerola-setting-row/acerola-setting-row.svelte';
	import { m } from '#lib/paraglide/messages.js';
	import AcerolaSettingSection from './acerola-setting-section.svelte';

	const { Story } = defineMeta({
		component: AcerolaSettingSection,
		title: 'Components/AcerolaSettingSection',
		tags: ['autodocs']
	});
</script>

<Story name="Default" asChild>
	<AcerolaSettingSection
		data={{
			id: 'files',
			title: m['pages.config.fileSystem.title'](),
			lead: m['pages.config.categories.files.desc']()
		}}
	>
		<AcerolaSettingRow data={{ title: m['pages.config.fileSystem.comicPath.title']() }} />
		<AcerolaSettingRow data={{ title: m['pages.config.fileSystem.comicInfo.title']() }} />
	</AcerolaSettingSection>
</Story>
