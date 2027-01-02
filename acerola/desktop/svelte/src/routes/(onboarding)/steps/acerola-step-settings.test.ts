import { render, screen, waitFor } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LIBRARY_COMMANDS } from '#lib/contracts/library/library.commands.ts';
import { m } from '#lib/paraglide/messages.js';
import AcerolaStepSettings from './acerola-step-settings.svelte';

const { mockInvoke, mockStore } = vi.hoisted(() => ({
	mockInvoke: vi.fn(),
	mockStore: { reload: vi.fn(), get: vi.fn(), set: vi.fn(), save: vi.fn() }
}));

vi.mock('@tauri-apps/api/core', () => ({ invoke: mockInvoke }));
vi.mock('@tauri-apps/plugin-store', () => ({ load: () => Promise.resolve(mockStore) }));
vi.mock('svelte-sonner', () => ({ toast: { success: vi.fn() } }));

const next = () => screen.getByRole('button', { name: m['onboarding.next']() });

describe('AcerolaStepSettings', () => {
	beforeEach(() => {
		vi.resetAllMocks();
	});

	it('blocks the next step until a folder is chosen', () => {
		render(AcerolaStepSettings, { props: { onNext: vi.fn(), onPrev: vi.fn() } });

		expect(next()).toBeDisabled();
		expect(
			screen.getByRole('button', { name: m['onboarding.settings.folder.select']() })
		).toBeInTheDocument();
	});

	it('goes back', async () => {
		const onPrev = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepSettings, { props: { onNext: vi.fn(), onPrev } });

		await user.click(screen.getByRole('button', { name: m['onboarding.back']() }));

		expect(onPrev).toHaveBeenCalledOnce();
	});

	it('saves the chosen folder, shows it and unlocks the next step', async () => {
		mockInvoke.mockResolvedValue('C:/comics');
		const onNext = vi.fn();
		const user = userEvent.setup();
		render(AcerolaStepSettings, { props: { onNext, onPrev: vi.fn() } });

		await user.click(
			screen.getByRole('button', { name: m['onboarding.settings.folder.select']() })
		);

		expect(await screen.findByRole('button', { name: 'C:/comics' })).toBeInTheDocument();
		expect(mockInvoke).toHaveBeenCalledWith(LIBRARY_COMMANDS.selectFolder);
		expect(mockStore.save).toHaveBeenCalled();
		expect(screen.getByText(m['onboarding.settings.folder.selected']())).toBeInTheDocument();

		await waitFor(() => expect(next()).toBeEnabled());
		await user.click(next());
		expect(onNext).toHaveBeenCalledOnce();
	});
});
