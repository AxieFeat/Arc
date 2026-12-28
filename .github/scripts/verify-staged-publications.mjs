import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, realpathSync, rmSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { isAbsolute, join, relative, resolve, sep } from 'node:path';
import { pathToFileURL } from 'node:url';

// Inspect the staged metadata and payloads that consumers resolve. The optional native reference is explicit.
export function verifyStagedPublications(repository, version, eglBridge) {
    if (!version || /[\\/\r\n]/.test(version) || version === '.' || version === '..') {
        throw new Error(`Invalid publication version: ${version}`);
    }
    const root = realpathSync(repository);
    const group = join(root, 'arc', 'engine');
    const declared = JSON.parse(readFileSync(join(root, 'arc-publications.json'), 'utf8'));
    const modules = new Set();
    for (const coordinate of declared) {
        if (coordinate.group !== 'arc.engine' || coordinate.version !== version || modules.has(coordinate.module)) {
            throw new Error(`Unexpected or duplicate declared coordinate: ${JSON.stringify(coordinate)}`);
        }
        modules.add(coordinate.module);
    }
    if (!modules.has('arc-core')) throw new Error('Missing arc-core publication');

    function checkedFile(directory, link, bytes) {
        const path = resolve(directory, link);
        const within = relative(root, realpathSync(path));
        if (within === '..' || within.startsWith(`..${sep}`) || isAbsolute(within)) throw new Error(`Not a staged file: ${path}`);
        const stat = statSync(path);
        if (!stat.isFile() || (bytes !== undefined && stat.size !== bytes)) throw new Error(`Invalid staged artifact: ${path}`);
        return path;
    }

    for (const id of modules) {
        const directory = join(group, id, version);
        checkedFile(directory, `${id}-${version}.pom`);
        const metadata = JSON.parse(readFileSync(checkedFile(directory, `${id}-${version}.module`), 'utf8'));
        if (metadata.component.group !== 'arc.engine' || metadata.component.version !== version) {
            throw new Error(`Unexpected component coordinates in ${id}`);
        }
        if (metadata.component.url) checkedFile(directory, metadata.component.url);
        for (const variant of metadata.variants) {
            if (variant['available-at']) checkedFile(directory, variant['available-at'].url);
            for (const file of variant.files ?? []) checkedFile(directory, file.url, file.size);
            for (const dep of variant.dependencies ?? []) {
                if (dep.group === 'arc.engine' && (dep.version?.requires !== version || !modules.has(dep.module))) {
                    throw new Error(`${id}/${variant.name}: unresolved staged dependency ${dep.group}:${dep.module}:${dep.version?.requires}`);
                }
            }
        }
    }

    for (const id of ['arc-d3d11', 'arc-d3d12']) {
        if (!modules.has(id)) continue; // Older releases may predate these backends.
        const desktop = `${id}-desktop`;
        const jar = checkedFile(join(group, desktop, version), `${desktop}-${version}.jar`);
        const entries = execFileSync('jar', ['--list', '--verbose', '--file', jar], { encoding: 'utf8' }).split(/\r?\n/);
        const name = `windows-x64/${id}.dll`;
        if (!entries.some(entry => entry.endsWith(` ${name}`) && /^\s*[1-9]\d*\s/.test(entry))) {
            throw new Error(`${jar} does not contain a nonempty ${name}`);
        }
    }

    if (eglBridge !== undefined) {
        if (!modules.has('arc-egl') || !modules.has('arc-egl-desktop')) throw new Error('Missing staged EGL publication');
        const id = 'arc-egl-desktop';
        const jar = checkedFile(join(group, id, version), `${id}-${version}.jar`);
        const name = 'macos-universal/libArcEGLBridge.dylib';
        const expected = readFileSync(eglBridge);
        if (!expected.length) throw new Error('Empty reviewed EGL bridge');
        const entries = execFileSync('jar', ['--list', '--file', jar], { encoding: 'utf8' }).split(/\r?\n/);
        if (entries.filter(entry => entry === name).length !== 1) throw new Error(`${jar} must contain exactly one ${name}`);
        const directory = mkdtempSync(join(tmpdir(), 'arc-egl-staging-'));
        try {
            execFileSync('jar', ['--extract', '--file', jar, name], { cwd: directory });
            const actual = readFileSync(join(directory, name));
            if (!actual.equals(expected)) throw new Error(`${jar} does not contain the reviewed EGL bridge bytes`);
        } finally {
            rmSync(directory, { recursive: true, force: true });
        }
    }
    return modules.size;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
    const count = verifyStagedPublications(process.argv[2], process.argv[3], process.argv[4]);
    console.log(`Validated ${count} staged Arc publications at ${process.argv[3]}`);
}
