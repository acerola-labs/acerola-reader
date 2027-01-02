import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { inflateRawSync } from 'node:zlib';
import { HISTORY_COMMANDS } from '../../svelte/src/lib/contracts/history/history.commands';
import type { ReadingHistoryPayload } from '../../svelte/src/lib/contracts/history/history.payloads';
import { HOME_COMMANDS } from '../../svelte/src/lib/contracts/home/home.commands';
import { HOME_EVENTS } from '../../svelte/src/lib/contracts/home/home.events';
import { LIBRARY_COMMANDS } from '../../svelte/src/lib/contracts/library/chapter/chapter.commands';
import { LIBRARY_EVENTS } from '../../svelte/src/lib/contracts/library/chapter/chapter.events';
import type { ChapterFilePayload } from '../../svelte/src/lib/contracts/library/chapter/chapter.payloads';
import { DIRECTORY_SCAN_COMMANDS } from '../../svelte/src/lib/contracts/library/library.commands';
import { LIBRARY_EVENTS as SCAN_EVENTS } from '../../svelte/src/lib/contracts/library/library.events';
import { READER_COMMANDS } from '../../svelte/src/lib/contracts/reader/reader.commands';
import { STORE_FILE, STORE_KEYS } from '../../svelte/src/lib/constants/store-plugin';
import {
	e2eComic,
	e2eComicChapters,
	e2eComicSummary
} from '../../svelte/tests/mocks/acerola-e2e-data';
import { installTauriMocks, mockedTauriResponse } from '../../svelte/tests/mocks/tauri-playwright';

// README prints of the desktop app: the real UI, in the language of `PRINTS_LOCALE`, with a small
// fixture library behind a mocked Tauri IPC (no real library or app data is read).
//
//   npm run build && npx vite preview --host 127.0.0.1 --port 1420
//   PRINTS_OUT=../../docs/github/en/prints/desktop \
//     npx playwright test -c tests/visual/playwright.config.ts prints
//
// Use the build, not `npm run dev`: the dev header shows the package identity of the app.
const LOCALE = process.env.PRINTS_LOCALE ?? 'en';
const OUT = process.env.PRINTS_OUT ?? `test-results/prints/${LOCALE}`;
const LIBRARY_PATH = LOCALE === 'en' ? 'D:\\Comics\\Open source' : 'D:\\Quadrinhos\\Open source';

const COVERS = new URL('../../../../docs/github/source/covers/', import.meta.url);
const WITCHCRAFT = new URL('../wdio/comic/cbz/witchcraft.cbz', import.meta.url);

/** Reads every file of a zip, in the order of its central directory. */
function unzip(zip: Buffer): Buffer[] {
	const end = zip.lastIndexOf(Buffer.from('PK\x05\x06', 'latin1'));
	const files: Buffer[] = [];
	let entry = zip.readUInt32LE(end + 16);
	for (let i = 0; i < zip.readUInt16LE(end + 10); i++) {
		const deflated = zip.readUInt16LE(entry + 10) === 8;
		const size = zip.readUInt32LE(entry + 20);
		const local = zip.readUInt32LE(entry + 42);
		const start = local + 30 + zip.readUInt16LE(local + 26) + zip.readUInt16LE(local + 28);
		const data = zip.subarray(start, start + size);
		files.push(deflated ? inflateRawSync(data) : data);
		entry +=
			46 +
			zip.readUInt16LE(entry + 28) +
			zip.readUInt16LE(entry + 30) +
			zip.readUInt16LE(entry + 32);
	}
	return files;
}

const pages = unzip(readFileSync(fileURLToPath(WITCHCRAFT)));
const covers: Record<string, Buffer> = {
	'out-of-this-world': readFileSync(fileURLToPath(new URL('out-of-this-world.jpg', COVERS))),
	'the-westerner': readFileSync(fileURLToPath(new URL('the-westerner.jpg', COVERS))),
	witchcraft: pages[0]
};

function comic(slug: string, title: string, chapterCount: number) {
	const cover = `${LIBRARY_PATH}\\${title}\\${slug}.jpg`;
	return {
		...e2eComic,
		relations: { directoryId: slug, metadataId: null },
		filesystem: { folderName: title },
		metadata: { ...e2eComic.metadata, title, chapterCount },
		artwork: { cover, banner: null }
	};
}

const comics = [
	comic('out-of-this-world', 'Out of This World', 4),
	comic('the-westerner', 'The Westerner', 2),
	comic('witchcraft', 'Witchcraft', 2)
];
const witchcraft = comics[2];

const chapters: ChapterFilePayload[] = [2, 3].map((number) => ({
	id: `witchcraft-${number}`,
	name: `Witchcraft_00${number}`,
	path: `${LIBRARY_PATH}\\Witchcraft\\Witchcraft_00${number}.cbz`,
	chapterSort: String(number),
	volumeId: null,
	volumeName: null,
	isSpecial: false,
	lastModified: number
}));

