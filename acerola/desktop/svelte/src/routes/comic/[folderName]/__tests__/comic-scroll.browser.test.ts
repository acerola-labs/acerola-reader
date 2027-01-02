import { render } from 'vitest-browser-svelte';
import { expect, it, describe, vi, beforeEach, afterEach } from 'vitest';
import ComicPage from '../+page.svelte';
import { LIBRARY_EVENTS } from '#lib/contracts/library/chapter/chapter.events.ts';
import { LIBRARY_COMMANDS } from '#lib/contracts/library/chapter/chapter.commands.ts';
import { NETWORK_COMMANDS } from '#lib/contracts/network/network.commands.ts';
import { CONTEXT_KEYS } from '#lib/constants/context-keys.ts';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';

// Functional mock of the Tauri APIs
vi.mock('@tauri-apps/api/core', () => ({
	invoke: vi.fn(),
	convertFileSrc: vi.fn((path) => `asset://${path}`)
}));

vi.mock('@tauri-apps/api/event', () => ({
	listen: vi.fn()
}));

vi.mock('@tauri-apps/plugin-store', () => ({
	load: vi.fn().mockResolvedValue({
		get: vi.fn().mockResolvedValue('cover'),
		set: vi.fn().mockResolvedValue(undefined),
		save: vi.fn().mockResolvedValue(undefined)
	})
}));

vi.mock('#lib/state/comic-context.svelte.ts', () => ({
	useComicContext: vi.fn(() => ({
		item: null,
		coverUrl: null,
		set: vi.fn(),
		clear: vi.fn()
	}))
}));

vi.mock('#lib/hooks/bookmarks/use-bookmarks.svelte.ts', () => ({
	useBookmarks: vi.fn(() => ({
		bookmarks: [],
		assignments: [],
		isLoading: false,
		loadBookmarks: vi.fn(),
		createBookmark: vi.fn(),
		deleteBookmark: vi.fn(),
		assignToComic: vi.fn(),
		removeComicBookmark: vi.fn(),
		getComicBookmark: vi.fn(),
		getBookmarkForComic: vi.fn()
	}))
}));

vi.mock('#lib/assets/placeholder/placeholder_manga.svg?component', () => ({
	default: vi.fn(() => null)
}));

class MockIntersectionObserver {
	readonly root: Element | Document | null;
	readonly rootMargin: string;
	readonly thresholds: ReadonlyArray<number>;
	readonly observedElements = new Map<number, HTMLElement>();

	constructor(
		readonly callback: IntersectionObserverCallback,
		options?: IntersectionObserverInit
	) {
		this.root = options?.root ?? null;
		this.rootMargin = options?.rootMargin ?? '';
		this.thresholds = Array.isArray(options?.threshold)
			? options.threshold
			: [options?.threshold ?? 0];
	}

	observe = vi.fn((target: Element) => {
		const pageIndex = Number((target as HTMLElement).dataset.page);

		this.observedElements.set(pageIndex, target as HTMLElement);
	});

	unobserve = vi.fn((target: Element) => {
		const pageIndex = Number((target as HTMLElement).dataset.page);

		this.observedElements.delete(pageIndex);
	});

	disconnect = vi.fn(() => {
		this.observedElements.clear();
	});

	takeRecords = vi.fn(() => []);

	emitVisiblePages(pageIndexes: number[]) {
		const entries = Array.from(this.observedElements.entries()).map(([pageIndex, target]) => {
			const isIntersecting = pageIndexes.includes(pageIndex);
			const rect = target.getBoundingClientRect();

			return {
				boundingClientRect: rect,
				intersectionRatio: isIntersecting ? 1 : 0,
				intersectionRect: rect,
				isIntersecting,
				rootBounds: null,
				target,
				time: performance.now()
			} as IntersectionObserverEntry;
		});

		this.callback(entries, this as unknown as IntersectionObserver);
	}
}

