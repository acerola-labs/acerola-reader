import { render, screen } from '@testing-library/svelte';
import { describe, expect, it } from 'vitest';
import AcerolaFooter from './acerola-footer.svelte';

describe('AcerolaFooter', () => {
	it('links to the support email', () => {
		render(AcerolaFooter);

		expect(screen.getByRole('link', { name: /support@acerola\.app/ })).toHaveAttribute(
			'href',
			'mailto:support@acerola.app'
		);
	});

	it('links to the portfolio of who made it, in a new tab', () => {
		render(AcerolaFooter);

		const link = screen.getByRole('link', { name: /Vinícius GPL/ });
		expect(link).toHaveAttribute('href', 'https://vinicius-gpl.com');
		expect(link).toHaveAttribute('target', '_blank');
	});
});
