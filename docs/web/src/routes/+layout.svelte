<script lang="ts">
	import '../theme/layout.css';
	import AcerolaFooter from '#lib/components/acerola-footer/acerola-footer.svelte';
	import AcerolaMobileNav from '#lib/components/acerola-mobile-nav/acerola-mobile-nav.svelte';
	import AcerolaScrollProgress from '#lib/components/acerola-scroll-progress/acerola-scroll-progress.svelte';
	import AcerolaSplash from '#lib/components/acerola-splash/acerola-splash.svelte';
	import AcerolaSearchDialog from '#lib/components/acerola-search-dialog/acerola-search-dialog.svelte';
	import AcerolaTopNav from '#lib/components/acerola-top-nav/acerola-top-nav.svelte';
	import {
		BRAND_TOUCH_ICON_URL,
		GITHUB_URL,
		OG_IMAGE_URL,
		SITE_URL
	} from '#lib/constants/site.ts';
	import { getSidebar } from '#lib/content/docs.ts';
	import { m } from '#lib/paraglide/messages.js';
	import { deLocalizeHref, getLocale, localizeHref, locales } from '#lib/paraglide/runtime.js';
	import { page } from '$app/state';
	import type { Snippet } from 'svelte';

	let { children }: { children: Snippet } = $props();

	let searchOpen = $state(false);
	let mobileNavOpen = $state(false);

	const groups = $derived(getSidebar(getLocale()));
	const activeSlug = $derived(page.url.pathname.split('/docs/')[1] ?? '');
	/** The page without the locale prefix, for the hreflang links. */
	const path = $derived(deLocalizeHref(page.url.pathname));

	const jsonLd = $derived({
		'@context': 'https://schema.org',
		'@graph': [
			{
				'@type': 'WebSite',
				'@id': `${SITE_URL}/#website`,
				url: SITE_URL,
				name: m['site.name'](),
				description: m['site.description'](),
				inLanguage: locales.map((locale) => (locale === 'pt-br' ? 'pt-BR' : 'en-US'))
			},
			{
				'@type': 'SoftwareApplication',
				'@id': `${SITE_URL}/#software`,
				name: 'Acerola',
				applicationCategory: 'MultimediaApplication',
				operatingSystem: 'Android, Windows, macOS, Linux',
				description: m['site.description'](),
				url: SITE_URL,
				codeRepository: GITHUB_URL,
				license: 'https://www.mozilla.org/en-US/MPL/2.0/',
				isPartOf: { '@id': `${SITE_URL}/#website` }
			},
			{
				'@type': 'WebPage',
				'@id': page.url.href,
				url: page.url.href,
				name: m['site.name'](),
				isPartOf: { '@id': `${SITE_URL}/#website` },
				about: { '@id': `${SITE_URL}/#software` }
			}
		]
	});

	// Svelte's compiler scans the whole file for script-tag boundaries as plain
	// text before it understands JS string context, so the tag markup can't be
	// written as a literal anywhere in this block, even split across a template
	// literal or tucked in a comment — it has to be built from separate pieces
	// that never form the literal substring. This goes through {@html} (not a
	// `use:` action) so the tag is actually present in the server-rendered HTML;
	// a `use:` action only runs client-side, leaving it empty for crawlers that
	// don't execute JS (GPTBot, ClaudeBot, PerplexityBot). The payload also has
	// its opening angle brackets escaped so no value can prematurely close the tag.
	const TAG_OPEN = ['<', 'script type="application/ld+json">'].join('');
	const TAG_CLOSE = ['<', '/', 'script>'].join('');
	const jsonLdScript = $derived(
		TAG_OPEN + JSON.stringify(jsonLd).replace(/</g, '\\u003c') + TAG_CLOSE
	);
</script>

<svelte:head>
	<!-- Core SEO Meta Tags -->
	<meta name="description" content={m['site.description']()} />
	<meta name="keywords" content={m['site.keywords']()} />
	<meta name="author" content="Vinícius GPL" />
	<meta name="robots" content="index, follow" />
	<!-- The meta takes a literal color: it is the dark --background token. -->
	<meta name="theme-color" content="#11111a" /><!-- design-allow: literal -->

	<!-- Canonical & Multilingual Alternate Links -->
	<link rel="canonical" href={page.url.href} />
	{#each locales as loc (loc)}
		<link
			rel="alternate"
			hreflang={loc}
			href="{SITE_URL}{localizeHref(path, { locale: loc })}"
		/>
	{/each}
	<!-- The path with no prefix follows the visitor's acerola-locale cookie. -->
	<link rel="alternate" hreflang="x-default" href="{SITE_URL}{path}" />

	<!-- Open Graph Meta Tags -->
	<meta property="og:site_name" content={m['site.name']()} />
	<meta property="og:title" content={m['site.og.title']()} />
	<meta property="og:description" content={m['site.og.description']()} />
	<meta property="og:type" content="website" />
	<meta property="og:url" content={page.url.href} />
	<meta property="og:locale" content={getLocale() === 'pt-br' ? 'pt_BR' : 'en_US'} />
	<link rel="apple-touch-icon" href={BRAND_TOUCH_ICON_URL} />
	<meta property="og:image" content={OG_IMAGE_URL} />
	<meta property="og:image:type" content="image/png" />
	<meta property="og:image:width" content="1200" />
	<meta property="og:image:height" content="630" />
	<meta property="og:image:alt" content={m['site.og.imageAlt']()} />

	<!-- Twitter Card Meta Tags -->
	<meta name="twitter:card" content="summary_large_image" />
	<meta name="twitter:title" content={m['site.og.title']()} />
	<meta name="twitter:description" content={m['site.og.description']()} />
	<meta name="twitter:image" content={OG_IMAGE_URL} />
	<meta name="twitter:image:alt" content={m['site.og.imageAlt']()} />

	<!-- JSON-LD Structured Data for Google & AI Engines. -->
	{@html jsonLdScript}
</svelte:head>

<!-- Opening of the app: the acerola is drawn in the middle, then the content comes in. -->
<AcerolaSplash ui={{ label: m['splash.label']() }} />

{#if page.error}
	<!-- Acerola standard: only the error on screen, no navigation; its two actions are the way out. -->
	{@render children()}
{:else}
	<AcerolaScrollProgress />
	<AcerolaTopNav
		onOpenSearch={() => (searchOpen = true)}
		onOpenMobileNav={() => (mobileNavOpen = true)}
	/>
	<AcerolaSearchDialog bind:open={searchOpen} />
	<AcerolaMobileNav bind:open={mobileNavOpen} {groups} {activeSlug} />

	{@render children()}

	<AcerolaFooter />
{/if}
