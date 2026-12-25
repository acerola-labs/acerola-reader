import nodeAdapter from '@sveltejs/adapter-node';
import type { Adapter } from '@sveltejs/kit';
import * as pagefind from 'pagefind';

/**
 * adapter-node with the search index (Pagefind) of the prerendered pages. adapter-node 6 serves
 * only the files it finds while it adapts, so the index is written with the client files before
 * it runs; written into build/ after the build, it would answer 404.
 */
export function adapter(): Adapter {
	const node = nodeAdapter();

	return {
		...node,
		async adapt(builder) {
			const { index, errors } = await pagefind.createIndex();
			if (!index) throw new Error(`Pagefind: ${errors.join('; ')}`);

			// The pages of each locale; the ones with no prefix only redirect.
			const pages = await index.addDirectory({
				path: `${builder.config.outDir}/output/prerendered/pages`,
				glob: '{pt-br.html,en.html,pt-br/**/*.html,en/**/*.html}'
			});
			const written = await index.writeFiles({
				outputPath: `${builder.getClientDirectory()}/pagefind`
			});
			await pagefind.close();

			const failures = [...pages.errors, ...written.errors];
			if (failures.length > 0) throw new Error(`Pagefind: ${failures.join('; ')}`);
			if (pages.page_count === 0) throw new Error('Pagefind: no page to index');
			builder.log.minor(`Pagefind: ${pages.page_count} pages indexed`);

			await node.adapt(builder);
		}
	};
}
