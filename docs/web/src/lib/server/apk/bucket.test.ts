import { describe, expect, it, vi } from 'vitest';
import { LATEST_PREFIX, resolveLatestApkKey, type ApkBucket } from './bucket';

function bucketWith(...keys: string[]): ApkBucket {
	return { list: async () => ({ objects: keys.map((key) => ({ key })) }) };
}

const apk = (version: string) => `${LATEST_PREFIX}acerola-${version}.apk`;

describe('resolveLatestApkKey', () => {
	it('lists only the latest/ folder', async () => {
		const list = vi.fn().mockResolvedValue({ objects: [] });

		await resolveLatestApkKey({ list });

		expect(list).toHaveBeenCalledExactlyOnceWith({ prefix: 'android/latest/' });
	});

	it.each([
		['1.0.9', '1.0.15'],
		['1.9.0', '1.10.0'],
		['2.0.0', '10.0.0']
	])('compares versions as numbers: %s is older than %s', async (older, newer) => {
		await expect(resolveLatestApkKey(bucketWith(apk(newer), apk(older)))).resolves.toBe(
			apk(newer)
		);
		await expect(resolveLatestApkKey(bucketWith(apk(older), apk(newer)))).resolves.toBe(
			apk(newer)
		);
	});

	it('never picks a key that only looks like a release', async () => {
		const bucket = bucketWith(
			apk('1.0.0'),
			'android/latest/acerola-9.0.0.apk.exe',
			'android/latest/acerola-9.0.0-debug.apk',
			'android/latest/acerola-9.0.apk',
			'android/latest/nested/acerola-9.0.0.apk',
			'android/latest/../releases/acerola-9.0.0.apk',
			'evil/android/latest/acerola-9.0.0.apk'
		);

		await expect(resolveLatestApkKey(bucket)).resolves.toBe(apk('1.0.0'));
	});

	it('returns null when nothing matches', async () => {
		await expect(resolveLatestApkKey(bucketWith())).resolves.toBeNull();
		await expect(
			resolveLatestApkKey(bucketWith('android/latest/README.txt'))
		).resolves.toBeNull();
	});

	it('lets a listing failure reach the caller instead of reporting an empty folder', async () => {
		const bucket: ApkBucket = {
			list: async () => {
				throw new Error('R2 list failed: HTTP 403');
			}
		};

		await expect(resolveLatestApkKey(bucket)).rejects.toThrow('HTTP 403');
	});
});
