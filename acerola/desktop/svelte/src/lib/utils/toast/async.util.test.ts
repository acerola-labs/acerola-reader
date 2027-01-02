import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { toast } from 'svelte-sonner';
import { toastAsync } from './async.util';

vi.mock('svelte-sonner', () => ({
	toast: { loading: vi.fn(() => 'toast-id'), success: vi.fn(), error: vi.fn() }
}));

const messages = { loading: 'Working', success: 'Done', error: 'Failed' };

describe('toastAsync', () => {
	beforeEach(() => {
		vi.clearAllMocks();
	});

	afterEach(() => {
		vi.useRealTimers();
	});

	it('turns the loading toast into success and returns the result', async () => {
		const result = await toastAsync(() => Promise.resolve(3), {
			...messages,
			success: (count) => `Done ${count}`,
			minDurationMs: 0
		});

		expect(result).toBe(3);
		expect(toast.loading).toHaveBeenCalledWith('Working');
		expect(toast.success).toHaveBeenCalledWith('Done 3', { id: 'toast-id' });
	});

	it('turns the loading toast into error and rethrows', async () => {
		const failure = new Error('boom');

		await expect(
			toastAsync(() => Promise.reject(failure), {
				...messages,
				error: (err) => (err as Error).message,
				minDurationMs: 0
			})
		).rejects.toBe(failure);

		expect(toast.error).toHaveBeenCalledWith('boom', { id: 'toast-id' });
		expect(toast.success).not.toHaveBeenCalled();
	});

	it('keeps the loading state for the minimum duration', async () => {
		vi.useFakeTimers();
		const pending = toastAsync(() => Promise.resolve(), messages);

		await vi.advanceTimersByTimeAsync(400);
		expect(toast.success).not.toHaveBeenCalled();

		await vi.advanceTimersByTimeAsync(100);
		await pending;
		expect(toast.success).toHaveBeenCalledWith('Done', { id: 'toast-id' });
	});

	it('also holds the error for the minimum duration', async () => {
		vi.useFakeTimers();
		const pending = toastAsync(() => Promise.reject(new Error('boom')), messages);
		const rejection = expect(pending).rejects.toThrow('boom');

		await vi.advanceTimersByTimeAsync(400);
		expect(toast.error).not.toHaveBeenCalled();

		await vi.advanceTimersByTimeAsync(100);
		await rejection;
		expect(toast.error).toHaveBeenCalledWith('Failed', { id: 'toast-id' });
	});
});
