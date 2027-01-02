import { render, screen } from '@testing-library/svelte';
import { createRawSnippet } from 'svelte';
import { afterEach, describe, expect, it, vi } from 'vitest';
import AcerolaHero from './acerola-hero.svelte';

const data = {
	mascot: '/mascot.svg',
	word: 'Acerola',
	tape: [['Sem nuvem', 'Sem conta'], ['P2P']]
};

const defaultMatchMedia = vi.mocked(window.matchMedia).getMockImplementation()!;

describe('AcerolaHero', () => {
	afterEach(() => {
		vi.mocked(window.matchMedia).mockImplementation(defaultMatchMedia);
		vi.restoreAllMocks();
	});

	it('reads the lettering as one word, not letter by letter', () => {
		const { container } = render(AcerolaHero, { props: { data } });

		expect(screen.getByRole('heading', { level: 1, name: 'Acerola' })).toBeInTheDocument();
		expect(screen.getByRole('region', { name: 'Acerola' })).toBeInTheDocument();
		const letters = [...container.querySelectorAll('.hero__letter')];
		expect(letters.map((letter) => letter.textContent?.trim()).join('')).toBe('Acerola');
		expect(letters.every((letter) => letter.getAttribute('aria-hidden') === 'true')).toBe(true);
	});

	it('repeats each tape once so its loop has no gap', () => {
		const { container } = render(AcerolaHero, { props: { data } });

		const tapes = [...container.querySelectorAll('.hero__tape')];
		expect(tapes).toHaveLength(2);
		const copies = [...tapes[0].querySelectorAll('.hero__tape-text')];
		expect(copies).toHaveLength(2);
		expect(copies[0].textContent).toBe(copies[1].textContent);
		expect(copies[0]).toHaveTextContent('Sem nuvem');
		expect(copies[0]).toHaveTextContent('Sem conta');
		expect(tapes[1]).toHaveTextContent('P2P');
		expect(container.querySelector('img')).toHaveAttribute('src', '/mascot.svg');
	});

	it('links the scroll cue to the next section, and has none without one', () => {
		const first = render(AcerolaHero, {
			props: { data: { ...data, next: 'features', scroll: 'Role' } }
		});

		expect(screen.getByRole('link', { name: 'Role' })).toHaveAttribute('href', '#features');
		first.unmount();

		render(AcerolaHero, { props: { data } });

		expect(screen.queryByRole('link')).not.toBeInTheDocument();
	});

	it('renders the stickers with their tone and the content below the stage', () => {
		const { container } = render(AcerolaHero, {
			props: {
				data,
				ui: { stickers: [{ text: 'MPL-2.0', tone: 'warning' as const }] },
				children: createRawSnippet(() => ({ render: () => `<p>Baixar</p>` }))
			}
		});

		expect(screen.getByText('MPL-2.0')).toHaveClass('hero__sticker--warning');
		expect(container.querySelector('.hero__copy')).toHaveTextContent('Baixar');
	});

	it('stops following the pointer once it leaves the page', () => {
		// Motion allowed: only then are the pointer listeners added.
		vi.mocked(window.matchMedia).mockImplementation((query) => ({
			...defaultMatchMedia(query),
			matches: query.includes('no-preference')
		}));
		const add = vi.spyOn(window, 'addEventListener');
		const remove = vi.spyOn(window, 'removeEventListener');

		const { unmount } = render(AcerolaHero, { props: { data } });
		const listener = add.mock.calls.find(([type]) => type === 'pointermove')?.[1];
		expect(listener).toBeDefined();

		unmount();

		expect(remove).toHaveBeenCalledWith('pointermove', listener);
	});
});
