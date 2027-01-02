import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const configured = {
	R2_ENDPOINT: 'https://account.r2.test/',
	R2_BUCKET: 'apks',
	R2_ACCESS_KEY_ID: 'test-key-id',
	R2_SECRET_ACCESS_KEY: 'test-secret'
};

/** getApkBucket() as it behaves with the given environment. */
async function loadBucket(env: Partial<typeof configured>) {
	vi.resetModules();
	vi.doMock('$app/env/private', () => ({
		R2_ENDPOINT: undefined,
		R2_BUCKET: undefined,
		R2_ACCESS_KEY_ID: undefined,
		R2_SECRET_ACCESS_KEY: undefined,
		...env
	}));
	const { getApkBucket } = await import('./r2');
	return getApkBucket();
}

describe('getApkBucket', () => {
	const fetch = vi.fn<(request: Request) => Promise<Response>>();

	beforeEach(() => {
		fetch.mockReset();
		vi.stubGlobal('fetch', fetch);
	});

	afterEach(() => {
		vi.unstubAllGlobals();
		vi.doUnmock('$app/env/private');
	});

	it.each(Object.keys(configured))('has no bucket without %s', async (missing) => {
		await expect(loadBucket({ ...configured, [missing]: '' })).resolves.toBeUndefined();
	});

	it('sends a signed ListObjectsV2 request for the prefix and returns the keys', async () => {
		fetch.mockResolvedValue(
			new Response('<Contents><Key>android/latest/a&amp;b.apk</Key></Contents>')
		);
		const bucket = await loadBucket(configured);

		const listed = await bucket!.list({ prefix: 'android/latest/' });

		expect(listed).toEqual({ objects: [{ key: 'android/latest/a&b.apk' }] });
		const request = fetch.mock.calls[0][0];
		const url = new URL(request.url);
		expect(url.origin + url.pathname).toBe('https://account.r2.test/apks');
		expect(url.searchParams.get('list-type')).toBe('2');
		expect(url.searchParams.get('prefix')).toBe('android/latest/');
		expect(request.headers.get('Authorization')).toMatch(
			/^AWS4-HMAC-SHA256 Credential=test-key-id\/\d{8}\/auto\/s3\/aws4_request/
		);
		expect(request.headers.get('Authorization')).not.toContain('test-secret');
	});

	it('throws on an error status instead of returning an empty listing', async () => {
		fetch.mockResolvedValue(new Response('<Error/>', { status: 403 }));
		const bucket = await loadBucket(configured);

		await expect(bucket!.list({ prefix: 'android/latest/' })).rejects.toThrow('HTTP 403');
	});

	it('decodes an escaped entity only once', async () => {
		fetch.mockResolvedValue(new Response('<Key>&amp;lt;</Key>'));
		const bucket = await loadBucket(configured);

		await expect(bucket!.list({ prefix: '' })).resolves.toEqual({
			objects: [{ key: '&lt;' }]
		});
	});
});
