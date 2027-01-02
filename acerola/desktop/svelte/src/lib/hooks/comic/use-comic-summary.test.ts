import { render } from '@testing-library/svelte';
import { tick } from 'svelte';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { debug } from '@tauri-apps/plugin-log';
import { toast } from 'svelte-sonner';
import { notificationStore } from '#lib/components/acerola-notification/acerola-notification.svelte';
import { HOME_COMMANDS } from '#lib/contracts/home/home.commands.ts';
import { HOME_EVENTS } from '#lib/contracts/home/home.events.ts';
import { METADATA_COMMANDS } from '#lib/contracts/metadata/metadata.commands.ts';
import type { ComicSummaryPayload } from '#lib/contracts/home/home.payloads.ts';
import HookHarness from '../../../../tests/harness/hooks/rune-wrapper.svelte';
import { useComicSummary, _resetComicSummaryState } from './use-comic-summary.svelte';

const flushPromises = () => new Promise((resolve) => setTimeout(resolve, 0));

vi.mock('@tauri-apps/api/core', () => ({
	invoke: vi.fn()
}));

vi.mock('@tauri-apps/api/event', () => ({
	listen: vi.fn()
}));

vi.mock('@tauri-apps/plugin-log', () => ({
	debug: vi.fn(),
	error: vi.fn()
}));

vi.mock('svelte-sonner', () => ({
	toast: {
		error: vi.fn()
	}
}));

const invokeMock = vi.mocked(invoke);
const listenMock = vi.mocked(listen);

async function renderHook() {
	let hook: ReturnType<typeof useComicSummary> | undefined;

	render(HookHarness, {
		props: {
			create: useComicSummary,
			onReady: (value) => {
				hook = value as ReturnType<typeof useComicSummary>;
			}
		}
	});

	await tick();
	await Promise.resolve();

	return hook!;
}

function setupListeners() {
	const callbacks = new Map<string, (event: { payload: unknown }) => void>();
	const unlisteners = new Map<string, ReturnType<typeof vi.fn>>();

	listenMock.mockImplementation((event, callback) => {
		callbacks.set(String(event), callback as (event: { payload: unknown }) => void);
		const unlisten = vi.fn();
		unlisteners.set(String(event), unlisten);
		return Promise.resolve(unlisten);
	});

	return { callbacks, unlisteners };
}

function summaryPayload(): ComicSummaryPayload {
	return {
		total: 1,
		fetchedAt: '2026-06-07T12:00:00.000Z',
		comics: [
			{
				relations: { directoryId: 'dir-1', metadataId: null },
				filesystem: { folderName: 'Acerola' },
				metadata: {
					title: 'Acerola',
					externalSync: false,
					activeSource: null,
					chapterCount: 3
				},
				artwork: { cover: null, banner: null }
			}
		]
	};
}

describe('useComicSummary', () => {
	beforeEach(() => {
		vi.clearAllMocks();
		notificationStore.clearAll();
		_resetComicSummaryState();
		invokeMock.mockResolvedValue(undefined);
	});

	it('displays loading until data event is received', async () => {
		const { callbacks, unlisteners } = setupListeners();
		const hook = await renderHook();

		const fetchPromise = hook.fetch();
		await flushPromises();

		expect(hook.loading).toBe(true);
		expect(invokeMock).toHaveBeenCalledWith(HOME_COMMANDS.getComicSummarySorted, {
			search: undefined,
			sortBy: 'title',
			sortOrder: 'asc',
			showHidden: false,
			metadataSource: null
		});

		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await fetchPromise;

		expect(hook.loading).toBe(false);
		expect(hook.comics?.total).toBe(1);
		expect(debug).toHaveBeenCalled();
		expect(unlisteners.get(HOME_EVENTS.homeData)).toHaveBeenCalledOnce();
		expect(unlisteners.get(HOME_EVENTS.homeError)).toHaveBeenCalledOnce();
	});

	it('ignores new fetch while loading is active', async () => {
		const { callbacks } = setupListeners();
		const hook = await renderHook();

		const fetchPromise1 = hook.fetch();
		await flushPromises();

		invokeMock.mockClear();
		const fetchPromise2 = hook.fetch();

		expect(invokeMock).not.toHaveBeenCalled();

		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await fetchPromise1;

		await flushPromises();
		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await fetchPromise2;
	});

	it('displays error when error event is received', async () => {
		const { callbacks } = setupListeners();
		const hook = await renderHook();

		const fetchPromise = hook.fetch();
		await flushPromises();

		callbacks.get(HOME_EVENTS.homeError)?.({
			payload: { errorType: 'Unknown', message: 'falha ao carregar' }
		});
		await fetchPromise;

		expect(hook.loading).toBe(false);
		expect(hook.comics).toBeUndefined();
		expect(toast.error).toHaveBeenCalledWith('falha ao carregar');
		expect(notificationStore.notifications[0]?.message).toBe('Erro ao carregar biblioteca');
	});
});