function reading(slug: string, title: string, chapter: string): ReadingHistoryPayload {
	return {
		comicDirectoryId: slug,
		chapterArchiveId: `${slug}-2`,
		lastPage: 0,
		isCompleted: false,
		updatedAt: 0,
		comicName: title,
		comicCover: `${LIBRARY_PATH}\\${title}\\${slug}.jpg`,
		chapterName: chapter,
		folderName: title,
		chapterPath: `${LIBRARY_PATH}\\${title}\\${chapter}.cbz`,
		chapterSort: '2',
		isSpecial: false,
		lastModified: 0
	};
}

async function setup(page: Page) {
	const emptyChapters = e2eComicChapters();
	await installTauriMocks(
		page,
		{
			[HOME_COMMANDS.getComicSummarySorted]: mockedTauriResponse({
				events: [{ event: HOME_EVENTS.homeData, payload: e2eComicSummary(comics) }]
			}),
			// The app scans the library on startup; its toast is gone by the time of the shot.
			[DIRECTORY_SCAN_COMMANDS.incrementalScan]: mockedTauriResponse({
				events: [{ event: SCAN_EVENTS.scanComplete, payload: null }]
			}),
			[LIBRARY_COMMANDS.getComicByFolderName]: witchcraft,
			[LIBRARY_COMMANDS.getComicChapterIds]: chapters.map((chapter) => chapter.id),
			[LIBRARY_COMMANDS.getComicChapters]: mockedTauriResponse({
				delayMs: 50,
				events: [
					{
						event: LIBRARY_EVENTS.comicChapters,
						payload: {
							...emptyChapters,
							archive: {
								...emptyChapters.archive,
								items: chapters,
								total: chapters.length
							}
						}
					}
				]
			}),
			[READER_COMMANDS.openChapter]: {
				chapter: chapters[0],
				pageCount: pages.length,
				currentPage: 0,
				cacheCapacity: 7
			},
			[READER_COMMANDS.loadPage]: (args) => {
				const { index } = args as { index: number };
				return {
					chapterId: chapters[0].id,
					index,
					total: pages.length,
					mimeType: 'image/jpeg',
					bytes: Array.from(pages[index]),
					cacheHit: false
				};
			},
			[HISTORY_COMMANDS.getAll]: [
				reading('witchcraft', 'Witchcraft', 'Witchcraft_002'),
				reading('out-of-this-world', 'Out of This World', 'Out of This World Adventures 02')
			],
			[HISTORY_COMMANDS.getComic]: null,
			[HISTORY_COMMANDS.getReadChapters]: []
		},
		{
			storeSeed: {
				[STORE_FILE]: {
					[STORE_KEYS.mode]: 'dark',
					[STORE_KEYS.libraryPath]: LIBRARY_PATH,
					[STORE_KEYS.readerMode]: 'webtoon',
					[STORE_KEYS.metadataLanguage]: LOCALE
				}
			},
			fallback: (command) =>
				/get_all|list|templates|chapters|categories|peers|log/.test(command) ? [] : null
		}
	);
	// Registered after the mocks, so it wins over their placeholder artwork.
	await page.route('http://asset.localhost/**', (route) => {
		const slug = Object.keys(covers).find((name) => route.request().url().includes(`${name}.`));
		return route.fulfill({ contentType: 'image/jpeg', body: slug ? covers[slug] : undefined });
	});
}

async function shot(page: Page, name: string) {
	// The startup toast leaves, then entrance animations and the last image decode settle.
	await expect(page.locator('[data-sonner-toast]')).toHaveCount(0, { timeout: 15_000 });
	await page.waitForTimeout(1500);
	await page.evaluate(() => Promise.all([...document.images].map((image) => image.decode())));
	await page.screenshot({ path: `${OUT}/${name}.png` });
}

test.beforeEach(async ({ page, context, baseURL }) => {
	await context.addCookies([{ name: 'PARAGLIDE_LOCALE', value: LOCALE, url: baseURL! }]);
	await setup(page);
	await page.setViewportSize({ width: 1266, height: 1119 });
});

test('library', async ({ page }) => {
	await page.setViewportSize({ width: 1440, height: 900 });
	await page.goto('/home');
	await page.getByRole('button', { name: 'Witchcraft' }).first().waitFor();
	await shot(page, 'library');
	// Size of the window in the launch video.
	await page.setViewportSize({ width: 1424, height: 892 });
	await page.screenshot({ path: 'test-results/prints/desktop-library-clean.png' });
});

test('comic and reader', async ({ page }) => {
	await page.goto('/comic/Witchcraft');
	const chapter = page.getByText('Witchcraft_002', { exact: true }).first();
	await chapter.waitFor();
	await shot(page, 'comic');

	await chapter.click();
	await expect(page).toHaveURL(/\/reader/);
	// Each page crosses the mocked IPC as an array of ~900k numbers.
	await expect(page.getByRole('img', { name: /^(Page|Página) 2$/ })).toBeVisible({
		timeout: 40_000
	});
	await page.waitForTimeout(1500);
	await page.mouse.move(630, 600);
	await page.mouse.wheel(0, 420);
	await shot(page, 'reader');
});

test('history', async ({ page }) => {
	await page.goto('/history');
	await page.getByText('Out of This World').first().waitFor();
	await shot(page, 'history');
});

test('settings', async ({ page }) => {
	await page.goto('/config');
	await page.getByText(LIBRARY_PATH).waitFor();
	await shot(page, 'settings');
});
