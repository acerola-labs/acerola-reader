<script lang="ts">
	import { fromAction } from 'svelte/attachments';
	import { onMount } from 'svelte';
	import { goto } from '$app/navigation';
	import { toast } from 'svelte-sonner';
	import { fly, fade } from 'svelte/transition';

	import AcerolaAccordionCard from '#lib/components/acerola-accordion-card/acerola-accordion-card.svelte';
	import AcerolaAlertDialog from '#lib/components/acerola-alert-dialog/acerola-alert-dialog.svelte';
	import AcerolaButton from '#lib/components/acerola-button/acerola-button.svelte';
	import AcerolaButtonIcon from '#lib/components/acerola-button/acerola-button-icon.svelte';
	import AcerolaCard from '#lib/components/acerola-card/acerola-card.svelte';
	import AcerolaInput from '#lib/components/acerola-input/acerola-input.svelte';
	import AcerolaSettingsHeader from '#lib/components/acerola-settings-header/acerola-settings-header.svelte';
	import AcerolaToggleGroup from '#lib/components/acerola-toggle-group/acerola-toggle-group.svelte';
	import * as ToggleGroup from '#lib/components/ui/toggle-group/index.ts';
	import { extractErrorMessage } from '#lib/utils/error.util.ts';
	import { autoAnimateList } from '#lib/utils/auto-animate.util.ts';
	import { m } from '#lib/paraglide/messages.js';

	import { useArchiveTemplates } from '#lib/hooks/archive/use-archive-templates.svelte.ts';
	import type {
		ArchiveTemplate,
		ArchiveTemplateSortType
	} from '#lib/contracts/archive/archive-template.payloads.ts';

	import Trash2Icon from '@lucide/svelte/icons/trash-2';
	import PlusIcon from '@lucide/svelte/icons/plus';
	import LockIcon from '@lucide/svelte/icons/lock';
	import CircleHelpIcon from '@lucide/svelte/icons/circle-help';

	const templateStore = useArchiveTemplates();

	// Macros and examples are technical syntax, not language text — they stay fixed here
	// instead of in the i18n messages, so they don't collide with paraglide interpolation.
	const CHAPTER_EXAMPLE = 'Ch. {chapter}{decimal}.*.{extension}';
	const VOLUME_EXAMPLE = 'Vol. {volume}{decimal}';
	// {extension} is never typed by the user: it is always the last token of a chapter
	// template, so the form appends it automatically on creation.
	const CHAPTER_BODY_PLACEHOLDER = 'Ch. {chapter}{decimal}.*.';

	let newLabel = $state('');
	let newPattern = $state('');
	let newSortType = $state<ArchiveTemplateSortType>('Chapter');
	let isCreating = $state(false);

	let templateToDelete = $state<ArchiveTemplate | null>(null);
	let helpExpanded = $state(false);

	const chapterTemplates = $derived(
		templateStore.templates.filter((template) => template.sort_type === 'Chapter')
	);
	const volumeTemplates = $derived(
		templateStore.templates.filter((template) => template.sort_type === 'Volume')
	);

	onMount(() => {
		templateStore.loadTemplates().catch((err: unknown) => {
			toast.error(
				m['pages.config.templates.toast.loadError']({ msg: extractErrorMessage(err) })
			);
		});
	});

	function selectSortType(value: ArchiveTemplateSortType) {
		newSortType = value;
		// Switching type clears the pattern: a chapter macro inside a volume template (or vice
		// versa) isn't blocked by the parser and produces a wrong extraction.
		newPattern = '';
	}

	function insertMacro(token: string) {
		newPattern += token;
	}

	async function handleCreate() {
		if (!newLabel.trim() || !newPattern.trim() || isCreating) return;

		isCreating = true;
		try {
			const fullPattern = newSortType === 'Chapter' ? `${newPattern}{extension}` : newPattern;
			const created = await templateStore.createTemplate(newLabel, fullPattern, newSortType);
			toast.success(
				m['pages.config.templates.toast.createSuccess']({ label: created.label })
			);
			newLabel = '';
			newPattern = '';
		} catch (err: unknown) {
			toast.error(
				m['pages.config.templates.toast.createError']({ msg: extractErrorMessage(err) })
			);
		} finally {
			isCreating = false;
		}
	}

	async function handleDelete() {
		if (!templateToDelete) return;

		try {
			await templateStore.deleteTemplate(templateToDelete.id);
			toast.success(m['pages.config.templates.toast.deleteSuccess']());
		} catch (err: unknown) {
			toast.error(
				m['pages.config.templates.toast.deleteError']({ msg: extractErrorMessage(err) })
			);
		} finally {
			templateToDelete = null;
		}
	}
</script>

<div
	in:fly={{ x: 16, duration: 180 }}
	out:fade={{ duration: 100 }}
	class="mx-auto w-full max-w-5xl space-y-10 p-8"
