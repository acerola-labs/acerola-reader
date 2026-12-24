import { defineEnvVars } from '@sveltejs/kit/env';

// Every one is optional: without them the site builds and runs, and the APK routes behave as if no
// bucket were configured (lib/server/r2.ts).
const optional = (value: string | undefined) => value;

export const variables = defineEnvVars({
	R2_ENDPOINT: { schema: optional, description: 'S3 endpoint of the R2 account of the APKs' },
	R2_BUCKET: { schema: optional, description: 'R2 bucket the APKs are in' },
	R2_ACCESS_KEY_ID: { schema: optional, description: 'R2 API token scoped to the bucket' },
	R2_SECRET_ACCESS_KEY: { schema: optional, description: 'Secret of the R2 API token' }
});
