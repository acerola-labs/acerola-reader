import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { copyFileSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const THEME = 'acerola/android/ui/src/main/java/br/acerola/comic/common/ux/theme';

let root;
let script;

// The script writes inside its own repository: running a copy keeps the real theme untouched.
beforeEach(() => {
	root = mkdtempSync(join(tmpdir(), 'android-theme-'));
	mkdirSync(join(root, 'scripts/design'), { recursive: true });
	mkdirSync(join(root, THEME), { recursive: true });
	script = join(root, 'scripts/design/android-theme.mjs');
	copyFileSync(fileURLToPath(new URL('./android-theme.mjs', import.meta.url)), script);
});

afterEach(() => rmSync(root, { recursive: true, force: true }));

const tokens = (changes = {}) => ({
	dark: { 'color-scheme': 'dark', primary: '#aabbcc', 'primary-soft': 'var(--primary)' },
	light: { 'color-scheme': 'light', primary: '#112233' },
	shared: {
		scrim: '#000000',
		'on-scrim': '#ffffff',
		'radius-sheet': '32px',
		'radius-inner': '1rem',
		'radius-full': '9999px',
		'control-height': '2.75rem'
	},
	...changes
});

function generate(source) {
	const input = join(root, 'tokens.json');
	writeFileSync(input, JSON.stringify(source));
	return spawnSync(process.execPath, [script, input], { encoding: 'utf8' });
}

test('writes both palettes, resolving var() in its own mode', () => {
	const result = generate(tokens());
	assert.equal(result.status, 0, result.stderr);
	const colors = readFileSync(join(root, THEME, 'AcerolaColors.kt'), 'utf8');
	assert.match(colors, /object Dark \{\n\s+val Primary = Color\(0xFFAABBCC\)\n\s+val PrimarySoft = Color\(0xFFAABBCC\)/);
	assert.match(colors, /object Light \{\n\s+val Primary = Color\(0xFF112233\)/);
	assert.match(colors, /val OnScrim = Color\(0xFFFFFFFF\)/);
	assert.doesNotMatch(colors, /ColorScheme/);
});

test('converts px and rem to dp', () => {
	generate(tokens());
	const shape = readFileSync(join(root, THEME, 'Shape.kt'), 'utf8');
	assert.match(shape, /val Sheet = RoundedCornerShape\(32\.dp\)/);
	assert.match(shape, /val Inner = RoundedCornerShape\(16\.dp\)/);
	assert.match(shape, /val Full = CircleShape/);
	assert.match(shape, /val ControlHeight = 44\.dp/);
});

test('fails on a color it does not understand', () => {
	const result = generate(tokens({ light: { primary: 'tomato' } }));
	assert.notEqual(result.status, 0);
	assert.match(result.stderr, /cor inválida em primary/);
});