describe('ComicPage Scroll Integration', () => {
	const TOTAL_CHAPTERS = 1000;
	const RENDER_CHUNK_SIZE = 25;
	// Same slot height as ITEM_HEIGHT in acerola-comic-chapter-list.svelte (item + gap).
	const ITEM_HEIGHT = 80;

	let rustEventEmitter:
		((event: { payload: ReturnType<typeof generateChaptersPayload> }) => void) | undefined;
	let intersectionObservers: MockIntersectionObserver[] = [];

	beforeEach(() => {
		vi.clearAllMocks();
		rustEventEmitter = undefined;
		intersectionObservers = [];

		vi.stubGlobal(
			'IntersectionObserver',
			class extends MockIntersectionObserver {
				constructor(
					callback: IntersectionObserverCallback,
					options?: IntersectionObserverInit
				) {
					super(callback, options);
					intersectionObservers.push(this);
				}
			} as unknown as typeof IntersectionObserver
		);

		(listen as any).mockImplementation(
			(
				eventName: string,
				callback: (event: { payload: ReturnType<typeof generateChaptersPayload> }) => void
			) => {
				if (eventName === LIBRARY_EVENTS.comicChapters) {
					rustEventEmitter = callback;
				}
				return Promise.resolve(() => {});
			}
		);

		// `+page.svelte` fires `usePeerConnection()`/`useNetworkSync()` on mount (outside this
		// describe's scope, but they still run) — get_paired_peers/get_sync_history_log have an
		// array contract, so they need a default other than the generic `{}`, otherwise those
		// hooks' `for...of`/`.map` break trying to iterate an empty object.
		(invoke as any).mockImplementation(async (command: string) => {
			if (
				command === NETWORK_COMMANDS.getPairedPeers ||
				command === NETWORK_COMMANDS.getSyncHistoryLog
			) {
				return [];
			}
			return {};
		});
	});

	afterEach(() => {
		vi.unstubAllGlobals();
	});

	// INFO: The fetch is no longer paginated — the backend answers with all
	// TOTAL_CHAPTERS chapters in a single response (see FETCH_ALL_PAGE_SIZE in
	// use-comic-chapters.svelte.ts).
	const generateChaptersPayload = () => ({
		archive: {
			items: Array.from({ length: TOTAL_CHAPTERS }, (_, index) => ({
				id: `id-${index}`,
				name: `Chapter ${index + 1}`,
				path: `path-${index}`,
				chapterSort: `${index + 1}`,
				volumeId: null,
				volumeName: null,
				isSpecial: false,
				lastModified: 0
			})),
			volumes: [],
			pageSize: TOTAL_CHAPTERS,
			page: 0,
			total: TOTAL_CHAPTERS,
			volumeSections: []
		},
		showVolumeHeaders: false,
		hasVolumeStructure: false,
		effectiveViewMode: 'CHAPTER'
	});

	const loaderDataMock = {
		comic: {
			relations: { directoryId: '123', metadataId: null },
			filesystem: { folderName: 'test-manga' },
			metadata: {
				title: 'Production Test Manga',
				externalSync: false,
				activeSource: 'LOCAL',
				chapterCount: TOTAL_CHAPTERS
			},
			artwork: { cover: null, banner: null }
		},
		initialVolumeViewMode: 'cover' as 'cover' | 'banner'
	};

	function getLatestObserver() {
		const observer = intersectionObservers[intersectionObservers.length - 1];

		if (!observer) {
			throw new Error('IntersectionObserver was not created');
		}

		return observer;
	}

	function getChapterFetchCallCount() {
		return (invoke as any).mock.calls.filter(
			(callArgs: any[]) => callArgs[0] === LIBRARY_COMMANDS.getComicChapters
		).length;
	}

	function getChapterTitles(container: HTMLElement) {
		return Array.from(container.querySelectorAll('[data-slot="item-title"]')).map((element) =>
			element.textContent?.trim()
		);
	}

	async function waitForChapterFetch() {
		await vi.waitFor(() => {
			expect(getChapterFetchCallCount()).toBeGreaterThan(0);
		});
	}

	async function waitForTrackedPage(pageIndex: number) {
		await vi.waitFor(() => {
			expect(getLatestObserver().observedElements.has(pageIndex)).toBe(true);
		});
	}

	async function waitForChapterTitle(container: HTMLElement, title: string) {
		await vi.waitFor(() => {
			expect(getChapterTitles(container)).toContain(title);
		});
	}

	async function waitForChapterTitleGone(container: HTMLElement, title: string) {
		await vi.waitFor(() => {
			expect(getChapterTitles(container)).not.toContain(title);
		});
	}

	// `p2pSync` now comes from the context shared with `+layout.svelte` (see
	// `CONTEXT_KEYS.networkSync`), not from a page-owned instance — without providing that
	// context here, `getContext(...)` returns `undefined` and the first access to `p2pSync.log`
	// (inside the page's `$effect`) blows up. It must go under `props` (not loose at the root
	// level) because, as soon as `context` shows up in the options object,
	// `vitest-browser-svelte` stops treating the whole object as props and requires this shape.
	async function renderLoadedComicPage() {
		const view = await render(ComicPage, {
			props: { data: loaderDataMock },
			context: new Map([
				[
					CONTEXT_KEYS.networkSync,
					{
						log: [],
						isSyncing: () => false,
						lastSyncedAt: () => undefined,
						activeSession: () => undefined,
						activeProgressMessage: () => undefined,
						syncHistory: vi.fn(),
						syncFiles: vi.fn(),
						syncComic: vi.fn(),
						syncAll: vi.fn(),
						startListening: vi.fn(),
						stopListening: vi.fn()
					}
				]
			])
		});

		await vi.waitFor(() => expect(rustEventEmitter).toBeDefined());
		await waitForChapterFetch();
		rustEventEmitter!({ payload: generateChaptersPayload() });
		await waitForTrackedPage(0);
		getLatestObserver().emitVisiblePages([0]);
		await waitForChapterTitle(view.container, 'Chapter 1');

		return view;
	}

	it('fetches all chapters in a single call regardless of scroll depth', async () => {
		const { container } = await renderLoadedComicPage();

		expect(getChapterFetchCallCount()).toBe(1);

		for (let pageIndex = 1; pageIndex <= 6; pageIndex++) {
			await waitForTrackedPage(pageIndex);
			getLatestObserver().emitVisiblePages([pageIndex]);
			await waitForChapterTitle(container, `Chapter ${pageIndex * RENDER_CHUNK_SIZE + 1}`);
		}

		// No extra fetch call — everything had already arrived in the first response.
		expect(getChapterFetchCallCount()).toBe(1);
	});

	it('unmounts the block leaving viewport and remounts when returning without refetching', async () => {
		const { container } = await renderLoadedComicPage();

		await waitForTrackedPage(1);
		getLatestObserver().emitVisiblePages([1]);
		await waitForChapterTitle(container, `Chapter ${RENDER_CHUNK_SIZE + 1}`);

		// Page 0 left the render window (only page 1 is visible now).
		await waitForChapterTitleGone(container, 'Chapter 1');

		const firstPageBlock = container.querySelector('[data-page="0"]') as HTMLElement | null;
		expect(firstPageBlock).not.toBeNull();
		expect(firstPageBlock?.style.height).toBe(`${RENDER_CHUNK_SIZE * ITEM_HEIGHT}px`);
		expect(firstPageBlock?.querySelector('[data-slot="item-title"]')).toBeNull();

		// Back to page 0 — the data is already cached, so it reappears without a new fetch.
		getLatestObserver().emitVisiblePages([0]);
		await waitForChapterTitle(container, 'Chapter 1');

		expect(getChapterFetchCallCount()).toBe(1);
	});

	it('renders chapter titles using clean name coming from Rust', async () => {
		const { container } = await renderLoadedComicPage();

		await vi.waitFor(
			() => {
				expect(getChapterTitles(container)).toContain('Chapter 1');
			},
			{ timeout: 3000 }
		);
	});
});
