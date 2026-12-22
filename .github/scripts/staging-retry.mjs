import { createReadStream } from 'node:fs';
import { createInterface } from 'node:readline';
import { pathToFileURL } from 'node:url';

// Only download errors from repositories used by the build may retry local publication staging.
const repositories = new Set(['repo.maven.apache.org', 'repo1.maven.org', 'plugins.gradle.org',
    'plugins-artifacts.gradle.org', 'dl.google.com', 'maven.google.com']);
const backoffSeconds = [15, 45];

function temporaryLeaf(text, parents) {
    const request = [text, ...parents.slice().reverse()].map(value => value.match(/^Could not (?:GET|HEAD) '(https:\/\/[^']+)'/))
        .find(Boolean);
    if (!request) return false;
    let url;
    try { url = new URL(request[1]); } catch { return false; }
    if (!repositories.has(url.hostname) || url.username || url.password || url.port) return false;
    return /\bReceived status code (?:429|5\d{2}) from server\b/.test(text) ||
        /\b(?:read|connect(?:ion)?) timed out\b/i.test(text);
}

function temporarySection(lines) {
    if (!lines.some(line => /Could not (?:resolve|download)\b/.test(line))) return false;
    const nodes = lines.map(line => line.match(/^(\s*)> (.+)$/)).filter(Boolean)
        .filter(match => !/^There (?:is|are) \d+ more failures? with (?:an? )?identical cause/.test(match[2]));
    if (!nodes.length) return false;
    const stack = [];
    for (let index = 0; index < nodes.length; index++) {
        const [, indent, text] = nodes[index];
        while (stack.length && stack.at(-1)[1].length >= indent.length) stack.pop();
        if (index + 1 === nodes.length || nodes[index + 1][1].length <= indent.length) {
            if (!temporaryLeaf(text, stack.map(match => match[2]))) return false;
        }
        stack.push(nodes[index]);
    }
    return true;
}

/** Fail closed for mixed/unknown causes, truncated summaries, or an exhausted retry budget. */
export async function retryDelay(lines, attempt) {
    if (!Number.isInteger(attempt) || attempt < 1 || attempt > backoffSeconds.length) return null;
    const sections = [];
    let current, bytes = 0;
    for await (const line of lines) {
        if (line === '* What went wrong:') {
            current = [];
            sections.push(current);
        } else if (line.startsWith('* ') || /^(?:BUILD FAILED|={4,})/.test(line)) {
            current = undefined;
        } else if (current) {
            bytes += Buffer.byteLength(line) + 1;
            if (bytes > 256 * 1024) return null;
            current.push(line);
        }
    }
    return !current && sections.length && sections.every(temporarySection) ? backoffSeconds[attempt - 1] : null;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
    const lines = createInterface({ input: createReadStream(process.argv[2]), crlfDelay: Infinity });
    const delay = await retryDelay(lines, Number(process.argv[3]));
    if (delay === null) process.exitCode = 1;
    else console.log(delay);
}
