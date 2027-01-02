import { render, screen } from '@testing-library/svelte';
import { createRawSnippet } from 'svelte';
import { describe, expect, it } from 'vitest';
import AcerolaSettingRow from './acerola-setting-row.svelte';

const snippet = (id: string) =>
	createRawSnippet(() => ({ render: () => `<span data-testid="${id}"></span>` }));

describe('AcerolaSettingRow', () => {
	it('shows the title and the description, also as a tooltip for truncated text', () => {
		render(AcerolaSettingRow, {
			props: { data: { title: 'Folder', description: 'C:/comics' } }
		});

		expect(screen.getByText('Folder')).toBeInTheDocument();
		expect(screen.getByText('C:/comics')).toHaveAttribute('title', 'C:/comics');
	});

	it('renders the icon, control and extra content snippets', () => {
		render(AcerolaSettingRow, {
			props: {
				data: { title: 'Folder' },
				icon: snippet('row-icon'),
				control: snippet('row-control'),
				children: snippet('row-extra')
			}
		});

		expect(screen.getByTestId('row-icon')).toBeInTheDocument();
		expect(screen.getByTestId('row-control')).toBeInTheDocument();
		expect(screen.getByTestId('row-extra')).toBeInTheDocument();
	});

	it('colors the icon circle by the tone', () => {
		render(AcerolaSettingRow, {
			props: {
				data: { title: 'Sync failed' },
				ui: { tone: 'destructive' },
				icon: snippet('row-icon')
			}
		});

		expect(screen.getByTestId('row-icon').parentElement).toHaveClass(
			'bg-destructive-soft',
			'text-destructive'
		);
	});
});
