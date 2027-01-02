// Tests scripts/adapter.ts from here: the unit project only includes src/**/*.test.ts.
import type { Builder } from '@sveltejs/kit';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { adapter } from '../scripts/adapter';

const mocks = vi.hoisted(() => ({
	adapt: vi.fn(),
	createIndex: vi.fn(),
	close: vi.fn()
}));

vi.mock('@sveltejs/adapter-node', () => ({
	default: () => ({ name: 'adapter-node', adapt: mocks.adapt })
}));
vi.mock('pagefind', () => ({ createIndex: mocks.createIndex, close: mocks.close }));

const minor = vi.fn();
const builder = {
	config: { outDir: '.svelte-kit' },
	getClientDirectory: () => '.svelte-kit/output/client',
	log: { minor }
} as unknown as Builder;

const addDirectory = vi.fn();
const writeFiles = vi.fn();

describe('adapter with the Pagefind index', () => {
	beforeEach(() => {
		mocks.adapt.mockReset();
		mocks.close.mockReset();
		minor.mockReset();
		addDirectory.mockReset().mockResolvedValue({ errors: [], page_count: 12 });
		writeFiles.mockReset().mockResolvedValue({ errors: [] });
		mocks.createIndex
			.mockReset()
			.mockResolvedValue({ index: { addDirectory, writeFiles }, errors: [] });
	});

	it('keeps being adapter-node', () => {
		expect(adapter().name).toBe('adapter-node');
	});

	it('writes the index of the localized pages with the client files, before adapting', async () => {
		await adapter().adapt(builder);

		expect(addDirectory).toHaveBeenCalledWith({
			path: '.svelte-kit/output/prerendered/pages',
			glob: '{pt-br.html,en.html,pt-br/**/*.html,en/**/*.html}'
		});
		expect(writeFiles).toHaveBeenCalledWith({
			outputPath: '.svelte-kit/output/client/pagefind'
		});
		expect(mocks.adapt).toHaveBeenCalledExactlyOnceWith(builder);
		expect(writeFiles.mock.invocationCallOrder[0]).toBeLessThan(
			mocks.adapt.mock.invocationCallOrder[0]
		);
		expect(mocks.close).toHaveBeenCalled();
		expect(minor).toHaveBeenCalledWith('Pagefind: 12 pages indexed');
	});

	it.each([
		[
			'the index cannot be created',
			() => mocks.createIndex.mockResolvedValue({ errors: ['no binary'] }),
			'Pagefind: no binary'
		],
		[
			'a page cannot be indexed',
			() => addDirectory.mockResolvedValue({ errors: ['bad html'], page_count: 1 }),
			'Pagefind: bad html'
		],
		[
			'the index cannot be written',
			() => writeFiles.mockResolvedValue({ errors: ['disk full'] }),
			'Pagefind: disk full'
		],
		[
			'there is no page to index',
			() => addDirectory.mockResolvedValue({ errors: [], page_count: 0 }),
			'Pagefind: no page to index'
		]
	])('fails the build when %s', async (_case, arrange, message) => {
		arrange();

		await expect(adapter().adapt(builder)).rejects.toThrow(message);
		expect(mocks.adapt).not.toHaveBeenCalled();
	});
});
