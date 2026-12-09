#!/usr/bin/env node
/*
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */

// Puts Micropay's license headers on the files Micropay has added to or changed in this fork (see LICENSE).
//
//   node scripts/micropay-license-headers.mjs [--check] [--base <commit>] [--list]
//
// It compares the working tree with the commit the fork last shared with Apache Fineract (by default the merge base
// of HEAD and upstream/develop) and sorts every added or changed file:
//
//   - Micropay's own: added by Micropay and not adapted from an Apache file. Its Apache header is replaced by
//     Micropay's proprietary header (MICROPAY_LICENSETEXT.md).
//   - Apache, modified: an Apache file Micropay changed, moved and changed, or copied and adapted (see
//     DERIVED_SHARE below; in practice the Micropay* classes that override Fineract services). It keeps its
//     Apache header, which Apache License section 4 requires, and gets Micropay's modifications notice
//     (MICROPAY_MODIFICATIONS_LICENSETEXT.md) after it.
//
// Files without an Apache header (Markdown, JSON, images and the like) are left alone: LICENSE covers them. Files that
// already carry a Micropay header are left alone too, so the script can be rerun after every upstream merge.
// SQL files are never touched: Liquibase runs them through <sqlFile>, whose checksum covers their comments, so a new
// header would fail validation on every database that has already applied them.
// --check changes nothing and exits 1 if any file would change; --list prints how each file was sorted.

import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);
const check = args.includes('--check');
const list = args.includes('--list');
const baseArg = args.includes('--base') ? args[args.indexOf('--base') + 1] : null;

// A new Java file counts as adapted from the Apache file git says it was copied from when at least half of its
// substantial lines, and at least 25 of them, come from that file. Lower bars catch files that only follow the same
// pattern (command handlers, exceptions, Liquibase boilerplate), which are Micropay's own.
const DERIVED_SHARE = 0.5;
const DERIVED_MIN_LINES = 25;

const git = (...gitArgs) => execFileSync('git', gitArgs, { cwd: root, maxBuffer: 1 << 30 }).toString();
const textLines = (name) => readFileSync(join(root, name), 'utf8').replace(/\r/g, '').trimEnd().split('\n');

const apacheFirstLine = 'Licensed to the Apache Software Foundation';
const apacheLastLine = 'under the License.';
const micropayText = textLines('MICROPAY_LICENSETEXT.md');
const modificationsText = textLines('MICROPAY_MODIFICATIONS_LICENSETEXT.md');

const base = baseArg ?? git('merge-base', 'HEAD', 'upstream/develop').trim();

// --- Sort the changed files ---------------------------------------------------------------------------------------

// The lines that say what a file does: no header, package or import lines, and none too short to be distinctive.
const bodyLines = (text) =>
    text
        .replace(/^\s*(<\?xml[^\n]*\n)?\s*(\/\*[\s\S]*?\*\/|<!--[\s\S]*?-->)\s*/, '')
        .split('\n')
        .map((line) => line.trim())
        .filter((line) => line.length >= 12 && /[A-Za-z]/.test(line) && !line.startsWith('import ') && !line.startsWith('package '));

const isAdaptedFrom = (copy, source) => {
    const remaining = new Map();
    for (const line of source) remaining.set(line, (remaining.get(line) ?? 0) + 1);
    let shared = 0;
    for (const line of copy) {
        const count = remaining.get(line);
        if (count) {
            shared++;
            remaining.set(line, count - 1);
        }
    }
    return shared >= DERIVED_MIN_LINES && shared >= DERIVED_SHARE * copy.length;
};

const owned = [];
const modified = [];
const status = git('-c', 'diff.renameLimit=100000', 'diff', '-M50%', '-C50%', '--find-copies-harder', '--name-status', base);
for (const row of status.split('\n').filter(Boolean)) {
    const [code, first, second] = row.split('\t');
    const kind = code[0];
    if (kind === 'A') {
        owned.push(first);
    } else if (kind === 'M') {
        modified.push(first);
    } else if (kind === 'R') {
        // A file moved without a change is still Apache's alone.
        if (code !== 'R100') modified.push(second);
    } else if (kind === 'C') {
        const adapted =
            second.endsWith('.java') &&
            existsSync(join(root, second)) &&
            isAdaptedFrom(bodyLines(readFileSync(join(root, second), 'utf8')), bodyLines(git('show', `${base}:${first}`)));
        (adapted ? modified : owned).push(second);
    }
}
// New files not yet added to git are Micropay's own as well.
owned.push(...git('ls-files', '--others', '--exclude-standard').split('\n').filter(Boolean));

