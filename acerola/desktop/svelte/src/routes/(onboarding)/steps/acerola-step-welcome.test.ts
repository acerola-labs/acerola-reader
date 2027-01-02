import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaStepWelcome from './acerola-step-welcome.svelte';

describe('AcerolaStepWelcome', () => {
	it('presents the brand and the three highlights', () => {
		render(AcerolaStepWelcome, { props: { onNext: vi.fn() } });

		expect(screen.getByRole('heading', { name: 'Acerola' })).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.welcome']())).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.welcomeBadgeFastTitle']())).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.welcomeBadgeP2pTitle']())).toBeInTheDocument();
		expect(screen.getByText(m['onboarding.welcomeBadgeLocalTitle']())).toBeInTheDocument();
	});

	it('starts the onboarding', async () => {
		const onNext = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepWelcome, { props: { onNext } });

		await user.click(screen.getByRole('button', { name: m['onboarding.start']() }));

		expect(onNext).toHaveBeenCalledOnce();
	});
});
