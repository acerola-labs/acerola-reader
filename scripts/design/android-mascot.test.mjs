import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const SCRIPT = fileURLToPath(new URL('./android-mascot.mjs', import.meta.url));

let root;
let output;

beforeEach(() => {
	root = mkdtempSync(join(tmpdir(), 'android-mascot-'));
	output = join(root, 'mascot.xml');
});

afterEach(() => rmSync(root, { recursive: true, force: true }));

function convert(body) {
	const input = join(root, 'mascot.svg');
	writeFileSync(input, `<svg viewBox="10 20 100 50">${body}</svg>`);
	return spawnSync(process.execPath, [SCRIPT, input, output], { encoding: 'utf8' });
}

test('converts shapes, groups and the clip, keeping the proportion', () => {
	const result = convert(
		'<clipPath id="c"><path d="M0,0Z"/></clipPath>' +
			'<g transform="translate(1 2) rotate(30)" clip-path="url(#c)">' +
			'<circle cx="5" cy="5" r="2" fill="#abcdef"/></g>' +
			'<path d="M1,1" fill="none" stroke="#123456" stroke-width="3"/>'
	);
	assert.equal(result.status, 0, result.stderr);
	const xml = readFileSync(output, 'utf8');
	assert.match(xml, /android:width="240dp"\s+android:height="120dp"/);
	assert.match(xml, /android:translateX="-10" android:translateY="-20"/);
	assert.match(xml, /<group android:translateX="1" android:translateY="2"><group android:rotation="30"/);
	assert.match(xml, /<clip-path android:pathData="M0,0Z"\/>/);
	assert.match(xml, /android:pathData="M3,5a2,2[^"]*" android:fillColor="#ABCDEF"/);
	assert.match(xml, /android:strokeColor="#123456" android:strokeWidth="3"/);
	assert.equal(xml.match(/<group/g).length, xml.match(/<\/group>/g).length);
});

test('a matrix becomes scale and rotation', () => {
	assert.equal(convert('<g transform="matrix(0 2 -2 0 7 8)"><path d="M0,0"/></g>').status, 0);
	assert.match(readFileSync(output, 'utf8'), /android:scaleX="2" android:scaleY="2" android:rotation="90" android:translateX="7"/);
});

for (const [name, body] of Object.entries({
	'an unknown tag': '<rect width="1"/>',
	'an unknown attribute': '<path d="M0,0" opacity="0.5"/>',
	'a skewed matrix': '<g transform="matrix(1 0 1 1 0 0)"></g>',
	'an unknown clip': '<g clip-path="url(#missing)"></g>'
}))
	test(`fails on ${name} and writes nothing`, () => {
		assert.notEqual(convert(body).status, 0);
		assert.equal(existsSync(output), false);
	});
