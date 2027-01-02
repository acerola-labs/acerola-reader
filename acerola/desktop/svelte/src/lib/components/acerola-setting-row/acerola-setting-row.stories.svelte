<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import FolderIcon from '@lucide/svelte/icons/folder';
	import AcerolaButton from '#lib/components/acerola-button/acerola-button.svelte';
	import { m } from '#lib/paraglide/messages.js';
	import AcerolaSettingRow from './acerola-setting-row.svelte';

	const { Story } = defineMeta({
		component: AcerolaSettingRow,
		title: 'Components/AcerolaSettingRow',
		tags: ['autodocs']
	});
</script>

<Story name="With icon and control" asChild>
	<AcerolaSettingRow
		data={{ title: m['pages.config.fileSystem.comicPath.title'](), description: 'C:/comics' }}
	>
		{#snippet icon()}<FolderIcon size={18} />{/snippet}
		{#snippet control()}
			<AcerolaButton ui={{ variant: 'secondary' }}>
				{m['pages.config.actions.chooseFolder']()}
			</AcerolaButton>
		{/snippet}
	</AcerolaSettingRow>
</Story>

<Story name="Success tone" asChild>
	<AcerolaSettingRow
		data={{ title: m['pages.config.fileSystem.comicPath.title']() }}
		ui={{ tone: 'success' }}
	>
		{#snippet icon()}<FolderIcon size={18} />{/snippet}
	</AcerolaSettingRow>
</Story>
