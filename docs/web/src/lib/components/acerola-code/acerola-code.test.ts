import { fireEvent, render, screen } from '@testing-library/svelte';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { m } from '#lib/paraglide/messages.js';
import AcerolaCode from './acerola-code.svelte';

const tabs = [
	{ id: 'rust', label: 'sync.rs', code: 'fn sync() {}' },
	{ id: 'caddy', label: 'Caddyfile', code: 'reverse_proxy :80' }
];

let writeText: ReturnType<typeof vi.fn>;

beforeEach(() => {
	vi.useFakeTimers();
	writeText = vi.fn().mockResolvedValue(undefined);
	Object.defineProperty(navigator, 'clipboard', {
		value: { writeText },
		configurable: true,
		writable: true
	});
});

afterEach(() => {
	vi.useRealTimers();
});

const copyButton = () => screen.getByRole('button', { name: m['code.copy']() });

describe('AcerolaCode', () => {
	it('shows a single snippet with its label and no tabs', () => {
		render(AcerolaCode, { props: { data: { code: 'npm ci', label: 'terminal' } } });

		expect(screen.getByText('terminal')).toBeInTheDocument();
		expect(screen.getByText('npm ci')).toBeInTheDocument();
		expect(screen.queryByRole('tablist')).not.toBeInTheDocument();
	});

	it('falls back to the single snippet when the tab list is empty', () => {
		render(AcerolaCode, { props: { data: { tabs: [], code: 'npm ci' } } });

		expect(screen.getByText('html')).toBeInTheDocument();
		expect(screen.getByText('npm ci')).toBeInTheDocument();
	});

	it('shows markup in the code as text, never as elements', () => {
		const code = '<img src="x" onerror="alert(1)">';
		const { container } = render(AcerolaCode, { props: { data: { code } } });

		expect(container.querySelector('pre')).toHaveTextContent(code);
		expect(container.querySelector('img')).not.toBeInTheDocument();
	});

	it('switches the code with the tabs', async () => {
		render(AcerolaCode, { props: { data: { tabs } } });

		expect(screen.getByRole('tablist', { name: m['code.tabs']() })).toBeInTheDocument();
		expect(screen.getByRole('tab', { name: 'sync.rs' })).toHaveAttribute(
			'aria-selected',
			'true'
		);

		await fireEvent.click(screen.getByRole('tab', { name: 'Caddyfile' }));

		expect(screen.getByRole('tab', { name: 'Caddyfile' })).toHaveAttribute(
			'aria-selected',
			'true'
		);
		expect(screen.getByRole('tab', { name: 'sync.rs' })).toHaveAttribute(
			'aria-selected',
			'false'
		);
		expect(screen.getByText('reverse_proxy :80')).toBeInTheDocument();
		expect(screen.queryByText('fn sync() {}')).not.toBeInTheDocument();
	});

	it('copies the selected tab and confirms for two seconds', async () => {
		render(AcerolaCode, { props: { data: { tabs } } });
		await fireEvent.click(screen.getByRole('tab', { name: 'Caddyfile' }));

		await fireEvent.click(copyButton());

		expect(writeText).toHaveBeenCalledExactlyOnceWith('reverse_proxy :80');
		expect(screen.getByRole('button', { name: m['common.copied']() })).toBeInTheDocument();

		await vi.advanceTimersByTimeAsync(2000);

		expect(copyButton()).toBeInTheDocument();
	});

	it('does not claim another tab was copied', async () => {
		render(AcerolaCode, { props: { data: { tabs } } });
		await fireEvent.click(copyButton());

		await fireEvent.click(screen.getByRole('tab', { name: 'Caddyfile' }));

		expect(copyButton()).toBeInTheDocument();
	});

	it('does not confirm when the clipboard refuses', async () => {
		writeText.mockRejectedValue(new Error('denied'));
		render(AcerolaCode, { props: { data: { code: 'npm ci' } } });

		await fireEvent.click(copyButton());

		expect(writeText).toHaveBeenCalled();
		expect(copyButton()).toBeInTheDocument();
		expect(
			screen.queryByRole('button', { name: m['common.copied']() })
		).not.toBeInTheDocument();
	});
});
