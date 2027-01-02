import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const SCRIPT = fileURLToPath(new URL('./release-notes.mjs', import.meta.url));
const NOTES = '# Notas\n\n## 1.10.0 · data\n\nDez.\n\n## 1.1.0\r\n\r\nUm.\r\n\r\n### Detalhe\r\n- item\r\n\n## 1.0.0\n\nPrimeira.\n';

let root;
let file;

const run = (...args) => spawnSync(process.execPath, [SCRIPT, ...args], { cwd: root, encoding: 'utf8' });

before(() => {
	root = mkdtempSync(join(tmpdir(), 'release-notes-'));
	file = join(root, 'RELEASE.md');
	writeFileSync(file, NOTES);
});

after(() => rmSync(root, { recursive: true, force: true }));

test('prints only the section of the version', () => {
	assert.equal(run('1.1.0', file).stdout, 'Um.\n\n### Detalhe\n- item\n');
});

test('ignores what comes after the number in the heading', () => {
	assert.equal(run('1.10.0', file).stdout, 'Dez.\n');
});

test('reads the last section up to the end, from RELEASE.md by default', () => {
	assert.equal(run('1.0.0').stdout, 'Primeira.\n');
});

test('fails when the version has no section', () => {
	const result = run('2.0.0', file);
	assert.equal(result.status, 1);
	assert.match(result.stderr, /não tem a seção "## 2\.0\.0"/);
});

test('the dot is literal: 1.1.0 never matches 1x1x0', () => {
	writeFileSync(join(root, 'other.md'), '## 1x1x0\n\nErrada.\n');
	assert.equal(run('1.1.0', join(root, 'other.md')).status, 1);
});

test('fails without a version', () => {
	assert.equal(run().status, 1);
});
