import { render, screen, waitFor } from '@testing-library/svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaSplash from './acerola-splash.svelte';

const defaultMatchMedia = vi.mocked(window.matchMedia).getMockImplementation()!;

describe('AcerolaSplash', () => {
	afterEach(() => {
		vi.mocked(window.matchMedia).mockImplementation(defaultMatchMedia);
	});

	it('covers the page from the first render, announced with its label', () => {
		render(AcerolaSplash, { props: { ui: { label: m['splash.label']() } } });

		const screenCover = screen.getByRole('status', { name: m['splash.label']() });
		expect(screenCover).toHaveAttribute('data-splash');
		expect(screenCover.firstElementChild).not.toBeEmptyDOMElement();
	});

	it('gets out of the way at once with reduced motion', async () => {
		vi.mocked(window.matchMedia).mockImplementation((query) => ({
			...defaultMatchMedia(query),
			matches: query.includes('reduce')
		}));

		render(AcerolaSplash, { props: { ui: { label: m['splash.label']() } } });

		await waitFor(() => expect(screen.queryByRole('status')).not.toBeInTheDocument());
	});
});
