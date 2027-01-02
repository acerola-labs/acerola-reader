import { beforeEach, describe, expect, it, vi } from 'vitest';
import { STORE_FILE, STORE_KEYS } from '#lib/constants/store-plugin.ts';
import { LIBRARY_COMMANDS } from '#lib/contracts/library/chapter/chapter.commands.ts';
import { load, prerender } from '../+page';

const { mockInvoke, mockLoadStore, mockGet } = vi.hoisted(() => ({
	mockInvoke: vi.fn(),
	mockLoadStore: vi.fn(),
	mockGet: vi.fn()
}));

vi.mock('@tauri-apps/api/core', () => ({ invoke: mockInvoke }));
vi.mock('@tauri-apps/plugin-store', () => ({ load: mockLoadStore }));

const run = () => load({ params: { folderName: 'Acerola' } } as Parameters<typeof load>[0]);

describe('comic/[folderName] +page load', () => {
	beforeEach(() => {
		vi.resetAllMocks();
		mockLoadStore.mockResolvedValue({ get: mockGet });
	});

	it('is never prerendered', () => {
		expect(prerender).toBe(false);
	});

	it('returns the comic of the folder and the saved volume view mode', async () => {
		const comic = { filesystem: { folderName: 'Acerola' } };
		mockInvoke.mockResolvedValue(comic);
		mockGet.mockResolvedValue('banner');

		await expect(run()).resolves.toEqual({ comic, initialVolumeViewMode: 'banner' });
		expect(mockInvoke).toHaveBeenCalledWith(LIBRARY_COMMANDS.getComicByFolderName, {
			folderName: 'Acerola'
		});
		expect(mockLoadStore).toHaveBeenCalledWith(STORE_FILE);
		expect(mockGet).toHaveBeenCalledWith(STORE_KEYS.volumeViewMode);
	});

	it('returns a null comic when the folder is unknown', async () => {
		mockInvoke.mockResolvedValue(null);

		await expect(run()).resolves.toEqual({ comic: null, initialVolumeViewMode: undefined });
	});
});
