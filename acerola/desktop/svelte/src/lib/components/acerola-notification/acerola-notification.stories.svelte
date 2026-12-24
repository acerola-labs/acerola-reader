<script lang="ts" module>
	import { fromAction } from 'svelte/attachments';
	import { defineMeta } from '@storybook/sveltekit';
	import AcerolaNotification, { notificationStore } from './acerola-notification.svelte';

	const { Story } = defineMeta({
		title: 'Composites/AcerolaNotification',
		component: AcerolaNotification,
		tags: ['autodocs']
	});

	// Template actions (e.g. {@const}) can't mutate $state — mutating here,
	// in a `use:` action, runs after mount, like an effect.
	function seedNotifications(_node: HTMLElement) {
		notificationStore.notify.success('Scan concluído!');
		notificationStore.notify.error('Falha ao sincronizar', {
			description: 'Pasta não encontrada'
		});
		notificationStore.notify.warning('Arquivos ignorados', {
			description: '3 arquivos com extensão inválida'
		});
		notificationStore.notify.info('Sincronização disponível');
	}

	function seedActionNotification(_node: HTMLElement) {
		notificationStore.notify.success('Scan concluído!', {
			description: '42 quadrinhos encontrados',
			duration: 0,
			action: { label: 'Ver biblioteca', onClick: () => console.log('navigate') }
		});
	}
</script>

<Story name="Empty" asChild>
	<AcerolaNotification />
</Story>

<Story name="With Notifications" asChild>
	{#snippet children()}
		<div {@attach fromAction(seedNotifications)} class="hidden"></div>
		<AcerolaNotification />
	{/snippet}
</Story>

<Story name="With Action" asChild>
	{#snippet children()}
		<div {@attach fromAction(seedActionNotification)} class="hidden"></div>
		<AcerolaNotification />
	{/snippet}
</Story>
