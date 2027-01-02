import { render, screen } from '@testing-library/svelte';
import { createRawSnippet } from 'svelte';
import { describe, expect, it } from 'vitest';
import AcerolaSection from './acerola-section.svelte';

const children = createRawSnippet(() => ({ render: () => `<p>Conteúdo</p>` }));
const data = { id: 'features', eyebrow: 'Princípios', title: 'A biblioteca é sua' };

describe('AcerolaSection', () => {
	it('is an anchor target named by its title', () => {
		render(AcerolaSection, { props: { data, children } });

		const region = screen.getByRole('region', { name: 'A biblioteca é sua' });
		expect(region).toHaveAttribute('id', 'features');
		expect(screen.getByRole('heading', { level: 2 })).toHaveAttribute('id', 'features-title');
		expect(region).toHaveTextContent('Princípios');
		expect(region).toHaveTextContent('Conteúdo');
	});

	it('adds the lead paragraph only when there is one', () => {
		const first = render(AcerolaSection, { props: { data, children } });

		// Eyebrow and the child paragraph.
		expect(first.container.querySelectorAll('p')).toHaveLength(2);
		first.unmount();

		const { container } = render(AcerolaSection, {
			props: { data: { ...data, lead: 'Nada sai dos seus aparelhos' }, children }
		});

		expect(container.querySelectorAll('p')).toHaveLength(3);
		expect(screen.getByText('Nada sai dos seus aparelhos')).toBeInTheDocument();
	});
});