// --- Rewrite headers ------------------------------------------------------------------------------------------------

// Finds the Apache header near the top of a file: its first and last text lines, the prefix its lines carry
// (' * ', '# ', '-- ', '    ' and so on) and the line it uses for a blank line.
const findApacheHeader = (lines) => {
    const first = lines.slice(0, 6).findIndex((line) => line.includes(apacheFirstLine));
    if (first < 0) return null;
    const last = lines.findIndex((line, i) => i > first && i < first + 25 && line.includes(apacheLastLine));
    if (last < 0) return null;
    const prefix = lines[first].slice(0, lines[first].indexOf(apacheFirstLine));
    const blank = lines.slice(first, last).find((line) => !/[A-Za-z0-9]/.test(line)) ?? prefix.trimEnd();
    return { first, last, prefix, blank };
};

const wrap = (text, prefix, blank) => text.map((line) => (line ? prefix + line : blank));

const hasMicropayHeader = (lines) => lines.slice(0, 40).some((line) => line.includes(micropayText[0]));

const toOwned = (lines, header) => [
    ...lines.slice(0, header.first),
    ...wrap(micropayText, header.prefix, header.blank),
    ...lines.slice(header.last + 1),
];

const toModified = (lines, header) => {
    // The modifications notice goes straight after the comment that holds the Apache header.
    const closers = ['*/', '-->', '--%>', '*#'];
    let end = lines.findIndex((line, i) => i > header.last && i <= header.last + 3 && closers.includes(line.trim()));
    if (end < 0) end = lines[header.last + 1]?.trim() && lines[header.last + 1].trim() === header.prefix.trim() ? header.last + 1 : header.last;
    const closer = lines[end].trim();
    let notice;
    if (closer === '*/') notice = ['/*', ...wrap(modificationsText, ' * ', ' *'), ' */'];
    else if (closer === '-->') notice = ['<!--', ...wrap(modificationsText, '    ', ''), '-->'];
    else if (closer === '--%>') notice = ['<%--', ...wrap(modificationsText, '    ', ''), '--%>'];
    else if (closer === '*#') notice = ['#*', ...wrap(modificationsText, ' * ', ' *'), ' *#'];
    else {
        const marker = header.prefix.trim();
        notice = [marker, ...wrap(modificationsText, header.prefix, header.blank), marker];
    }
    return [...lines.slice(0, end + 1), ...notice, ...lines.slice(end + 1)];
};

const results = { owned: [], modified: [], noHeader: [], done: [], sql: [] };
const rewrite = (files, label, transform) => {
    for (const file of [...new Set(files)].sort()) {
        const path = join(root, file);
        if (!existsSync(path)) continue;
        if (file.endsWith('.sql')) {
            results.sql.push(file);
            continue;
        }
        const text = readFileSync(path, 'utf8');
        const eol = text.includes('\r\n') ? '\r\n' : '\n';
        const lines = text.split(eol);
        if (hasMicropayHeader(lines)) {
            results.done.push(file);
            continue;
        }
        const header = findApacheHeader(lines);
        if (!header) {
            results.noHeader.push(file);
            continue;
        }
        results[label].push(file);
        if (!check) writeFileSync(path, transform(lines, header).join(eol));
    }
};
rewrite(owned, 'owned', toOwned);
rewrite(modified, 'modified', toModified);

if (list) {
    for (const [label, files] of Object.entries(results)) for (const file of files) console.log(`${label}\t${file}`);
}
const verb = check ? 'would get' : 'got';
console.log(`Compared with ${base.slice(0, 10)}:`);
console.log(`  ${results.owned.length} Micropay files ${verb} Micropay's proprietary header`);
console.log(`  ${results.modified.length} modified Apache files ${verb} Micropay's modifications notice`);
console.log(`  ${results.done.length} files already had a Micropay header`);
console.log(`  ${results.noHeader.length} changed files have no license header to change (LICENSE covers them)`);
console.log(`  ${results.sql.length} SQL files left as they are (Liquibase checksums)`);
if (check && results.owned.length + results.modified.length > 0) process.exit(1);
