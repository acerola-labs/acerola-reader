<script module lang="ts">
	import type { ReaderCachedPagePayload } from '#lib/contracts/reader/reader.payloads.ts';
	import type { Action } from 'svelte/action';
	import type { ReaderMode } from '../hooks/use-reader-zoom.svelte';

	export type ReaderPageTracker = Action<HTMLElement, number>;
	export type ReaderImageTracker = Action<HTMLImageElement, number>;

	export type ReaderPagesProps = {
		data: {
			mode: ReaderMode;
			pageCount: number;
			currentPage: number;
			openFailed: boolean;
			chapterAvailable: boolean;
		};
		services: {
			pageAt: (index: number) => ReaderCachedPagePayload | undefined;
			loadPage?: (index: number, setCurrent?: boolean) => Promise<unknown>;
			trackPage: ReaderPageTracker;
			trackPageImage?: ReaderImageTracker;
		};
		events?: {
			onRetry?: () => void;
		};
	};
</script>

<script lang="ts">
	import { fromAction } from 'svelte/attachments';
	import { m } from '#lib/paraglide/messages.js';
	import { cn } from '#lib/utils/cn.util.ts';
	import RefreshCw from '@lucide/svelte/icons/refresh-cw';
	import AlertTriangle from '@lucide/svelte/icons/alert-triangle';
	import { fade } from 'svelte/transition';
	import { PREFETCH_RADIUS } from '#lib/hooks/reader/use-reader.svelte.ts';
	import AcerolaButton from '#lib/components/acerola-button/acerola-button.svelte';

	let { data, services, events }: ReaderPagesProps = $props();

	const trackPage = $derived(services.trackPage);
	const noopImageTracker: ReaderImageTracker = () => ({ destroy() {} });
	const trackPageImage = $derived(services.trackPageImage ?? noopImageTracker);

	/**
	 * All `pageCount` sections mount at once (no virtualization), so without this
	 * radius the action would fire loadPage for the whole chapter as soon as the
	 * reader opens. The IntersectionObserver in +page.svelte already covers loading
	 * as the user scrolls — this is only the fallback for the first paint around
	 * the current page.
	 */
	function loadIfMissing(node: HTMLElement, pageIndex: number) {
		if (
			!services.pageAt(pageIndex) &&
			Math.abs(pageIndex - data.currentPage) <= PREFETCH_RADIUS
		) {
			void services.loadPage?.(pageIndex, false);
		}
		return {
			destroy() {}
		};
	}
</script>

{#if !data.chapterAvailable}
	<div
		class="flex h-full items-center justify-center text-base font-black tracking-tight text-muted-foreground"
	>
		{m['pages.reader.fallback.chapterUnavailable']()}
	</div>
{:else if data.openFailed}
	<!-- Error: destructive-soft notice with what happened and what to do. -->
	<div class="flex h-full items-center justify-center px-8">
		<div
			class="flex max-w-md flex-col items-center gap-4 rounded-card bg-destructive-soft p-6 text-center text-destructive"
		>
			<AlertTriangle size={32} />
			<div class="space-y-1.5">
				<p class="text-base font-black tracking-tight">
					{m['pages.reader.fallback.openFailed.title']()}
				</p>
				<p class="text-sm">
					{m['pages.reader.fallback.openFailed.desc']()}
				</p>
			</div>
			{#if events?.onRetry}
				<AcerolaButton
					ui={{ variant: 'contrast', class: 'gap-2' }}
					events={{ onClick: events.onRetry }}
				>
					<RefreshCw size={16} />
					{m['pages.reader.fallback.retry']()}
				</AcerolaButton>
			{/if}
		</div>
	</div>
{:else if data.pageCount === 0}
	<!-- Loading: skeleton in the shape of a page, never a loose spinner. -->
	<div class="flex h-full items-center justify-center p-6" aria-hidden="true">
		<div class="aspect-2/3 h-full max-h-[70vh] animate-pulse rounded-tile bg-surface"></div>
	</div>
{:else}
	<div
		class={cn(
			data.mode === 'horizontal' && 'flex h-full w-max',
			data.mode === 'webtoon' &&
				'mx-auto flex w-full max-w-3xl flex-col items-center gap-0 py-2',
			data.mode === 'vertical' && 'mx-auto flex h-full w-full max-w-6xl flex-col items-center'
		)}
	>
		{#each Array.from({ length: data.pageCount }) as _, pageIndex}
			{const pageItem = $derived(services.pageAt(pageIndex))}

			<section
				{@attach fromAction(trackPage, () => pageIndex)}
				class={cn(
					data.mode === 'horizontal' &&
						'flex h-full w-screen shrink-0 snap-center items-center justify-center px-5 py-6',
					data.mode === 'webtoon' && 'flex w-full items-start justify-center',
					data.mode === 'vertical' &&
						'flex h-full w-full shrink-0 snap-center items-center justify-center px-3 py-6'
				)}
				aria-label={m['pages.reader.pages.label']({ page: pageIndex + 1 })}
			>
				{#if pageItem}
					<div
						class={cn(
							data.mode === 'webtoon' && 'mx-auto flex w-full justify-center',
							data.mode !== 'webtoon' &&
								'flex h-full w-full items-center justify-center'
						)}
					>
						<img
							{@attach fromAction(trackPageImage, () => pageIndex)}
							in:fade={{ duration: 120 }}
							src={pageItem.url}
							alt={m['pages.reader.pages.imageAlt']({ page: pageIndex + 1 })}
							class={cn(
								'bg-background object-contain',
								data.mode === 'webtoon' && 'w-full',
								data.mode !== 'webtoon' &&
									'shadow-base/40 max-h-full max-w-full shadow-float'
							)}
							loading={Math.abs(pageIndex - data.currentPage) <= 2 ? 'eager' : 'lazy'}
							draggable="false"
						/>
					</div>
				{:else}
					<div
						{@attach fromAction(loadIfMissing, () => pageIndex)}
						class={cn(
							data.mode !== 'webtoon' &&
								'h-full w-full max-w-4xl animate-pulse rounded-tile bg-surface',
							data.mode === 'webtoon' &&
								'min-h-[64vh] w-full animate-pulse bg-surface'
						)}
						aria-hidden="true"
					></div>
				{/if}
			</section>
		{/each}
	</div>
{/if}
