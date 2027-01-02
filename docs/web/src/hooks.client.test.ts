import { beforeEach, describe, expect, it, vi } from 'vitest';
import { paraglide } from '../paraglide.config';
import { LOCALE_COOKIE } from '#lib/utils/preference.util.ts';

type Strategy = {
	getLocale: () => string | undefined;
	setLocale: (locale: string) => void;
};

const define = vi.hoisted(() => vi.fn());

vi.mock('#lib/paraglide/runtime.js', () => ({ defineCustomClientStrategy: define }));

import './hooks.client';

// Read once at import: the setup file clears the mock calls after every test.
const [name, strategy] = define.mock.calls[0] as [string, Strategy];

describe('client locale strategy', () => {
	beforeEach(() => {
		document.cookie = `${LOCALE_COOKIE}=; path=/; max-age=0`;
		document.cookie = `x-${LOCALE_COOKIE}=; path=/; max-age=0`;
	});

	it('registers under the name the paraglide config asks for', () => {
		expect(paraglide.strategy).toContain(name);
	});

	it('has no locale without the shared cookie, so the next strategy decides', () => {
		expect(strategy.getLocale()).toBeUndefined();
	});

	it('reads the locale another Acerola site saved', () => {
		document.cookie = `${LOCALE_COOKIE}=en; path=/`;

		expect(strategy.getLocale()).toBe('en');
	});

	it('ignores a cookie whose name only ends the same', () => {
		document.cookie = `x-${LOCALE_COOKIE}=en; path=/`;

		expect(strategy.getLocale()).toBeUndefined();
	});

	it('saves the chosen locale in the shared cookie', () => {
		strategy.setLocale('pt-br');

		expect(document.cookie).toContain(`${LOCALE_COOKIE}=pt-br`);
		expect(strategy.getLocale()).toBe('pt-br');
	});
});
