/** A reactive `sync.log`, so a page test can deliver an entry after the page is mounted. */
export function createSyncLog() {
	let entries = $state<unknown[]>([]);

	return {
		get log() {
			return entries;
		},
		push(entry: unknown) {
			entries = [entry, ...entries];
		}
	};
}
