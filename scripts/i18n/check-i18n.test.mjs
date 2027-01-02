import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, test } from 'node:test';
import { checkFolder, flatten } from './check-i18n.mjs';

let folder;

const save = (locale, messages) => writeFileSync(join(folder, `${locale}.json`), JSON.stringify(messages));
const problems = () => checkFolder(folder).map(({ key, message }) => `${key}: ${message}`);

beforeEach(() => {
	folder = mkdtempSync(join(tmpdir(), 'check-i18n-'));
});

afterEach(() => rmSync(folder, { recursive: true, force: true }));

test('flattens nested keys and skips $schema', () => {
	assert.deepEqual(flatten({ $schema: 'x', search: { empty: 'a', input: { hint: 'b' } } }), [
		[['search', 'empty'], 'a'],
		[['search', 'input', 'hint'], 'b']
	]);
});

test('accepts locales with the same nested keys', () => {
	save('pt-br', { search: { emptyState: 'Nada' } });
	save('en', { search: { emptyState: 'Nothing' } });
	assert.deepEqual(problems(), []);
});

test('refuses _ and - gluing contexts', () => {
	save('pt-br', { search_empty: 'Nada', search: { 'empty-state': 'Nada' } });
	const found = problems();
	assert.equal(found.length, 2);
	assert.match(found[0], /^search_empty: segmento "search_empty"/);
	assert.match(found[1], /^search\.empty-state: segmento "empty-state"/);
});

test('refuses an empty value', () => {
	save('pt-br', { title: '  ' });
	assert.match(problems()[0], /valor vazio/);
});

test('reports missing and extra keys against the base locale', () => {
	save('pt-br', { one: 'Um', two: 'Dois' });
	save('en', { one: 'One', three: 'Three' });
	assert.deepEqual(problems(), ['two: falta (existe em pt-br)', 'three: sobra (não existe em pt-br)']);
});

test('reports a folder without the base locale', () => {
	save('en', { one: 'One' });
	assert.deepEqual(problems(), ['-: idioma base não encontrado']);
});
