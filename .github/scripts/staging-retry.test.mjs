import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtempSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { retryDelay } from './dependency-retry.mjs';

const url = 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugins-bom/2.3.21/bom.pom';
const summary = (...causes) => ['* What went wrong:', "A problem occurred configuring project ':build-logic'.",
    "> Could not resolve all artifacts for configuration 'classpath'.", ...causes, '', '* Try:'];
const download = (code, host = url) => `         > Could not GET '${host}'. Received status code ${code} from server: Error`;
const rateLimited = summary('   > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21.',
    '      > Could not parse POM https://plugins.gradle.org/m2/org/jetbrains/kotlin/plugin.pom', download(429),
    '> There are 3 more failures with identical causes.');

test('bounded backoff for actual Gradle repository failures, including wrapped POM errors', async () => {
    assert.equal(await retryDelay(rateLimited, 1), 15);
    assert.equal(await retryDelay(rateLimited, 2), 45);
    for (const attempt of [0, 3, 4, NaN, 1.5]) assert.equal(await retryDelay(rateLimited, attempt), null);
    assert.equal(await retryDelay(summary(download(503)), 1), 15);
    assert.equal(await retryDelay(summary(`   > Could not HEAD '${url}'.`, '      > Read timed out'), 1), 15);
});

test('authorization, missing dependencies, uploads, foreign endpoints and mixed failures never retry', async () => {
    const permanent = [
        summary(download(401)), summary(download(403)), summary(download(404)),
        summary(download(503, 'https://repo.arial.su/snapshots/pom')),
        summary(download(503, 'https://repo.maven.apache.org.example.invalid/pom')),
        summary(download(503, 'https://user@repo.maven.apache.org/maven2/pom')),
        summary(download(503).replace('Could not GET', 'Could not PUT')),
        summary('   > Could not find org.example:broken:0.0.0.'),
        summary('   > Read timed out'),
        summary(download(429), '   > Could not find org.example:broken:0.0.0.'),
        [...rateLimited, '* What went wrong:', "Execution failed for task ':compileKotlin'.", '> Compilation error.', '* Try:'],
        ['> Task :test FAILED', download(503), 'BUILD FAILED'],
        [...rateLimited.slice(0, -1), 'x'.repeat(257 * 1024), '* Try:'],
        rateLimited.slice(0, -1)
    ];
    for (const failure of permanent) assert.equal(await retryDelay(failure, 1), null);
});

function stagingFixture(t, failures, failValidation = false) {
    const root = mkdtempSync(join(tmpdir(), 'arc-staging-retry-'));
    t.after(() => rmSync(root, { force: true, recursive: true }));
    const staging = join(root, 'staging');
    mkdirSync(staging);
    writeFileSync(join(root, 'sleep'), '#!/bin/sh\necho "$1" >> delays\n', { mode: 0o755 });
    writeFileSync(join(root, 'gradlew'), `#!/usr/bin/env node
const fs = require('node:fs'), path = require('node:path');
const args = process.argv.slice(2);
fs.appendFileSync('calls', JSON.stringify(args) + '\\n');
const dest = args.find(arg => arg.startsWith('-Dmaven.repo.local=')).split('=')[1];
const attempt = Number(path.basename(dest).split('-')[1]);
if (attempt <= ${failures.length}) {
    fs.writeFileSync(path.join(dest, 'partial'), 'must not enter next attempt');
    console.error(${JSON.stringify(failures)}[attempt - 1]);
    process.exit(23);
}
if (${failValidation}) process.exit(0);
const dir = path.join(dest, 'arc/engine/arc-core/1.0');
fs.mkdirSync(dir, {recursive:true});
fs.writeFileSync(path.join(dest, 'arc-publications.json'), JSON.stringify([{group:'arc.engine',module:'arc-core',version:'1.0'}]));
fs.writeFileSync(path.join(dir,'arc-core-1.0.pom'), '<project/>');
fs.writeFileSync(path.join(dir,'arc-core-1.0.module'), JSON.stringify({component:{group:'arc.engine',version:'1.0'},variants:[]}));
`, { mode: 0o755 });
    const script = fileURLToPath(new URL('./stage-publications.sh', import.meta.url));
    const result = spawnSync('bash', [script, staging, '1.0'], {
        cwd: root, encoding: 'utf8', env: { ...process.env, PATH: `${root}:${process.env.PATH}` }
    });
    const calls = readFileSync(join(root, 'calls'), 'utf8').trim().split('\n').map(line => JSON.parse(line));
    for (const args of calls) assert.deepEqual(args.slice(-2), [':writeArcPublicationManifest', 'publishToMavenLocal']);
    return { root, staging, result, calls };
}

test('retries only local staging in a fresh directory, then validates the successful attempt', t => {
    const { root, staging, result, calls } = stagingFixture(t, [rateLimited.join('\n')]);
    assert.equal(result.status, 0, result.stderr);
    assert.equal(calls.length, 2);
    assert.match(result.stdout, /Validated 1 staged Arc publications/);
    assert.deepEqual(readFileSync(join(root, 'delays'), 'utf8').trim().split('\n'), ['15']);
    assert.ok(readdirSync(join(staging, 'attempt-1')).includes('partial'));
    assert.ok(!readdirSync(join(staging, 'attempt-2')).includes('partial'));
});

test('third transient failure keeps the original exit status without a fourth invocation', t => {
    const { root, result, calls } = stagingFixture(t, Array(3).fill(rateLimited.join('\n')));
    assert.equal(result.status, 23);
    assert.equal(calls.length, 3);
    assert.deepEqual(readFileSync(join(root, 'delays'), 'utf8').trim().split('\n'), ['15', '45']);
});

test('deterministic Gradle and staged-artifact validation errors propagate without retry', t => {
    const compile = stagingFixture(t, [summary('   > Compilation error.').join('\n')]);
    assert.equal(compile.result.status, 23);
    assert.equal(compile.calls.length, 1);
    const invalid = stagingFixture(t, [], true);
    assert.notEqual(invalid.result.status, 0);
    assert.equal(invalid.calls.length, 1);
});
