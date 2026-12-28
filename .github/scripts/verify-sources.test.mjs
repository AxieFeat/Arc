import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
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

const graphicsTasks = [':arc-opengl:compileTestKotlinDesktop', ':arc-opengles:compileTestKotlinDesktop'];
const audioTasks = [':arc-extensions:arc-audio:arc-audio-openal:desktopTest'];

function check(t, failures, { plan = 'graphics-tests\n', tasks = graphicsTasks, historical = false, javaVersion = 21 } = {}) {
    const root = mkdtempSync(join(tmpdir(), 'arc-source-check-'));
    t.after(() => rmSync(root, { force: true, recursive: true }));
    mkdirSync(join(root, '.github'));
    writeFileSync(join(root, 'gradle.properties'), `javaVersion=${javaVersion}\n`);
    if (plan !== null) writeFileSync(join(root, '.github/source-checks'), plan);
    writeFileSync(join(root, 'sleep'), '#!/bin/sh\necho "$1" >> delays\n', { mode: 0o755 });
    writeFileSync(join(root, 'gradlew'), `#!/usr/bin/env node
const fs = require('node:fs');
fs.appendFileSync('calls', JSON.stringify([process.env.JAVA_HOME, ...process.argv.slice(2)]) + '\\n');
const attempt = fs.readFileSync('calls', 'utf8').trim().split('\\n').length;
const failure = ${JSON.stringify(failures)}[attempt - 1];
if (failure) { console.error(failure); process.exit(23); }
`, { mode: 0o755 });
    const result = spawnSync('bash', [sourceCheck], {
        cwd: root, encoding: 'utf8', env: {
            ...process.env, RUNNER_TEMP: root, PATH: `${root}:${process.env.PATH}`, GITHUB_EVENT_NAME: historical ? 'workflow_dispatch' : 'push',
            ARC_SOURCE_SHA: 'source', GITHUB_WORKFLOW_SHA: historical ? 'workflow' : 'source',
            JAVA_HOME: 'jdk21', JAVA_HOME_25_X64: 'jdk25'
        }
    });
    const log = join(root, 'calls');
    const calls = existsSync(log) ? readFileSync(log, 'utf8').trim().split('\n').map(line => JSON.parse(line)) : [];
    const options = ['--no-daemon', '--stacktrace', '--console=plain'];
    if (javaVersion === 25) {
        assert.deepEqual(calls[0], ['jdk21', ...options, 'detekt']);
        for (const args of calls.slice(1)) assert.deepEqual(args, ['jdk25', ...options, ...tasks]);
    } else {
        for (const args of calls) assert.deepEqual(args, ['jdk21', ...options, 'detekt', ...tasks]);
    }
    const delays = existsSync(join(root, 'delays')) ? readFileSync(join(root, 'delays'), 'utf8').trim().split('\n') : [];
    assert.ok(!readdirSync(root).some(file => file.startsWith('arc-source-check.')));
    return { status: result.status, attempts: calls.length, delays };
}

test('JDK 25 builds isolate Detekt and retry only the failed compilation phase', t => {
    const options = {
        javaVersion: 25, plan: 'graphics-tests\naudio-tests\nhost-native\naudit-style\n',
        tasks: [...graphicsTasks, ...audioTasks, ':checkNative', 'auditStyle', '-Parc.style.strict=true']
    };
    assert.deepEqual(check(t, [null, transient], options), { status: 0, attempts: 3, delays: ['15'] });
    assert.deepEqual(check(t, ['Analysis failed.'], options), { status: 23, attempts: 1, delays: [] });
    assert.deepEqual(check(t, [null, 'Compilation failed.'], options), { status: 23, attempts: 2, delays: [] });
});

test('the audio plan runs real desktop test task under the JDK 25 phase and does not retry failures', t => {
    const options = { javaVersion: 25, plan: 'audio-tests\n', tasks: audioTasks };
    assert.deepEqual(check(t, [], options), { status: 0, attempts: 2, delays: [] });
    assert.deepEqual(check(t, [null, 'OpenAL listener assertion failed.'], options),
        { status: 23, attempts: 2, delays: [] });
});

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

test('only the source revision can enable portable native fixtures and only historical tags can omit the plan', t => {
    assert.deepEqual(check(t, [], { plan: 'graphics-tests\nhost-native\n', tasks: [...graphicsTasks, ':checkNative'] }),
        { status: 0, attempts: 1, delays: [] });
    assert.deepEqual(check(t, [], { plan: null, tasks: [], historical: true }), { status: 0, attempts: 1, delays: [] });
    assert.deepEqual(check(t, [], { plan: null }), { status: 2, attempts: 0, delays: [] });
    for (const plan of ['', 'publish\n']) assert.deepEqual(check(t, [], { plan }), { status: 2, attempts: 0, delays: [] });
});
