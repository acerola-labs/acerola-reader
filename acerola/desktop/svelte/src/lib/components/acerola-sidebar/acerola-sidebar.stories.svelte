<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaSidebar from './acerola-sidebar.svelte';
	import HouseIcon from '@lucide/svelte/icons/house';
	import HistoryIcon from '@lucide/svelte/icons/history';
	import NetworkIcon from '@lucide/svelte/icons/network';
	import SettingsIcon from '@lucide/svelte/icons/settings';
	import AcerolaLogo from '#lib/assets/icons/acerola-logo-foreground.svg?component';

	const items = [
		{ href: '/home', label: 'Home', icon: HouseIcon },
		{ href: '/history', label: 'History', icon: HistoryIcon },
		{ href: '/network', label: 'Network', icon: NetworkIcon },
		{ href: '/config', label: 'Settings', icon: SettingsIcon }
	];

	const { Story } = defineMeta({
		component: AcerolaSidebar,
		title: 'Layout/AcerolaSidebar',
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'App navigation sidebar, with menu items and an optional slot for the brand.'
				}
			}
		}
	});
</script>

<Story name="Default" asChild>
	{#snippet children()}
		<div class="flex h-96 bg-surface">
			<AcerolaSidebar data={{ items }} />
		</div>
	{/snippet}
</Story>

<Story name="With Brand" asChild>
	{#snippet children()}
		<div class="flex h-96 bg-surface">
			<AcerolaSidebar data={{ items }}>
				{#snippet brand()}
					<AcerolaLogo class="h-full w-full" />
				{/snippet}
			</AcerolaSidebar>
		</div>
	{/snippet}
</Story>
