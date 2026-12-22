import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const sourceCheck = fileURLToPath(new URL('./verify-sources.sh', import.meta.url));
const transient = `* What went wrong:
Error resolving plugin [id: 'org.gradle.toolchains.foojay-resolver-convention']
> Could not resolve all artifacts for configuration 'classpath'.
   > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugin-api:2.3.21.
      > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/api.pom'. Received status code 429 from server: Too Many Requests
   > Could not resolve org.jetbrains.kotlin:kotlin-gradle-plugins-bom:2.3.21.
      > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/bom.pom'. Received status code 503 from server: Unavailable
* Try:`;

function check(t, failures) {
    const root = mkdtempSync(join(tmpdir(), 'arc-source-check-'));
    t.after(() => rmSync(root, { force: true, recursive: true }));
    writeFileSync(join(root, 'sleep'), '#!/bin/sh\necho "$1" >> delays\n', { mode: 0o755 });
    writeFileSync(join(root, 'gradlew'), `#!/usr/bin/env node
const fs = require('node:fs');
fs.appendFileSync('calls', JSON.stringify(process.argv.slice(2)) + '\\n');
const attempt = fs.readFileSync('calls', 'utf8').trim().split('\\n').length;
const failure = ${JSON.stringify(failures)}[attempt - 1];
if (failure) { console.error(failure); process.exit(23); }
`, { mode: 0o755 });
    const result = spawnSync('bash', [sourceCheck], {
        cwd: root, encoding: 'utf8', env: { ...process.env, RUNNER_TEMP: root, PATH: `${root}:${process.env.PATH}` }
    });
    const calls = readFileSync(join(root, 'calls'), 'utf8').trim().split('\n').map(line => JSON.parse(line));
    for (const args of calls) assert.deepEqual(args, ['--no-daemon', '--stacktrace', '--console=plain', 'detekt']);
    const delays = existsSync(join(root, 'delays')) ? readFileSync(join(root, 'delays'), 'utf8').trim().split('\n') : [];
    assert.ok(!readdirSync(root).some(file => file.startsWith('arc-source-check.')));
    return { status: result.status, attempts: calls.length, delays };
}

test('source verification retries a temporary dependency failure without invoking any publication task', t => {
    assert.deepEqual(check(t, [transient]), { status: 0, attempts: 2, delays: ['15'] });
    assert.deepEqual(check(t, Array(3).fill(transient)), { status: 23, attempts: 3, delays: ['15', '45'] });
});

test('source and compiler failures preserve their exit status and do not retry', t => {
    for (const [task, error] of [['detekt', 'Analysis failed with 1 issue.'], ['compileTestKotlinDesktop', 'Compilation error.']]) {
        const failure = `* What went wrong:\nExecution failed for task ':${task}'.\n> ${error}\n* Try:`;
        assert.deepEqual(check(t, [failure]), { status: 23, attempts: 1, delays: [] });
    }
});
