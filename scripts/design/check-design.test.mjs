import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { checkSource, isExempt } from './check-design.mjs';

const SCRIPT = fileURLToPath(new URL('./check-design.mjs', import.meta.url));
const rules = (source) => checkSource(source).map((problem) => problem.rule);

test('accepts tokens', () => {
	assert.deepEqual(
		rules(
			'<div class="bg-primary text-success rounded-card shadow-lift font-sans border-border">\ncolor: var(--primary);\n<a href="#downloads">'
		),
		[]
	);
});

const refused = {
	'hex-color': 'color: #ff0000;',
	'color-function': 'color: rgb(1 2 3);',
	'tailwind-palette': '<p class="bg-emerald-500">',
	'arbitrary-color': '<p class="bg-[color:red]">',
	'colored-border': '<p class="border-primary">',
	radius: '<p class="rounded-lg">',
	shadow: '<p class="shadow-md">',
	font: 'font-family: Arial;',
	'display-in-control': '<button class="font-display">',
	important: 'color: inherit !important;'
};

for (const [rule, source] of Object.entries(refused))
	test(`refuses ${rule}`, () => assert.ok(rules(source).includes(rule), JSON.stringify(rules(source))));

test('reports the line and skips one with design-allow', () => {
	const source = 'ok\n<p class="rounded-lg">\n<p class="rounded-lg"> <!-- design-allow: reason -->';
	assert.deepEqual(
		checkSource(source).map((problem) => problem.line),
		[2]
	);
});

test('tests and the theme are exempt, screens are not', () => {
	assert.equal(isExempt(join('src', 'theme', 'tokens.css')), true);
	assert.equal(isExempt('src/lib/card.test.ts'), true);
	assert.equal(isExempt('src/routes/+page.svelte'), false);
});

test('the hook ignores broken input and files outside the scan folders', () => {
	for (const input of ['not json', JSON.stringify({ tool_input: { file_path: join('scripts', 'x.ts') } })])
		assert.equal(spawnSync(process.execPath, [SCRIPT, '--hook'], { input }).status, 0);
});
