import assert from 'node:assert/strict';
import { test } from 'node:test';
import { checkMessage } from './commit-msg.mjs';

const scopes = ['desktop', 'android'];

test('accepts a message in the standard', () => {
	assert.deepEqual(checkMessage('[feat](desktop): Capa do outro aparelho', scopes), []);
});

test('reads the first line that is not a git comment', () => {
	assert.deepEqual(checkMessage('\n# comment\n[fix](android): Capa some\n\nbody.', scopes), []);
});

test('refuses an empty message', () => {
	assert.deepEqual(checkMessage('\n# only a comment\n', scopes), ['mensagem vazia']);
});

test('refuses a header outside the format', () => {
	for (const header of ['feat: Capa', '[feat] Capa', '[feat](desktop,android): Capa', '[feat](desktop):Capa'])
		assert.match(checkMessage(header, scopes)[0], /formato inválido/, header);
});

test('reports every broken rule at once', () => {
	const errors = checkMessage('[feature](server): capa nova.', scopes);
	assert.equal(errors.length, 4);
	assert.match(errors[0], /tipo "feature"/);
	assert.match(errors[1], /local "server"/);
	assert.match(errors[2], /ponto/);
	assert.match(errors[3], /maiúscula/);
});

test('accepts any scope when the project lists none', () => {
	assert.deepEqual(checkMessage('[chore](anything): Limpeza', []), []);
});

test('limits the header to 100 characters', () => {
	const header = (length) => '[fix](desktop): '.padEnd(length, 'A');
	assert.deepEqual(checkMessage(header(100), scopes), []);
	assert.match(checkMessage(header(101), scopes)[0], /101 caracteres/);
});
