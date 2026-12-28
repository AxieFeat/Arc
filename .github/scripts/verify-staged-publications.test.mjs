import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { test } from 'node:test';
import { verifyStagedPublications } from './verify-staged-publications.mjs';

const version = 'abcdef1-workflow';

function fixture(t) {
    const root = mkdtempSync(join(tmpdir(), 'arc-publication-test-'));
    t.after(() => rmSync(root, { recursive: true, force: true }));
    const coordinates = [];
    function module(id, variants) {
        coordinates.push({ group: 'arc.engine', module: id, version });
        writeFileSync(join(root, 'arc-publications.json'), JSON.stringify(coordinates));
        const directory = join(root, 'arc', 'engine', id, version);
        mkdirSync(directory, { recursive: true });
        const prefix = join(directory, `${id}-${version}`);
        writeFileSync(`${prefix}.pom`, '<project/>');
        writeFileSync(`${prefix}.module`, JSON.stringify({ component: { group: 'arc.engine', module: id, version }, variants }));
        return prefix;
    }
    return { root, module };
}

test('requires both the platform metadata and its referenced artifact and checks artifact size', t => {
    const { root, module } = fixture(t);
    const platform = 'arc-core-iosarm64';
    module('arc-core', [{ 'available-at': { url: `../../${platform}/${version}/${platform}-${version}.module` } }]);
    assert.throws(() => verifyStagedPublications(root, version), /ENOENT/);
    const prefix = module(platform, [{ files: [{ url: 'platform.klib', size: 3 }] }]);
    assert.throws(() => verifyStagedPublications(root, version), /ENOENT/);
    const file = join(dirname(prefix), 'platform.klib');
    writeFileSync(file, '');
    assert.throws(() => verifyStagedPublications(root, version), /Invalid staged artifact/);
    writeFileSync(file, 'lib');
    assert.equal(verifyStagedPublications(root, version), 2);
});

test('rejects an entire declared publication missing from staging', t => {
    const { root, module } = fixture(t);
    module('arc-core', []);
    const platform = module('arc-metal-iosarm64', []);
    rmSync(dirname(platform), { recursive: true });
    assert.throws(() => verifyStagedPublications(root, version), /arc-metal-iosarm64/);
});

test('rejects project dependencies published at a different version', t => {
    const { root, module } = fixture(t);
    module('arc-common', []);
    module('arc-core', [{ name: 'desktop', dependencies: [{ group: 'arc.engine', module: 'arc-common', version: { requires: '1.0' } }] }]);
    assert.throws(() => verifyStagedPublications(root, version), /unresolved staged dependency/);
});

test('requires the Windows bridge inside the actual published desktop JAR', t => {
    const { root, module } = fixture(t);
    module('arc-core', []);
    module('arc-d3d11', []);
    const prefix = module('arc-d3d11-desktop', []);
    const jar = `${prefix}.jar`;
    const resources = join(root, 'resources');
    mkdirSync(join(resources, 'windows-x64'), { recursive: true });
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.throws(() => verifyStagedPublications(root, version), /does not contain a nonempty windows-x64\/arc-d3d11.dll/);
    writeFileSync(join(resources, 'windows-x64', 'arc-d3d11.dll'), '');
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.throws(() => verifyStagedPublications(root, version), /does not contain a nonempty/);
    writeFileSync(join(resources, 'windows-x64', 'arc-d3d11.dll'), 'test bridge');
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.equal(verifyStagedPublications(root, version), 3);
});

test('requires the exact reviewed universal EGL bridge inside the desktop JAR for FFM sources', t => {
    const { root, module } = fixture(t);
    module('arc-core', []);
    module('arc-egl', []);
    const prefix = module('arc-egl-desktop', []);
    const jar = `${prefix}.jar`;
    const resources = join(root, 'resources');
    const folder = join(resources, 'macos-universal');
    const native = join(folder, 'libArcEGLBridge.dylib');
    const expected = join(root, 'reviewed.dylib');
    mkdirSync(folder, { recursive: true });
    writeFileSync(expected, 'reviewed native bytes');
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.throws(() => verifyStagedPublications(root, version, expected), /must contain exactly one/);
    // Historical sources can still be verified without the new optional ABI requirement.
    assert.equal(verifyStagedPublications(root, version), 3);
    writeFileSync(native, 'incorrect native bytes');
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.throws(() => verifyStagedPublications(root, version, expected), /reviewed EGL bridge bytes/);
    writeFileSync(native, 'reviewed native bytes');
    execFileSync('jar', ['--create', '--file', jar, '-C', resources, '.']);
    assert.equal(verifyStagedPublications(root, version, expected), 3);
    writeFileSync(expected, '');
    assert.throws(() => verifyStagedPublications(root, version, expected), /Empty reviewed EGL bridge/);
});
