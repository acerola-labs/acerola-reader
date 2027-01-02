import { describe, expect, it } from 'vitest';
import { isSyncingAll, setSyncingAll } from './metadata-sync-all.svelte';

describe('metadata sync all', () => {
	it('is idle by default and mirrors what the config screen sets', () => {
		expect(isSyncingAll()).toBe(false);

		setSyncingAll(true);
		expect(isSyncingAll()).toBe(true);

		setSyncingAll(false);
		expect(isSyncingAll()).toBe(false);
	});
});
