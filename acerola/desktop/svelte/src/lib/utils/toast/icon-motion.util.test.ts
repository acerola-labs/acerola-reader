import { beforeEach, describe, expect, it, vi } from 'vitest';
import { toastIconEnter, type ToastIconVariant } from './icon-motion.util';

const { fromTo, revert } = vi.hoisted(() => ({ fromTo: vi.fn(), revert: vi.fn() }));

vi.mock('gsap', () => ({
	default: {
		fromTo,
		context: (run: () => void) => {
			run();
			return { revert };
		}
	}
}));

function enter(variant: ToastIconVariant) {
	const node = document.createElement('span');
	const action = toastIconEnter(node, variant) as { destroy: () => void };
	return { node, action };
}

describe('toastIconEnter', () => {
	beforeEach(() => {
		vi.clearAllMocks();
	});

	it.each(['success', 'error', 'warning', 'info'] as const)(
		'adds a burst ring for %s and removes it when the burst ends',
		(variant) => {
			const { node } = enter(variant);

			const ring = node.firstElementChild!;
			expect(ring).toHaveClass('absolute', 'rounded-full');
			expect(fromTo).toHaveBeenCalledWith(node, expect.anything(), expect.anything());

			const burst = fromTo.mock.calls.find(([target]) => target === ring)!;
			burst[2].onComplete();
			expect(node.children).toHaveLength(0);
		}
	);

	it('shakes the error icon after it enters', () => {
		const { node } = enter('error');
		const entrance = fromTo.mock.calls.find(([target]) => target === node)!;

		entrance[2].onComplete();

		expect(fromTo).toHaveBeenLastCalledWith(node, { x: -4 }, expect.objectContaining({ x: 0 }));
	});

	it('only fades in while loading', () => {
		const { node } = enter('loading');

		expect(node.children).toHaveLength(0);
		expect(fromTo).toHaveBeenCalledExactlyOnceWith(
			node,
			{ opacity: 0 },
			{ opacity: 1, duration: 0.2 }
		);
	});

	it('reverts the animations when destroyed', () => {
		const { action } = enter('success');

		action.destroy();

		expect(revert).toHaveBeenCalledOnce();
	});
});
