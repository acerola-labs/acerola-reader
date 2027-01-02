import { describe, expect, it, vi } from 'vitest';
import { handle } from './hooks.server';

const { delocalized } = vi.hoisted(() => ({ delocalized: { url: 'http://localhost/home' } }));

vi.mock('#lib/paraglide/server.js', () => ({
	paraglideMiddleware: (
		_request: unknown,
		run: (context: { request: unknown; locale: string }) => unknown
	) => run({ request: delocalized, locale: 'en' })
}));

vi.mock('#lib/paraglide/runtime.js', () => ({ getTextDirection: () => 'ltr' }));

type ResolveOptions = { transformPageChunk: (chunk: { html: string }) => string };

describe('handle', () => {
	it('resolves the de-localized request and fills the html language attributes', async () => {
		const resolve = vi.fn(
			(_event: { request: unknown }, _options: ResolveOptions) => new Response()
		);
		const event = { request: { url: 'http://localhost/en/home' } };

		await handle({ event, resolve } as unknown as Parameters<typeof handle>[0]);

		const [resolved, options] = resolve.mock.calls[0];
		expect(resolved.request).toBe(delocalized);
		expect(
			options.transformPageChunk({
				html: '<html lang="%paraglide.lang%" dir="%paraglide.dir%">'
			})
		).toBe('<html lang="en" dir="ltr">');
	});
});
