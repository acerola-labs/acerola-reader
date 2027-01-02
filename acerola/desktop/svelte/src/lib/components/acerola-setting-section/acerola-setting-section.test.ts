import { render, screen } from '@testing-library/svelte';
import { createRawSnippet } from 'svelte';
import { describe, expect, it } from 'vitest';
import AcerolaSettingSection from './acerola-setting-section.svelte';

const children = createRawSnippet(() => ({ render: () => '<p>Rows</p>' }));
const actions = createRawSnippet(() => ({ render: () => '<button>Refresh</button>' }));

describe('AcerolaSettingSection', () => {
	it('is a region named by its title, with the anchor in the heading id', () => {
		render(AcerolaSettingSection, {
			props: { data: { id: 'files', title: 'Files', lead: 'Where comics live' }, children }
		});

		expect(screen.getByRole('region', { name: 'Files' })).toBeInTheDocument();
		expect(screen.getByRole('heading', { name: 'Files' })).toHaveAttribute(
			'id',
			'section-files'
		);
		expect(screen.getByText('Where comics live')).toBeInTheDocument();
		expect(screen.getByText('Rows')).toBeInTheDocument();
		expect(screen.queryByRole('button')).not.toBeInTheDocument();
	});

	it('renders the actions next to the title', () => {
		render(AcerolaSettingSection, {
			props: { data: { id: 'files', title: 'Files' }, actions, children }
		});

		expect(screen.getByRole('button', { name: 'Refresh' })).toBeInTheDocument();
	});
});
