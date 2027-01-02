import { fireEvent, render, screen } from '@testing-library/svelte';
import { describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import type { ErrorKind } from '#lib/utils/error.util.ts';
import AcerolaErrorScreen from './acerola-error-screen.svelte';

function data(status: number, kind: ErrorKind) {
	return { status, kind, mascot: '/mascot.svg', homeHref: '/pt-br/' };
}

const digits = (container: HTMLElement) =>
	[...container.querySelectorAll('.ac-error__digit')].map((digit) => digit.textContent?.trim());

describe('AcerolaErrorScreen', () => {
	it.each<ErrorKind>([
		'badRequest',
		'unauthorized',
		'forbidden',
		'notFound',
		'timeout',
		'tooMany',
		'server',
		'unavailable',
		'offline',
		'unknown'
	])('says what happened and what to do on %s', (kind) => {
		render(AcerolaErrorScreen, { props: { data: data(500, kind) } });

		expect(
			screen.getByRole('heading', { level: 1, name: m[`error.${kind}.title`]() })
		).toBeInTheDocument();
		expect(screen.getByText(m[`error.${kind}.text`]())).toBeInTheDocument();
	});

	it('leads home when retrying would not help, with going back as the other way out', async () => {
		const onBack = vi.fn();
		const onRetry = vi.fn();
		render(AcerolaErrorScreen, {
			props: { data: data(404, 'notFound'), events: { onBack, onRetry } }
		});

		const home = screen.getByRole('link', { name: m['error.actions.home']() });
		expect(home).toHaveAttribute('href', '/pt-br/');
		expect(home).toHaveClass('ac-btn--primary');
		expect(
			screen.queryByRole('button', { name: m['error.actions.retry']() })
		).not.toBeInTheDocument();

		await fireEvent.click(screen.getByRole('button', { name: m['error.actions.back']() }));

		expect(onBack).toHaveBeenCalledOnce();
		expect(onRetry).not.toHaveBeenCalled();
	});

	it('leads with trying again on a server error, with home as the other way out', async () => {
		const onRetry = vi.fn();
		render(AcerolaErrorScreen, {
			props: { data: data(503, 'unavailable'), events: { onRetry } }
		});

		const retry = screen.getByRole('button', { name: m['error.actions.retry']() });
		expect(retry).toHaveClass('ac-btn--primary');
		const home = screen.getByRole('link', { name: m['error.actions.home']() });
		expect(home).not.toHaveClass('ac-btn--primary');
		expect(
			screen.queryByRole('button', { name: m['error.actions.back']() })
		).not.toBeInTheDocument();

		await fireEvent.click(retry);

		expect(onRetry).toHaveBeenCalledOnce();
	});

	it('draws the status code as decoration, hidden from screen readers', () => {
		const { container } = render(AcerolaErrorScreen, {
			props: { data: data(503, 'unavailable') }
		});

		expect(digits(container)).toEqual(['5', '0', '3']);
		expect(container.querySelector('.ac-error__code')?.closest('[aria-hidden]')).not.toBeNull();
		expect(screen.getByText(m['error.eyebrow']({ status: 503 }))).toBeInTheDocument();
	});

	it('shows no code when offline', () => {
		const { container } = render(AcerolaErrorScreen, {
			props: { data: data(500, 'offline') }
		});

		expect(digits(container)).toEqual([]);
		expect(screen.getAllByText(m['error.eyebrowOffline']()).length).toBeGreaterThan(0);
		expect(screen.queryByText(m['error.eyebrow']({ status: 500 }))).not.toBeInTheDocument();
	});

	it('keeps headings and ids apart when two screens share a page', () => {
		render(AcerolaErrorScreen, {
			props: { data: data(404, 'notFound'), ui: { heading: 'h2' } }
		});
		render(AcerolaErrorScreen, {
			props: { data: data(500, 'server'), ui: { heading: 'h2' } }
		});

		const headings = screen.getAllByRole('heading', { level: 2 });
		expect(new Set(headings.map((heading) => heading.id)).size).toBe(2);
		expect(
			screen.getByRole('region', { name: m['error.notFound.title']() })
		).toBeInTheDocument();
		expect(screen.getByRole('region', { name: m['error.server.title']() })).toBeInTheDocument();
	});
});
