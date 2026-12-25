import '@poppanator/sveltekit-svg/dist/svg.d.ts';

declare global {
	namespace App {
		// interface Error {}
		// interface Locals {}
		// interface PageData {}
		// interface PageState {}
		// interface Platform {}
	}

	/** Public links from environment variables (links.config.ts). */
	const __MICROSOFT_STORE_URL__: string;
	const __SUPPORT_EMAIL__: string;
	const __PORTFOLIO_URL__: string;
}

export {};