>
	<AcerolaSettingsHeader
		data={{
			eyebrow: m['pages.config.title'](),
			title: m['pages.config.templates.title'](),
			lead: m['pages.config.templates.desc']()
		}}
		events={{ onBack: () => goto('/config') }}
		ui={{ backLabel: m['pages.config.templates.back']() }}
	/>

	<!-- Reference: how to build a template -->
	<AcerolaAccordionCard
		data={{
			title: m['pages.config.templates.help.title'](),
			description: m['pages.config.templates.help.desc']()
		}}
		state={{ expanded: helpExpanded }}
		events={{ onToggle: () => (helpExpanded = !helpExpanded) }}
	>
		{#snippet icon()}
			<CircleHelpIcon class="text-primary" size={24} />
		{/snippet}

		{#snippet children()}
			<div class="grid gap-3 sm:grid-cols-2">
				<div class="rounded-tile bg-surface p-3">
					<code class="text-sm font-bold text-primary">{'{chapter}'}</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.macroChapterDesc']()}
					</p>
				</div>
				<div class="rounded-tile bg-surface p-3">
					<code class="text-sm font-bold text-primary">{'{volume}'}</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.macroVolumeDesc']()}
					</p>
				</div>
				<div class="rounded-tile bg-surface p-3">
					<code class="text-sm font-bold text-primary">{'{decimal}'}</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.macroDecimalDesc']()}
					</p>
				</div>
				<div class="rounded-tile bg-surface p-3">
					<code class="text-sm font-bold text-primary">{'{extension}'}</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.macroExtensionDesc']()}
					</p>
				</div>
				<div class="rounded-tile bg-surface p-3 sm:col-span-2">
					<code class="text-sm font-bold text-primary">*</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.wildcardDesc']()}
					</p>
				</div>
			</div>

			<div class="mt-5 grid gap-3 sm:grid-cols-2">
				<div class="rounded-tile bg-primary-soft p-3">
					<p class="text-xs font-semibold text-foreground">
						{m['pages.config.templates.help.exampleChapterLabel']()}
					</p>
					<code class="mt-1 block truncate text-xs text-muted-foreground">
						{CHAPTER_EXAMPLE}
					</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.exampleChapterMatch']()}
					</p>
				</div>
				<div class="rounded-tile bg-primary-soft p-3">
					<p class="text-xs font-semibold text-foreground">
						{m['pages.config.templates.help.exampleVolumeLabel']()}
					</p>
					<code class="mt-1 block truncate text-xs text-muted-foreground">
						{VOLUME_EXAMPLE}
					</code>
					<p class="mt-1 text-xs text-muted-foreground">
						{m['pages.config.templates.help.exampleVolumeMatch']()}
					</p>
				</div>
			</div>
		{/snippet}
	</AcerolaAccordionCard>

	<!-- Create a new template -->
	<AcerolaCard data={{ title: m['pages.config.templates.form.title']() }}>
		<div class="space-y-4">
			<div class="space-y-1">
				<span class="text-xs font-semibold">
					{m['pages.config.templates.form.sortType']()}
				</span>
				<AcerolaToggleGroup
					state={{ value: newSortType }}
					events={{
						onValueChange: (value) =>
							selectSortType((value as ArchiveTemplateSortType) ?? 'Chapter')
					}}
					ui={{ variant: 'outline' }}
				>
					<ToggleGroup.Item value="Chapter" class="px-4">
						{m['pages.config.templates.form.sortTypeChapter']()}
					</ToggleGroup.Item>
					<ToggleGroup.Item value="Volume" class="px-4">
						{m['pages.config.templates.form.sortTypeVolume']()}
					</ToggleGroup.Item>
				</AcerolaToggleGroup>
			</div>

			<div class="grid gap-4 sm:grid-cols-2">
				<div class="space-y-1">
					<label for="templateLabel" class="text-xs font-semibold">
						{m['pages.config.templates.form.label']()}
					</label>
					<AcerolaInput
						state={{ value: newLabel }}
						events={{ onValueChange: (value) => (newLabel = value) }}
						ui={{
							id: 'templateLabel',
							placeholder: m['pages.config.templates.form.labelPlaceholder'](),
							class: 'w-full bg-background'
						}}
					/>
				</div>

				<div class="space-y-1">
					<label for="templatePattern" class="text-xs font-semibold">
						{m['pages.config.templates.form.pattern']()}
					</label>

					<div class="relative">
						<AcerolaInput
							state={{ value: newPattern }}
							events={{ onValueChange: (value) => (newPattern = value) }}
							ui={{
								id: 'templatePattern',
								placeholder:
									newSortType === 'Chapter'
										? CHAPTER_BODY_PLACEHOLDER
										: VOLUME_EXAMPLE,
								class:
									newSortType === 'Chapter'
										? 'w-full bg-background font-mono pr-24'
										: 'w-full bg-background font-mono'
							}}
						/>
						{#if newSortType === 'Chapter'}
							<span
								class="pointer-events-none absolute inset-y-0 right-3 flex items-center font-mono text-xs font-semibold text-primary"
							>
								{'{extension}'}
							</span>
						{/if}
					</div>

					<div class="flex flex-wrap items-center gap-1.5 pt-0.5">
						{#if newSortType === 'Chapter'}
							<AcerolaButton
								events={{ onClick: () => insertMacro('{chapter}') }}
								ui={{
									variant: 'outline',
									size: 'xs',
									class: 'rounded-full font-mono'
								}}
							>
								+ {'{chapter}'}
							</AcerolaButton>
							<AcerolaButton
								events={{ onClick: () => insertMacro('{decimal}') }}
								ui={{
									variant: 'outline',
									size: 'xs',
									class: 'rounded-full font-mono'
								}}
							>
								+ {'{decimal}'}
							</AcerolaButton>
						{:else}
							<AcerolaButton
								events={{ onClick: () => insertMacro('{volume}') }}
								ui={{
									variant: 'outline',
									size: 'xs',
									class: 'rounded-full font-mono'
								}}
							>
								+ {'{volume}'}
							</AcerolaButton>
							<AcerolaButton
								events={{ onClick: () => insertMacro('{decimal}') }}
								ui={{
									variant: 'outline',
									size: 'xs',
									class: 'rounded-full font-mono'
								}}
							>
								+ {'{decimal}'}
							</AcerolaButton>
						{/if}
					</div>

					{#if newSortType === 'Chapter'}
						<p class="text-xs text-muted-foreground/80">
							{m['pages.config.templates.form.extensionAutoHint']()}
						</p>
					{/if}
				</div>
			</div>

			<div class="flex justify-end">
				<AcerolaButton
					events={{ onClick: handleCreate }}
					ui={{
						disabled: !newLabel.trim() || !newPattern.trim() || isCreating,
						class: 'h-10 gap-2 px-6'
					}}
				>
					<PlusIcon size={16} />
					{isCreating
						? m['pages.config.templates.form.creating']()
						: m['pages.config.templates.form.create']()}
				</AcerolaButton>
			</div>
		</div>
	</AcerolaCard>

	<!-- Listing -->
	<section class="grid gap-8 sm:grid-cols-2">
		{#each [{ title: m['pages.config.templates.list.chapterTitle'](), items: chapterTemplates, empty: m['pages.config.templates.list.emptyChapter']() }, { title: m['pages.config.templates.list.volumeTitle'](), items: volumeTemplates, empty: m['pages.config.templates.list.emptyVolume']() }] as group (group.title)}
			<div class="space-y-3">
				<h2 class="text-lg font-black tracking-tight text-foreground">
					{group.title}
				</h2>

				{#if group.items.length === 0}
					<div
						class="rounded-tile bg-surface p-6 text-center text-sm text-muted-foreground"
					>
						{group.empty}
					</div>
				{:else}
					<div class="space-y-2" {@attach fromAction(autoAnimateList, () => undefined)}>
						{#each group.items as template (template.id)}
							<div
								class="flex items-center justify-between gap-3 rounded-tile bg-surface p-3 transition-[filter] duration-200 ease-brand hover:brightness-110"
							>
								<div class="min-w-0">
									<div class="flex items-center gap-2">
										<span class="truncate font-black tracking-tight">
											{template.label}
										</span>
										{#if template.is_default}
											<span
												title={m[
													'pages.config.templates.list.defaultHint'
												]()}
												class="flex shrink-0 items-center gap-1 rounded-full bg-primary-soft px-2 py-0.5 text-[10px] font-bold text-primary"
											>
												<LockIcon size={10} />
												{m['pages.config.templates.list.defaultBadge']()}
											</span>
										{/if}
									</div>
									<code class="block truncate text-xs text-muted-foreground">
										{template.pattern}
									</code>
								</div>

								{#if !template.is_default}
									<AcerolaButtonIcon
										events={{ onClick: () => (templateToDelete = template) }}
										ui={{
											variant: 'ghost',
											tone: 'destructive',
											class: 'size-8 shrink-0'
										}}
									>
										<Trash2Icon size={16} />
									</AcerolaButtonIcon>
								{/if}
							</div>
						{/each}
					</div>
				{/if}
			</div>
		{/each}
	</section>
</div>

<!-- Delete Confirmation Alert Dialog -->
<AcerolaAlertDialog
	state={{ open: templateToDelete !== null }}
	data={{
		title: m['pages.config.templates.deleteConfirm.title'](),
		description: templateToDelete
			? m['pages.config.templates.deleteConfirm.desc']({ label: templateToDelete.label })
			: '',
		cancelText: m['pages.config.templates.deleteConfirm.cancel'](),
		actionText: m['pages.config.templates.deleteConfirm.action']()
	}}
	events={{
		onAction: handleDelete,
		onCancel: () => (templateToDelete = null)
	}}
	ui={{ variant: 'destructive' }}
/>
