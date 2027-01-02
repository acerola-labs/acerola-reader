import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaStepComplete from './acerola-step-complete.svelte';

describe('AcerolaStepComplete', () => {
	it('summarizes what was set up', () => {
		render(AcerolaStepComplete, { props: { onPrev: vi.fn(), onComplete: vi.fn() } });

		expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
			m['onboarding.complete.title']()
		);
		expect(screen.getByText(m['onboarding.complete.checklistItem1']())).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.complete.checklistItem2']())).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.complete.checklistItem3']())).toBeInTheDocument();
	});

	it('goes back or finishes', async () => {
		const onPrev = vi.fn();
		const onComplete = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepComplete, { props: { onPrev, onComplete } });

		await user.click(screen.getByRole('button', { name: m['onboarding.back']() }));
		expect(onPrev).toHaveBeenCalledOnce();
		expect(onComplete).not.toHaveBeenCalled();

		await user.click(screen.getByRole('button', { name: m['onboarding.complete.button']() }));
		expect(onComplete).toHaveBeenCalledOnce();
	});
});
