import { render, screen } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { createRawSnippet } from 'svelte';
import { describe, expect, it, vi } from 'vitest';
import AcerolaAccordionCard from './acerola-accordion-card.svelte';

const children = createRawSnippet(() => ({ render: () => '<p>Section body</p>' }));
const icon = createRawSnippet(() => ({ render: () => '<span data-testid="card-icon"></span>' }));

function renderCard(props: { expanded?: boolean; collapsible?: boolean } = {}) {
	const onToggle = vi.fn();
	render(AcerolaAccordionCard, {
		props: {
			data: { title: 'Relay', description: 'Custom servers' },
			state: { expanded: props.expanded ?? false },
			events: { onToggle },
			ui: { collapsible: props.collapsible },
			icon,
			children
		}
	});
	return { onToggle };
}

describe('AcerolaAccordionCard', () => {
	it('shows title, description and icon, with the body hidden while collapsed', () => {
		renderCard();

		expect(screen.getByText('Relay')).toBeInTheDocument();
		expect(screen.getByText('Custom servers')).toBeInTheDocument();
		expect(screen.getByTestId('card-icon')).toBeInTheDocument();
		expect(screen.queryByText('Section body')).not.toBeInTheDocument();
		expect(screen.getByRole('button')).toHaveAttribute('aria-expanded', 'false');
	});

	it('renders the body when expanded', () => {
		renderCard({ expanded: true });

		expect(screen.getByText('Section body')).toBeInTheDocument();
		expect(screen.getByRole('button')).toHaveAttribute('aria-expanded', 'true');
	});

	it('asks the parent to toggle when the header is clicked', async () => {
		const user = userEvent.setup();
		const { onToggle } = renderCard();

		await user.click(screen.getByRole('button'));

		expect(onToggle).toHaveBeenCalledOnce();
	});

	it('is always open and has no button when not collapsible', () => {
		renderCard({ collapsible: false });

		expect(screen.getByText('Section body')).toBeInTheDocument();
		expect(screen.queryByRole('button')).not.toBeInTheDocument();
	});
});
