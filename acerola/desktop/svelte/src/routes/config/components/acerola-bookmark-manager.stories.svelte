<script module lang="ts">
	import { defineMeta } from '@storybook/sveltekit';
	import { clearMocks, mockIPC } from '@tauri-apps/api/mocks';
	import { BOOKMARKS_COMMANDS } from '#lib/contracts/bookmarks/bookmarks.commands.ts';
	import { _resetBookmarksState } from '#lib/hooks/bookmarks/use-bookmarks.svelte.ts';
	import AcerolaBookmarkManager from './acerola-bookmark-manager.svelte';

	const { Story } = defineMeta({
		component: AcerolaBookmarkManager,
		title: 'Pages/Config/AcerolaBookmarkManager',
		tags: ['autodocs']
	});

	// The manager reads the bookmarks from the backend on mount; Storybook has no Tauri.
	function withBookmarks(categories: { id: number; name: string; color: number }[]) {
		return () => {
			_resetBookmarksState();
			mockIPC((cmd) => (cmd === BOOKMARKS_COMMANDS.getCategories ? categories : []));
			return () => clearMocks();
		};
	}
</script>

<Story name="Empty" beforeEach={withBookmarks([])} asChild>
	<AcerolaBookmarkManager />
</Story>

<Story
	name="With bookmarks"
	beforeEach={withBookmarks([
		{ id: 1, name: 'Favoritos', color: 0xfff44336 },
		{ id: 2, name: 'Lendo', color: 0xff2196f3 }
	])}
	asChild
>
	<AcerolaBookmarkManager />
</Story>
