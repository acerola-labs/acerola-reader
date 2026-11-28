<script lang="ts">
	import gsap from 'gsap';
	import { DrawSVGPlugin } from 'gsap/DrawSVGPlugin';
	import { onMount } from 'svelte';
	import AcerolaLogo from '../../brand/acerola-logo-foreground.svg?component';

	let {
		ui
	}: {
		/** label: what screen readers hear while the opening plays. */
		ui: { label: string };
	} = $props();

	gsap.registerPlugin(DrawSVGPlugin);

	/** Only the first load of a page: client-side navigation never renders it again. */
	let shown = $state(true);
	let screen = $state<HTMLDivElement>();
	let logo = $state<HTMLDivElement>();

	onMount(() => {
		// Motion only when allowed (acerola-design 8): with reduced motion the content shows at once.
		const mm = gsap.matchMedia();
		mm.add(
			{
				motion: '(prefers-reduced-motion: no-preference)',
				still: '(prefers-reduced-motion: reduce)'
			},
			(context) => {
				if (context.conditions?.still) {
					shown = false;
					return;
				}
				const q = gsap.utils.selector(logo!);
				// Fills, highlights and leaves; the shapes inside <clipPath> are not drawn, so they stay out.
				const fills = q('g > path:not([stroke]), g > ellipse');
				gsap.set(fills, { opacity: 0 });
				gsap.set(logo!, { autoAlpha: 1 });
				gsap.timeline({
					defaults: { ease: 'power2.inOut' },
					onComplete: () => (shown = false)
				})
					// The outlines draw themselves one by one…
					.fromTo(
						q('path[stroke]'),
						{ drawSVG: '0% 0%' },
						{ drawSVG: '0% 100%', duration: 1.1, stagger: 0.1 }
					)
					// …then all the colors come in together: the purple fruit is built from stacked,
					// clipped layers, and one by one they would show its seams.
					.to(fills, { opacity: 1, duration: 0.5 }, '-=0.35')
					// The acerola shrinks away, the screen fades and the content is there.
					.to(
						logo!,
						{ scale: 0.85, autoAlpha: 0, duration: 0.35, ease: 'power2.in' },
						'+=0.25'
					)
					.to(screen!, { autoAlpha: 0, duration: 0.4, ease: 'power2.out' }, '-=0.1');
			}
		);
		return () => mm.revert();
	});
</script>

<svelte:head>
	<!-- Without JavaScript nothing would take the opening screen away, so it never shows. -->
	<noscript>
		<style>
			[data-splash] {
				display: none;
			}
		</style>
	</noscript>
</svelte:head>

{#if shown}
	<!-- Opening screen: in the page's HTML from the start, so the content never shows before it.
	     The logo comes from its .svg file (never SVG in the code), drawn part by part with GSAP. -->
	<div
		bind:this={screen}
		data-splash
		role="status"
		aria-label={ui.label}
		class="fixed inset-0 z-50 grid place-items-center bg-background"
	>
		<div bind:this={logo} class="invisible size-56 sm:size-72">
			<AcerolaLogo class="size-full overflow-visible" aria-hidden="true" />
		</div>
	</div>
{/if}
