<script lang="ts">
	import { browser } from '$app/environment';
	import { goto, replaceState } from '$app/navigation';
	import { page } from '$app/state';
	import type { ReaderChapterPayload } from '#lib/contracts/reader/reader.payloads.ts';
	import { useReader } from '#lib/hooks/store/use-reader.svelte.ts';
	import { useReaderMode } from '#lib/hooks/preferences/use-reader-mode.svelte.ts';
	import { m } from '#lib/paraglide/messages.js';
	import { invoke } from '@tauri-apps/api/core';
	import { listen } from '@tauri-apps/api/event';
	import { LIBRARY_EVENTS } from '#lib/contracts/library/chapter.events.ts';
	import { LIBRARY_COMMANDS } from '#lib/contracts/library/chapter.commands.ts';
	import { SESSION_KEYS } from '#lib/constants/session-keys.ts';
	import { onMount, tick, untrack } from 'svelte';
	import { useReaderNavigation } from '#lib/hooks/store/use-reader-navigation.svelte.ts';
	import { useHistory } from '#lib/hooks/store/use-history.svelte.ts';
	import ReaderCommandPalette from './components/acerola-reader-command-palette.svelte';
	import ReaderFooter from './components/acerola-reader-footer.svelte';
	import ReaderPages from './components/acerola-reader-pages.svelte';
	import ReaderShell from './components/acerola-reader-shell.svelte';
	import ReaderToolbar from './components/acerola-reader-toolbar.svelte';
	import ReaderViewport from './components/acerola-reader-viewport.svelte';
	import {
		isReaderEditableTarget,
		type ReaderMode,
		useReaderZoom
	} from './hooks/use-reader-zoom.svelte';

	const reader = useReader();
	const zoom = useReaderZoom();
	const readerModeStore = useReaderMode();
	const history = useHistory();

	let observer: IntersectionObserver | null = null;
	let visibleRects = new Map<number, DOMRectReadOnly>();
	let pageNodes = new Map<number, HTMLElement>();
	let pageImageNodes = new Map<number, HTMLImageElement>();
	let visiblePages = $state<number[]>([]);
	let openFailed = $state(false);
	let readingMode = $state<ReaderMode>('vertical');
	let modeSwitchPage = $state<number | null>(null);
	let commandOpen = $state(false);
	let commandValue = $state('');

	const nav = useReaderNavigation();

	function updateReadingMode(mode: ReaderMode) {
		readingMode = mode;
		void readerModeStore.saveReaderMode(mode);
	}

	const chapterProgressLabel = $derived.by(() => {
		if (nav.chapterIndex === undefined || nav.totalChapters === undefined) {
			return m['pages.reader.progress.chapterUnavailable']();
		}

		return m['pages.reader.progress.chapterCount']({
			current: nav.chapterIndex + 1,
			total: nav.totalChapters
		});
	});

	const chaptersRemainingLabel = $derived.by(() => {
		if (nav.chaptersRemaining === undefined) {
			return m['pages.reader.progress.remainingUnavailable']();
		}

		return nav.chaptersRemaining === 1
			? m['pages.reader.progress.remainingOne']()
			: m['pages.reader.progress.remainingMany']({ count: nav.chaptersRemaining });
	});

	const pageProgressPercent = $derived(
		reader.pageCount > 0 ? Math.round(((reader.currentPage + 1) / reader.pageCount) * 100) : 0
	);

	const pageProgressWidth = $derived(`${pageProgressPercent}%`);
	const readerScopeLabel = $derived(nav.state.chapterScope ?? chapterProgressLabel);

	const readerSubtitle = $derived(
		reader.session
			? m['pages.reader.progress.subtitle']({
					scope: readerScopeLabel,
					current: reader.currentPage + 1,
					total: reader.pageCount
				})
			: undefined
	);

	const isPaginatedMode = $derived(readingMode !== 'webtoon');
	const pageControlsDisabled = $derived(isPaginatedMode && zoom.isZoomed);
	const canPreviousPage = $derived(Boolean(reader.session) && reader.currentPage > 0);

	const canNextPage = $derived(
		Boolean(reader.session) && reader.currentPage < reader.pageCount - 1
	);

	const modeLabel = $derived.by(() => {
		if (readingMode === 'horizontal') return m['pages.reader.modes.horizontal.full']();
		if (readingMode === 'webtoon') return m['pages.reader.modes.webtoon']();
		return m['pages.reader.modes.vertical.full']();
	});

	function leaveReader() {
		if (window.history.length > 1) {
			window.history.back();
			return;
		}

		goto('/home');
	}

	function openCommandPalette() {
		commandValue = '';
		commandOpen = true;
	}

	function handleKeydown(event: KeyboardEvent) {
		const key = event.key.toLowerCase();
		const commandKey = event.ctrlKey || event.metaKey;

		if (commandKey && key === 'k') {
			event.preventDefault();
			commandOpen ? (commandOpen = false) : openCommandPalette();
			return;
		}

		if (commandOpen && key === 'escape') {
			event.preventDefault();
			commandOpen = false;
			return;
		}

		if (isReaderEditableTarget(event.target)) return;

		if (key === 'arrowright' && canNextPage && !pageControlsDisabled) {
			event.preventDefault();
			void goToReaderPage(reader.currentPage + 1);
			return;
		}

		if (key === 'arrowleft' && canPreviousPage && !pageControlsDisabled) {
			event.preventDefault();
			void goToReaderPage(reader.currentPage - 1);
			return;
		}

		if (commandKey && (event.key === '+' || event.key === '=')) {
			event.preventDefault();
			zoom.zoomIn();
			return;
		}

		if (commandKey && event.key === '-') {
			event.preventDefault();
			zoom.zoomOut();
			return;
		}

		if (commandKey && event.key === '0') {
			event.preventDefault();
			zoom.resetZoom();
			return;
		}

		if (key === 'z') {
			event.preventDefault();
			zoom.toggleZoomMode();
		}
	}

	function visiblePageOrder() {
		const horizontal = readingMode === 'horizontal';
		const viewportCenter = horizontal ? window.innerWidth / 2 : window.innerHeight / 2;

		// The rect stored by the observer is the one from when the page last crossed the
		// threshold, which goes stale as soon as the layout moves (e.g. the zoom resets), so the
		// order is measured now.
		return Array.from(visibleRects.entries())
			.map(
				([pageIndex, rect]) =>
					[pageIndex, pageNodes.get(pageIndex)?.getBoundingClientRect() ?? rect] as const
			)
			.sort(([, leftRect], [, rightRect]) => {
				const leftCenter = horizontal
					? leftRect.left + leftRect.width / 2
					: leftRect.top + leftRect.height / 2;

				const rightCenter = horizontal
					? rightRect.left + rightRect.width / 2
					: rightRect.top + rightRect.height / 2;

				return (
					Math.abs(leftCenter - viewportCenter) - Math.abs(rightCenter - viewportCenter)
				);
			})
			.map(([pageIndex]) => pageIndex);
	}

	function scrollPageIntoView(pageIndex: number, behavior: ScrollBehavior = 'smooth') {
		const node = pageNodes.get(pageIndex);
		if (!node) return;

		node.scrollIntoView({
			behavior,
			block: readingMode === 'webtoon' ? 'start' : 'center',
			inline: readingMode === 'horizontal' ? 'center' : 'nearest'
		});
	}

	async function goToReaderPage(pageIndex: number) {
		if (!reader.session || reader.pageCount === 0) return;

		const targetPage = Math.max(0, Math.min(pageIndex, reader.pageCount - 1));
		const distance = Math.abs(reader.currentPage - targetPage);

		await reader.goToPage(targetPage);
		zoom.resetPan();

		await tick();
		// For a very large jump, don't smooth scroll, to avoid firing the observer on dozens of intermediate pages
		scrollPageIntoView(targetPage, distance > 3 ? 'auto' : 'smooth');
	}

	async function start() {
		if (!nav.chapter) {
			nav.initializing = false;
			return;
		}

		await nav.loadContext();

		try {
			await reader.open(nav.chapter, nav.state.startPage ?? 0);
			nav.state.startPage = undefined; // Reset the start page so the next openings start from 0
			await tick();

			// Small delay to make sure the DOM is ready and the IntersectionObserver picks up the initial state
			setTimeout(() => {
				scrollPageIntoView(reader.currentPage, 'auto');

				// Another tick so the observer can register the jump before showing the interface
				setTimeout(() => {
					nav.initializing = false;
				}, 50);
			}, 50);
		} catch {
			openFailed = true;
			nav.initializing = false;
		}
	}

	function retryOpen() {
		openFailed = false;
		nav.initializing = true;
		void start();
	}

	let currentChapterId = $state<string | null>(null);

	$effect(() => {
		if (nav.chapter && nav.chapter.id !== currentChapterId) {
			untrack(() => {
				currentChapterId = nav.chapter!.id;
				nav.initializing = true;
				void start();
			});
		}
	});

	let scrollTimeoutId: number;

	onMount(() => {
		void readerModeStore.loadReaderMode().then(() => {
			readingMode = readerModeStore.readerMode;
		});

		observer = new IntersectionObserver(
			(entries) => {
				let changed = false;

				for (const entry of entries) {
					const pageIndex = Number((entry.target as HTMLElement).dataset.page);
					if (!Number.isFinite(pageIndex)) continue;

					if (!entry.isIntersecting) {
						visibleRects.delete(pageIndex);
						changed = true;
						continue;
					}

					visibleRects.set(pageIndex, entry.boundingClientRect);
					changed = true;
				}

				if (changed) {
					window.clearTimeout(scrollTimeoutId);
					scrollTimeoutId = window.setTimeout(() => {
						visiblePages = visiblePageOrder();
					}, 50);
				}
			},
			{ threshold: 0.01 }
		);

		return () => observer?.disconnect();
	});

	$effect(() => {
		const mode = readingMode;
		if (!reader.session) return;

		untrack(() => {
			const targetPage = reader.currentPage;
			modeSwitchPage = targetPage;

			zoom.forceResetZoom();

			visibleRects.clear();
			visiblePages = [];

			void tick().then(() => {
				if (mode === readingMode) {
					scrollPageIntoView(targetPage, 'auto');

					window.setTimeout(() => {
						if (mode === readingMode && modeSwitchPage === targetPage) {
							modeSwitchPage = null;
						}
					}, 120);
				}
			});
		});
	});

	let zoomedSincePageSync = false;

	$effect(() => {
		if (!reader.session || visiblePages.length === 0) return;

		if (zoom.isZoomed) {
			zoomedSincePageSync = true;
			return;
		}

		// The pages seen while zoomed come from the scaled layout and say nothing about which
		// page the reader is on: applying them when the zoom resets moved the page by itself.
		// The observer reports the real ones right after the layout settles.
		if (zoomedSincePageSync) {
			zoomedSincePageSync = false;
			untrack(() => {
				visiblePages = [];
			});
			return;
		}

		if (modeSwitchPage !== null) {
			const targetPage = modeSwitchPage;

			untrack(() => {
				void reader.loadPage(targetPage, false).catch(() => undefined);
			});
			return;
		}

		const targetPage = visiblePages[0];

		untrack(() => {
			if (targetPage !== reader.currentPage) {
				void reader.goToPage(targetPage);
			}

			for (const pageIndex of visiblePages) {
				void reader.loadPage(pageIndex, false).catch(() => undefined);
			}
		});
	});

	function trackPage(node: HTMLElement, pageIndex: number) {
		node.dataset.page = pageIndex.toString();
		pageNodes.set(pageIndex, node);
		observer?.observe(node);

		return {
			destroy() {
				observer?.unobserve(node);
				visibleRects.delete(pageIndex);

				if (pageNodes.get(pageIndex) === node) {
					pageNodes.delete(pageIndex);
				}
			}
		};
	}

	function trackPageImage(node: HTMLImageElement, pageIndex: number) {
		pageImageNodes.set(pageIndex, node);

		if (pageIndex === reader.currentPage) {
			zoom.setFocusedImage(node);
		}

		return {
			destroy() {
				if (pageImageNodes.get(pageIndex) === node) {
					pageImageNodes.delete(pageIndex);
				}
			}
		};
	}

	// Keeps the "focused" image for pan/zoom always in sync with the reader's current page —
	// without this, changing pages with zoom active would keep bounding the pan by the old image.
	$effect(() => {
		const currentPage = reader.currentPage;

		untrack(() => {
			zoom.setFocusedImage(pageImageNodes.get(currentPage) ?? null);
		});
	});

	$effect(() => {
		const currentPage = reader.currentPage;
		const pageCount = reader.pageCount;
		const chapterId = nav.chapter?.id;
		const comicDirectoryId = nav.state.comicDirectoryId;

		if (!reader.session || !chapterId || !comicDirectoryId || pageCount === 0) return;

		untrack(() => {
			const isCompleted = (currentPage + 1) / pageCount >= 0.7;
			void history.updateReading(
				comicDirectoryId.toString(),
				chapterId.toString(),
				currentPage,
				isCompleted
			);
		});
	});
