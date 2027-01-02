import { render, screen, waitFor } from '@testing-library/svelte';
import { userEvent } from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CONTEXT_KEYS } from '#lib/constants/context-keys.ts';
import { NETWORK_COMMANDS } from '#lib/contracts/network/network.commands.ts';
import { NETWORK_EVENTS } from '#lib/contracts/network/network.events.ts';
import { m } from '#lib/paraglide/messages.js';
import NetworkPage from '../+page.svelte';

const { mockInvoke, mockListen, mockToast } = vi.hoisted(() => ({
	mockInvoke: vi.fn(),
	mockListen: vi.fn(),
	mockToast: { success: vi.fn(), error: vi.fn(), loading: vi.fn() }
}));

vi.mock('@tauri-apps/api/core', () => ({
	invoke: (cmd: string, args: unknown) => mockInvoke(cmd, args),
	convertFileSrc: (path: string) => `asset://${path}`
}));
vi.mock('@tauri-apps/api/event', () => ({ listen: mockListen }));
vi.mock('@tauri-apps/plugin-store', () => ({
	load: () =>
		Promise.resolve({
			get: () => Promise.resolve(undefined),
			set: () => Promise.resolve(),
			save: () => Promise.resolve()
		})
}));
vi.mock('@tauri-apps/plugin-log', () => ({ error: vi.fn() }));
vi.mock('svelte-sonner', () => ({ toast: mockToast }));

const peer = { peerId: 'peer-1', deviceName: 'Tablet', addrs: [1, 2] };

function setupInvoke(overrides: Record<string, unknown> = {}) {
	const values: Record<string, unknown> = {
		[NETWORK_COMMANDS.getSecurityStatus]: false,
		[NETWORK_COMMANDS.getLocalId]: 'local-id',
		[NETWORK_COMMANDS.getLocalDeviceInfo]: { name: 'Notebook' },
		[NETWORK_COMMANDS.getRelayInfo]: {
			useIrohPublicNetwork: false,
			customRelayUrls: [],
			hasIrohServicesTicket: false
		},
		[NETWORK_COMMANDS.getPairedPeers]: [peer],
		...overrides
	};
	mockInvoke.mockImplementation((cmd: string) => Promise.resolve(values[cmd]));
}

function renderPage(overrides: Record<string, unknown> = {}) {
	const sync = {
		log: [],
		isSyncing: () => false,
		lastSyncedAt: () => undefined,
		syncHistory: vi.fn().mockResolvedValue(undefined),
		syncFiles: vi.fn().mockResolvedValue(undefined),
		syncAll: vi.fn().mockResolvedValue(undefined),
		syncComic: vi.fn().mockResolvedValue(undefined),
		refreshLog: vi.fn().mockResolvedValue(undefined),
		clearLog: vi.fn().mockResolvedValue(undefined),
		...overrides
	};
	render(NetworkPage, { context: new Map([[CONTEXT_KEYS.networkSync, sync]]) });
	return sync;
}

const button = (name: string) => screen.getByRole('button', { name });

/** Opens the menu of the paired peer and returns the entry with this label. */
async function peerMenuEntry(user: ReturnType<typeof userEvent.setup>, label: string) {
	const more = await screen.findByText(m['pages.network.peers.moreActions']());
	await user.click(more);
	return (await screen.findByText(label)).closest('button')!;
}

describe('network +page', () => {
	beforeEach(() => {
		vi.resetAllMocks();
		setupInvoke();
		mockListen.mockResolvedValue(vi.fn());
	});

	it('shows no keyring warning when the keyring works', async () => {
		renderPage();

		await screen.findByText('Notebook');
		expect(screen.queryByRole('alert')).not.toBeInTheDocument();
	});

	it('warns about a missing keyring until dismissed', async () => {
		setupInvoke({ [NETWORK_COMMANDS.getSecurityStatus]: true });
		const user = userEvent.setup();
		renderPage();

		expect(await screen.findByRole('alert')).toHaveTextContent(
			m['pages.network.keyringUnavailable']()
		);
		await user.click(button(m['pages.network.dismiss']()));

		expect(screen.queryByRole('alert')).not.toBeInTheDocument();
	});

	it('also warns when the backend reports the keyring after mount', async () => {
		renderPage();
		await waitFor(() =>
			expect(mockListen).toHaveBeenCalledWith(
				NETWORK_EVENTS.keyringUnavailable,
				expect.any(Function)
			)
		);

		const [, handler] = mockListen.mock.calls.find(
			([name]) => name === NETWORK_EVENTS.keyringUnavailable
		)!;
		handler();

		expect(await screen.findByRole('alert')).toBeInTheDocument();
	});

	it('syncs everything with a paired device using its known address', async () => {
		const user = userEvent.setup();
		const sync = renderPage();
		await screen.findByText('Tablet');

		await user.click(button(m['pages.network.peers.syncAll']()));

		expect(sync.syncAll).toHaveBeenCalledWith('peer-1', [1, 2]);
	});

	it('shows a toast when a sync cannot start', async () => {
		const user = userEvent.setup();
		renderPage({ syncAll: vi.fn().mockRejectedValue('unreachable') });
		await screen.findByText('Tablet');

		await user.click(button(m['pages.network.peers.syncAll']()));

		await waitFor(() => expect(mockToast.error).toHaveBeenCalledWith('unreachable'));
	});

	it.each([
		['history', m['pages.network.peers.syncHistory'], 'syncHistory'],
		['files', m['pages.network.peers.syncFiles'], 'syncFiles']
	] as const)('syncs only the %s from the peer menu', async (_name, label, method) => {
		const user = userEvent.setup();
		const sync = renderPage();

		await user.click(await peerMenuEntry(user, label()));

		expect(sync[method]).toHaveBeenCalledWith('peer-1', [1, 2]);
	});

	it('queries the remote library from the peer menu', async () => {
		const user = userEvent.setup();
		renderPage();

		await user.click(await peerMenuEntry(user, m['pages.network.peers.browseLibrary']()));

		expect(mockInvoke).toHaveBeenCalledWith(NETWORK_COMMANDS.queryRemoteLibrary, {
			peerId: 'peer-1',
			addrs: [1, 2]
		});
		expect(
			await screen.findByText(m['pages.network.remoteLibrary.title']())
		).toBeInTheDocument();
	});

	it('removes a paired device only after confirmation', async () => {
		const user = userEvent.setup();
		renderPage();

		await user.click(await peerMenuEntry(user, m['pages.network.peers.remove']()));
		expect(mockInvoke).not.toHaveBeenCalledWith(
			NETWORK_COMMANDS.removePairedPeer,
			expect.anything()
		);

		await user.click(
			await screen.findByRole('button', {
				name: m['pages.network.peers.removeConfirm.confirm']()
			})
		);

		expect(mockInvoke).toHaveBeenCalledWith(NETWORK_COMMANDS.removePairedPeer, {
			peerId: 'peer-1'
		});
	});

	it('refreshes the transfers log and reports a failure', async () => {
		const user = userEvent.setup();
		const sync = renderPage({ refreshLog: vi.fn().mockRejectedValue('db locked') });

		await user.click(button(m['pages.network.transfers.refresh']()));

		expect(sync.refreshLog).toHaveBeenCalledOnce();
		await waitFor(() => expect(mockToast.error).toHaveBeenCalledWith('db locked'));
	});
});
