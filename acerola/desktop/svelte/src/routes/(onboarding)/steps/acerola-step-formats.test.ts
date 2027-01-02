import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaStepFormats from './acerola-step-formats.svelte';

describe('AcerolaStepFormats', () => {
	it('lists the three supported formats and the sync note', () => {
		render(AcerolaStepFormats, { props: { onNext: vi.fn(), onPrev: vi.fn() } });

		for (const extension of ['CBZ', 'CBR', 'PDF']) {
			expect(screen.getByRole('heading', { name: extension })).toBeInTheDocument();
		}
		expect(screen.getByText(m['onboarding.formats.syncNote.title']())).toBeInTheDocument();
	});

	it('moves back and forward', async () => {
		const onNext = vi.fn();
		const onPrev = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepFormats, { props: { onNext, onPrev } });

		await user.click(screen.getByRole('button', { name: m['onboarding.back']() }));
		expect(onPrev).toHaveBeenCalledOnce();
		expect(onNext).not.toHaveBeenCalled();

		await user.click(screen.getByRole('button', { name: m['onboarding.next']() }));
		expect(onNext).toHaveBeenCalledOnce();
	});
});
