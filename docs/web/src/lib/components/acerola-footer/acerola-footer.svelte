<script lang="ts">
	import Mail from '@lucide/svelte/icons/mail';
	import { m } from '#lib/paraglide/messages.js';
	import { BRAND_LOGO_URL } from '#lib/constants/site.ts';
</script>

<!-- Same contact and author on every Acerola site (links.config.ts). -->
<footer class="mt-10 bg-mantle">
	<div
		class="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-8 text-sm text-muted-foreground sm:px-6"
	>
		<span class="flex items-center gap-2">
			<img src={BRAND_LOGO_URL} alt="" class="size-6" />
			<span class="font-black tracking-tight text-foreground">Acerola</span>
		</span>
		<span>{m['footer.license']()}</span>
		<div class="flex flex-wrap items-center gap-x-6">
			<a
				href="mailto:{__SUPPORT_EMAIL__}"
				class="inline-flex min-h-11 items-center gap-2 font-semibold transition-colors hover:text-foreground"
			>
				<Mail size={16} aria-hidden="true" />
				{m['footer.support']({ email: __SUPPORT_EMAIL__ })}
			</a>
			<a
				href={__PORTFOLIO_URL__}
				target="_blank"
				rel="noopener"
				class="inline-flex min-h-11 items-center font-semibold transition-colors hover:text-foreground"
			>
				{m['footer.author']()}
			</a>
		</div>
	</div>
</footer>
