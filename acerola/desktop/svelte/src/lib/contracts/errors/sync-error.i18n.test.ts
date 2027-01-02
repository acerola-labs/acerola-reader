import { describe, expect, it } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import { translateSyncMessage } from './sync-error.i18n';

describe('translateSyncMessage', () => {
	it('translates a known code instead of showing the technical message', () => {
		expect(translateSyncMessage('timeout', 'stream reset by peer')).toBe(
			m['tauriErrors.sync.timedOut.label']()
		);
		expect(translateSyncMessage('partial_sync', 'skipped 2')).toBe(
			m['tauriErrors.sync.partialSync.label']()
		);
	});

	it('keeps the raw message for an unknown code', () => {
		expect(translateSyncMessage('brand_new_code', 'stream reset by peer')).toBe(
			'stream reset by peer'
		);
	});

	it('keeps the raw message when there is no code', () => {
		expect(translateSyncMessage(undefined, 'stream reset by peer')).toBe(
			'stream reset by peer'
		);
	});
});
