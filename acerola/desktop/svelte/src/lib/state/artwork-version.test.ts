import { afterEach, describe, expect, it, vi } from 'vitest';
import { bumpArtworkVersion, getArtworkVersion } from './artwork-version.svelte';

describe('artwork version', () => {
	afterEach(() => {
		vi.useRealTimers();
	});

	it('starts at zero and takes the current time on each bump', () => {
		expect(getArtworkVersion()).toBe(0);

		vi.useFakeTimers({ now: 1000 });
		bumpArtworkVersion();
		expect(getArtworkVersion()).toBe(1000);

		vi.setSystemTime(2000);
		bumpArtworkVersion();
		expect(getArtworkVersion()).toBe(2000);
	});
});