</script>

<svelte:window onkeydown={handleKeydown} onresize={zoom.clampPan} />

{#if nav.initializing}
	<div
		class="fixed inset-0 z-100 flex flex-col items-center justify-center bg-background transition-opacity duration-300"
	>
		<div class="flex flex-col items-center gap-4">
			<!-- Loading skeleton in the shape of a page, never a loose spinner (Acerola standard). -->
			<div
				class="aspect-2/3 h-[60vh] animate-pulse rounded-tile bg-surface"
				aria-hidden="true"
			></div>
			<p class="animate-pulse text-sm font-black text-muted-foreground" role="status">
				{m['pages.reader.fallback.loading']()}
			</p>
		</div>
	</div>
{/if}

<ReaderShell>
	{#snippet toolbar()}
		<ReaderToolbar
			data={{
				title: nav.chapter?.name ?? m['pages.reader.fallback.chapterUnavailable'](),
				subtitle: readerSubtitle,
				zoomLevel: zoom.zoomLevel,
				zoomMode: zoom.zoomMode,
				isPaginatedMode,
				pageControlsDisabled,
				canPreviousPage,
				canNextPage
			}}
			state={{ readingMode }}
			events={{
				onBack: leaveReader,
				onReadingModeChange: updateReadingMode,
				onToggleQuickZoom: zoom.toggleQuickZoom,
				onToggleZoomMode: zoom.toggleZoomMode,
				onOpenCommandPalette: openCommandPalette,
				onPreviousPage: () => goToReaderPage(reader.currentPage - 1),
				onNextPage: () => goToReaderPage(reader.currentPage + 1)
			}}
		/>
	{/snippet}

	{#snippet viewport()}
		<ReaderViewport data={{ mode: readingMode }} context={{ zoom }}>
			<ReaderPages
				data={{
					mode: readingMode,
					pageCount: reader.pageCount,
					currentPage: reader.currentPage,
					openFailed,
					chapterAvailable: Boolean(nav.chapter)
				}}
				services={{
					pageAt: reader.pageAt,
					loadPage: reader.loadPage,
					trackPage,
					trackPageImage
				}}
				events={{ onRetry: retryOpen }}
			/>
		</ReaderViewport>
	{/snippet}

	{#snippet footer()}
		<ReaderFooter
			data={{
				pageProgressPercent,
				pageProgressWidth,
				chapterProgressLabel,
				modeLabel,
				zoomStatusLabel: zoom.zoomStatusLabel,
				chaptersRemainingLabel,
				hasNextChapter: nav.hasNextChapter,
				hasPreviousChapter: nav.hasPreviousChapter
			}}
			state={{ readingMode }}
			events={{
				onReadingModeChange: updateReadingMode,
				onNextChapter: nav.goToNextChapter,
				onPreviousChapter: nav.goToPreviousChapter
			}}
		/>
	{/snippet}

	{#snippet command()}
		<ReaderCommandPalette
			data={{ zoomMode: zoom.zoomMode }}
			state={{
				open: commandOpen,
				value: commandValue,
				readingMode
			}}
			events={{
				onOpenChange: (open) => (commandOpen = open),
				onValueChange: (value) => (commandValue = value),
				onReadingModeChange: updateReadingMode,
				onToggleZoomMode: zoom.toggleZoomMode,
				onZoomIn: zoom.zoomIn,
				onZoomOut: zoom.zoomOut,
				onResetZoom: zoom.resetZoom
			}}
		/>
	{/snippet}
</ReaderShell>
