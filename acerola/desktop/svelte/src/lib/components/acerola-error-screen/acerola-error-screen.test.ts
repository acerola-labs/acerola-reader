import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import type { ErrorKind } from '#lib/utils/error.util.ts';
import AcerolaErrorScreen from './acerola-error-screen.svelte';

function renderScreen(status: number, kind: ErrorKind, heading?: 'h2') {
	const events = { onRetry: vi.fn(), onBack: vi.fn() };
	const view = render(AcerolaErrorScreen, {
		props: {
			data: { status, kind, mascot: '/brand/acerola-mascot.svg', homeHref: '/home' },
			events,
			ui: { heading }
		}
	});
	return { ...view, events };
}

describe('AcerolaErrorScreen', () => {
	it('titles a 404 and offers home as the primary action and back as the secondary', async () => {
		const user = userEvent.setup();
		const { events } = renderScreen(404, 'notFound');

		expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
			m['error.notFound.title']()
		);
		expect(screen.getByText(m['error.notFound.text']())).toBeInTheDocument();
		expect(screen.getByRole('link', { name: m['error.actions.home']() })).toHaveAttribute(
			'href',
			'/home'
		);

		await user.click(screen.getByRole('button', { name: m['error.actions.back']() }));
		expect(events.onBack).toHaveBeenCalledOnce();
		expect(events.onRetry).not.toHaveBeenCalled();
	});

	it('offers retry for a server error', async () => {
		const user = userEvent.setup();
		const { events } = renderScreen(500, 'server');

		await user.click(screen.getByRole('button', { name: m['error.actions.retry']() }));

		expect(events.onRetry).toHaveBeenCalledOnce();
		expect(
			screen.queryByRole('button', { name: m['error.actions.back']() })
		).not.toBeInTheDocument();
	});

	it('shows one decorative digit per status character', () => {
		const { container } = renderScreen(503, 'unavailable');

		const digits = [...container.querySelectorAll('.ac-error__digit')];
		expect(digits.map((digit) => digit.textContent?.trim())).toEqual(['5', '0', '3']);
		expect(container.querySelector('.ac-error__stage')).toHaveAttribute('aria-hidden', 'true');
	});

	it('shows no status code when offline', () => {
		const { container } = renderScreen(500, 'offline');

		expect(screen.getAllByText(m['error.eyebrowOffline']()).length).toBeGreaterThan(0);
		expect(container.querySelector('.ac-error__code')).not.toBeInTheDocument();
	});

	it('honors the heading level and names the section after it', () => {
		renderScreen(404, 'notFound', 'h2');

		expect(screen.getByRole('heading', { level: 2 })).toBeInTheDocument();
		expect(
			screen.getByRole('region', { name: m['error.notFound.title']() })
		).toBeInTheDocument();
	});
});
