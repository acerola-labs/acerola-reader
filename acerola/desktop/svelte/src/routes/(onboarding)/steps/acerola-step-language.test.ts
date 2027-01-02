import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaStepLanguage from './acerola-step-language.svelte';

const { mockSetLocale } = vi.hoisted(() => ({ mockSetLocale: vi.fn() }));

// The real `setLocale` reloads the page, which jsdom cannot do.
vi.mock('#lib/paraglide/runtime.js', async (importOriginal) => ({
	...(await importOriginal<object>()),
	setLocale: mockSetLocale
}));

const option = (name: RegExp) => screen.getByRole('button', { name });

describe('AcerolaStepLanguage', () => {
	beforeEach(() => {
		mockSetLocale.mockClear();
	});

	it('marks one of the two languages as selected', () => {
		render(AcerolaStepLanguage, { props: { onNext: vi.fn(), onPrev: vi.fn() } });

		const pressed = [option(/Português/), option(/English/)].filter(
			(button) => button.getAttribute('aria-pressed') === 'true'
		);
		expect(pressed).toHaveLength(1);
	});

	it('applies and marks the clicked language', async () => {
		const user = userEvent.setup();
		render(AcerolaStepLanguage, { props: { onNext: vi.fn(), onPrev: vi.fn() } });

		await user.click(option(/English/));

		expect(mockSetLocale).toHaveBeenCalledWith('en');
		expect(option(/English/)).toHaveAttribute('aria-pressed', 'true');
		expect(option(/Português/)).toHaveAttribute('aria-pressed', 'false');
	});

	it('moves back and forward', async () => {
		const onNext = vi.fn();
		const onPrev = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepLanguage, { props: { onNext, onPrev } });

		await user.click(screen.getByRole('button', { name: m['onboarding.back']() }));
		await user.click(screen.getByRole('button', { name: m['onboarding.next']() }));

		expect(onPrev).toHaveBeenCalledOnce();
		expect(onNext).toHaveBeenCalledOnce();
	});
});
