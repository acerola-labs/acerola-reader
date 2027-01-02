import { describe, expect, it, vi } from 'vitest';
import { reroute } from './hooks';

vi.mock('#lib/paraglide/runtime.js', () => ({
	deLocalizeUrl: (url: URL) => new URL(url.href.replace('/en/', '/'))
}));

describe('reroute', () => {
	it('routes a localized URL to the unprefixed path', () => {
		const event = { url: new URL('http://localhost/en/home') } as Parameters<typeof reroute>[0];

		expect(reroute(event)).toBe('/home');
	});
});
