import { describe, expect, it } from 'vitest';
import { errorAction, errorKind, type ErrorKind } from './error.util';

describe('errorKind', () => {
	it.each<[number, ErrorKind]>([
		[400, 'badRequest'],
		[401, 'unauthorized'],
		[403, 'forbidden'],
		[404, 'notFound'],
		[408, 'timeout'],
		[429, 'tooMany'],
		[500, 'server'],
		[502, 'unavailable'],
		[503, 'unavailable'],
		[504, 'unavailable'],
		// Statuses without their own screen fall back by family.
		[418, 'badRequest'],
		[499, 'badRequest'],
		[501, 'server'],
		[599, 'server'],
		[0, 'unknown'],
		[200, 'unknown'],
		[399, 'unknown'],
		[Number.NaN, 'unknown']
	])('turns status %s into %s', (status, kind) => {
		expect(errorKind(status)).toBe(kind);
	});

	it('reports offline whatever the status says', () => {
		expect(errorKind(404, false)).toBe('offline');
		expect(errorKind(500, false)).toBe('offline');
	});
});

describe('errorAction', () => {
	it.each<ErrorKind>(['timeout', 'tooMany', 'server', 'unavailable', 'offline', 'unknown'])(
		'offers to try again on %s',
		(kind) => {
			expect(errorAction(kind)).toBe('retry');
		}
	);

	it.each<ErrorKind>(['badRequest', 'unauthorized', 'forbidden', 'notFound'])(
		'sends home on %s, where trying again would not help',
		(kind) => {
			expect(errorAction(kind)).toBe('home');
		}
	);
});
