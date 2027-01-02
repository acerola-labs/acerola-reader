import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { chmodSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { delimiter, join } from 'node:path';
import { afterEach, beforeEach, test } from 'node:test';
import { fileURLToPath } from 'node:url';

const SETUP = fileURLToPath(new URL('./setup-git.mjs', import.meta.url));

let root;
let repo;
let env;

const git = (...args) => execFileSync('git', args, { cwd: repo, env, encoding: 'utf8' }).trim();
const setup = (cwd = repo) => spawnSync(process.execPath, [SETUP], { cwd, env, encoding: 'utf8' });

/** Puts a fake lefthook first on the PATH, so the test never touches the real one. */
function fakeLefthook(exitCode) {
	const bin = join(root, 'bin');
	mkdirSync(bin, { recursive: true });
	writeFileSync(join(bin, 'lefthook'), `#!/bin/sh\nexit ${exitCode}\n`);
	writeFileSync(join(bin, 'lefthook.cmd'), `@exit /b ${exitCode}\r\n`);
	chmodSync(join(bin, 'lefthook'), 0o755);
	const key = Object.keys(env).find((name) => name.toUpperCase() === 'PATH');
	env[key] = `${bin}${delimiter}${env[key]}`;
}

beforeEach(() => {
	root = mkdtempSync(join(tmpdir(), 'setup-git-'));
	repo = join(root, 'repo');
	writeFileSync(join(root, 'gitconfig'), '');
	env = { ...process.env, GIT_CONFIG_GLOBAL: join(root, 'gitconfig'), GIT_CONFIG_NOSYSTEM: '1' };
	for (const key of ['GIT_DIR', 'GIT_WORK_TREE', 'GIT_INDEX_FILE']) delete env[key];
	execFileSync('git', ['init', '-q', repo], { env });
});

afterEach(() => rmSync(root, { recursive: true, force: true }));

test('writes the Git-Flow names, the commit template and an absolute hooks path', () => {
	fakeLefthook(0);
	const result = setup();
	assert.equal(result.status, 0, result.stderr);
	assert.equal(git('config', '--local', 'gitflow.branch.develop'), 'develop');
	assert.equal(git('config', '--local', 'gitflow.prefix.feature'), 'feature/');
	assert.equal(git('config', '--local', 'commit.template'), '.gitmessage');
	assert.match(git('config', '--local', 'core.hooksPath'), /^(\/|[A-Za-z]:).*\/\.git\/hooks$/);
});

test('never overwrites what the person already set', () => {
	fakeLefthook(0);
	git('config', '--local', 'gitflow.branch.develop', 'dev');
	git('config', '--local', 'core.hooksPath', 'my-hooks');
	setup();
	assert.equal(git('config', '--local', 'gitflow.branch.develop'), 'dev');
	assert.equal(git('config', '--local', 'core.hooksPath'), 'my-hooks');
});

test('fails and says so when lefthook does not install', () => {
	fakeLefthook(1);
	const result = setup();
	assert.equal(result.status, 1);
	assert.match(result.stdout, /Instale o lefthook/);
	assert.equal(git('config', '--local', 'gitflow.branch.master'), 'main');
});

test('does nothing outside a repository', () => {
	fakeLefthook(1);
	env.GIT_CEILING_DIRECTORIES = root;
	assert.equal(setup(root).status, 0);
});
