import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const GUARD = fileURLToPath(new URL('./branch-guard.sh', import.meta.url)).replaceAll('\\', '/');
const SHELL = process.env.ACEROLA_SH ?? 'sh';
const ZERO = '0'.repeat(40);

let root;
let repo;
let worktree;
let env;

const git = (cwd, ...args) => execFileSync('git', args, { cwd, env, encoding: 'utf8' }).trim();
const guard = (cwd, action, input = '') => spawnSync(SHELL, [GUARD, action], { cwd, env, input, encoding: 'utf8' });

before(() => {
	root = mkdtempSync(join(tmpdir(), 'branch-guard-'));
	repo = join(root, 'repo');
	worktree = join(root, 'worktree');
	writeFileSync(join(root, 'gitconfig'), '[user]\n\tname = Test\n\temail = test@example.com\n');
	env = { ...process.env, GIT_CONFIG_GLOBAL: join(root, 'gitconfig'), GIT_CONFIG_NOSYSTEM: '1' };
	// A hook running these tests would leak its own repository into the children.
	for (const key of ['GIT_DIR', 'GIT_WORK_TREE', 'GIT_INDEX_FILE']) delete env[key];
	git(root, 'init', '-q', '-b', 'develop', repo);
	git(repo, 'commit', '-q', '--allow-empty', '-m', 'first');
	git(repo, 'worktree', 'add', '-q', worktree, '-b', 'feature/one');
});

after(() => rmSync(root, { recursive: true, force: true }));

test('refuses a commit on a protected branch', () => {
	const result = guard(repo, 'commit');
	assert.equal(result.status, 1);
	assert.match(result.stderr, /"develop" é protegida/);
});

test('refuses a commit in the main folder even on a feature branch', () => {
	git(repo, 'checkout', '-q', '-b', 'feature/two');
	try {
		const result = guard(repo, 'commit');
		assert.equal(result.status, 1);
		assert.match(result.stderr, /pasta principal/);
	} finally {
		git(repo, 'checkout', '-q', 'develop');
	}
});

test('allows a commit in a worktree', () => {
	assert.equal(guard(worktree, 'commit').status, 0);
});

test('refuses a local merge only on a protected branch', () => {
	assert.equal(guard(repo, 'merge').status, 1);
	assert.equal(guard(worktree, 'merge').status, 0);
});

test('refuses a push to main and develop, allows a feature branch', () => {
	const sha = git(repo, 'rev-parse', 'HEAD');
	const push = (ref) => guard(worktree, 'push', `refs/heads/x ${sha} ${ref} ${'1'.repeat(40)}\n`).status;
	assert.equal(push('refs/heads/main'), 1);
	assert.equal(push('refs/heads/develop'), 1);
	assert.equal(push('refs/heads/feature/one'), 0);
});

test('allows creating a protected branch on a new remote and deleting a ref', () => {
	const sha = git(repo, 'rev-parse', 'HEAD');
	assert.equal(guard(worktree, 'push', `refs/heads/main ${sha} refs/heads/main ${ZERO}\n`).status, 0);
	assert.equal(guard(worktree, 'push', `(delete) ${ZERO} refs/heads/old ${sha}\n`).status, 0);
});

test('checks the message of an annotated tag', () => {
	const push = (tag, message) => {
		git(repo, 'tag', '-a', tag, '-m', message);
		const sha = git(repo, 'rev-parse', `refs/tags/${tag}`);
		return guard(worktree, 'push', `refs/tags/${tag} ${sha} refs/tags/${tag} ${ZERO}\n`).status;
	};
	assert.equal(push('desktop/prod/v1.2.3', 'Versão 1.2.3: capas mais rápidas'), 0);
	assert.equal(push('v1.2.4', 'Versão 1.2.3: número de outra versão'), 1);
	assert.equal(push('v1.2.5', '[merge](desktop): Versão 1.2.5'), 1);
	assert.equal(push('v1.2', 'Versão 1.2: faltou um número'), 1);
});

test('refuses a lightweight tag', () => {
	git(repo, 'tag', 'v9.9.9');
	const sha = git(repo, 'rev-parse', 'v9.9.9');
	const result = guard(worktree, 'push', `refs/tags/v9.9.9 ${sha} refs/tags/v9.9.9 ${ZERO}\n`);
	assert.equal(result.status, 1);
	assert.match(result.stderr, /leve, sem mensagem/);
});

test('the administrator is free of the guard', () => {
	git(repo, 'config', 'project.admin', 'true');
	try {
		assert.equal(guard(repo, 'commit').status, 0);
	} finally {
		git(repo, 'config', '--unset', 'project.admin');
	}
});