describe('useComicSummary filters and batch actions', () => {
	beforeEach(() => {
		vi.clearAllMocks();
		notificationStore.clearAll();
		_resetComicSummaryState();
		invokeMock.mockResolvedValue(undefined);
	});

	/** Loads a two-comic library, then leaves `invoke` answering `count` to the action. */
	async function loadedHook(count: number) {
		const { callbacks } = setupListeners();
		const hook = await renderHook();
		const pending = hook.fetch();
		await flushPromises();
		const payload = summaryPayload();
		const second = { ...payload.comics[0], relations: { directoryId: 'dir-2' } };
		callbacks.get(HOME_EVENTS.homeData)?.({
			payload: { ...payload, total: 2, comics: [payload.comics[0], second] }
		});
		await pending;

		invokeMock.mockClear();
		invokeMock.mockImplementation((command) =>
			Promise.resolve(command === HOME_COMMANDS.getComicSummarySorted ? undefined : count)
		);
		return { hook, callbacks };
	}

	const ids = (hook: ReturnType<typeof useComicSummary>) =>
		hook.comics?.comics.map((comic) => comic.relations.directoryId);

	it('flags a failed fetch and clears the flag when data arrives', async () => {
		const { callbacks } = setupListeners();
		const hook = await renderHook();

		const failing = hook.fetch();
		await flushPromises();
		callbacks.get(HOME_EVENTS.homeError)?.({ payload: { errorType: 'X', message: 'boom' } });
		await failing;
		expect(hook.failed).toBe(true);

		const retry = hook.fetch();
		await flushPromises();
		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await retry;
		expect(hook.failed).toBe(false);
	});

	it('sends the chosen sorting and filters to the backend', async () => {
		const { callbacks } = setupListeners();
		const hook = await renderHook();
		expect(hook.hasActiveFilters()).toBe(false);

		hook.setSorting('chapterCount', 'desc');
		hook.setFilters(false, 'anilist' as never);
		expect(hook.hasActiveFilters()).toBe(true);

		const pending = hook.fetch('acer');
		await flushPromises();
		expect(invokeMock).toHaveBeenCalledWith(HOME_COMMANDS.getComicSummarySorted, {
			search: 'acer',
			sortBy: 'chapterCount',
			sortOrder: 'desc',
			showHidden: false,
			metadataSource: 'anilist'
		});
		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await pending;
	});

	it('drops hidden comics from the list without refetching', async () => {
		const { hook } = await loadedHook(1);

		await expect(hook.updateVisibility(['dir-1'], true)).resolves.toBe(1);

		expect(invokeMock).toHaveBeenCalledExactlyOnceWith(HOME_COMMANDS.updateComicsVisibility, {
			ids: ['dir-1'],
			hidden: true
		});
		expect(ids(hook)).toEqual(['dir-2']);
		expect(hook.comics?.total).toBe(1);
	});

	it('refetches after unhiding', async () => {
		const { hook, callbacks } = await loadedHook(1);

		const pending = hook.updateVisibility(['dir-1'], false);
		await flushPromises();
		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });
		await pending;

		expect(invokeMock).toHaveBeenCalledWith(
			HOME_COMMANDS.getComicSummarySorted,
			expect.anything()
		);
	});

	it('deletes comics, sending the ids as strings', async () => {
		const { hook } = await loadedHook(1);

		await expect(hook.deleteComics(['dir-2'])).resolves.toBe(1);

		expect(invokeMock).toHaveBeenCalledWith(HOME_COMMANDS.deleteComics, { ids: ['dir-2'] });
		expect(ids(hook)).toEqual(['dir-1']);
	});

	it('clears metadata and refetches the library', async () => {
		const { hook, callbacks } = await loadedHook(2);

		const pending = hook.clearMetadata(['dir-1', 'dir-2']);
		await flushPromises();
		callbacks.get(HOME_EVENTS.homeData)?.({ payload: summaryPayload() });

		await expect(pending).resolves.toBe(2);
		expect(invokeMock).toHaveBeenCalledWith(METADATA_COMMANDS.clearComicsMetadataBatch, {
			comicIds: ['dir-1', 'dir-2']
		});
	});

	it.each([
		[
			'updateVisibility',
			(hook: ReturnType<typeof useComicSummary>) => hook.updateVisibility([1], true)
		],
		['deleteComics', (hook: ReturnType<typeof useComicSummary>) => hook.deleteComics([1])],
		['clearMetadata', (hook: ReturnType<typeof useComicSummary>) => hook.clearMetadata([1])]
	])('rethrows when %s fails', async (_name, action) => {
		setupListeners();
		const hook = await renderHook();
		invokeMock.mockRejectedValue(new Error('db locked'));

		await expect(action(hook)).rejects.toThrow('db locked');
	});
});
