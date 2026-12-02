<script module lang="ts">
	import { defineMeta } from '@storybook/addon-svelte-csf';
	import AcerolaNetworkRelaySettingsCard from './acerola-network-relay-settings-card.svelte';

	const { Story } = defineMeta({
		component: AcerolaNetworkRelaySettingsCard,
		title: 'Pages/Network/AcerolaNetworkRelaySettingsCard',
		tags: ['autodocs'],
		parameters: {
			docs: {
				description: {
					component:
						'Composable relay configuration, always the user''s own: a list of custom relays or Iroh Services (own account, authenticated by ticket). Acerola ships no relay.'
				}
			}
		}
	});

	const noopAsync = async () => {};
	const events = {
		onToggleIrohPublicNetwork: noopAsync,
		onAddCustomRelayUrl: noopAsync,
		onRemoveCustomRelayUrl: noopAsync,
		onSetIrohServicesTicket: noopAsync,
		onClearIrohServicesTicket: noopAsync,
		onRestart: noopAsync
	};
</script>

<Story name="Default (mDNS Only, No Relay Yet)" asChild>
	{#snippet children()}
		<div class="max-w-md bg-surface p-8">
			<AcerolaNetworkRelaySettingsCard
				data={{
					useIrohPublicNetwork: false,
					customRelayUrls: [],
					hasIrohServicesTicket: false
				}}
				{events}
			/>
		</div>
	{/snippet}
</Story>

<Story name="Custom Relays" asChild>
	{#snippet children()}
		<div class="max-w-md bg-surface p-8">
			<AcerolaNetworkRelaySettingsCard
				data={{
					useIrohPublicNetwork: false,
					customRelayUrls: ['https://relay.example.com', 'https://relay-b.example.com'],
					hasIrohServicesTicket: false
				}}
				{events}
			/>
		</div>
	{/snippet}
</Story>

<Story name="Iroh Services (Exclusive, Ticket Configured)" asChild>
	{#snippet children()}
		<div class="max-w-md bg-surface p-8">
			<AcerolaNetworkRelaySettingsCard
				data={{
					useIrohPublicNetwork: true,
					customRelayUrls: [],
					hasIrohServicesTicket: true
				}}
				{events}
			/>
		</div>
	{/snippet}
</Story>

