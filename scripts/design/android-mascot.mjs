#!/usr/bin/env node
// Converts the acerola-brand mascot SVG (paths/circles/ellipses with fill/stroke, groups with
// translate/scale/rotate/matrix, clipPath) into an Android VectorDrawable. Covers only what that
// file uses and fails on anything else, so a brand change that needs more support is noticed.
//   node scripts/design/android-mascot.mjs <foreground.svg> acerola/android/ui/src/main/res/drawable/acerola_mascot.xml
// The svg comes from the brand (../acerola-brand/acerola-brand/static/logos/mascot/default/svg/ or the CDN).
import { readFileSync, writeFileSync } from 'node:fs';

const [input, output] = process.argv.slice(2);
const svg = readFileSync(input, 'utf8');

const attrs = (tag) => Object.fromEntries([...tag.matchAll(/([\w:-]+)="([^"]*)"/g)].map((m) => [m[1], m[2]]));
const root = attrs(/<svg\b[^>]*>/.exec(svg)[0]);
const [vx, vy, vw, vh] = root.viewBox.split(/\s+/).map(Number);
const width = 240;
const height = Math.round((width * vh) / vw);

const round = (n) => Number(n.toFixed(6));

/**
 * One SVG transform op → the attributes of one VectorDrawable group. A group scales and rotates
 * around its pivot, then translates: matrix() fits only as scale + rotation (no skew, same scale on
 * both axes), with the pivot at the origin.
 */
function op(name, v) {
	if (name === 'translate') return `android:translateX="${v[0]}" android:translateY="${v[1] ?? 0}"`;
	if (name === 'scale') return `android:scaleX="${v[0]}" android:scaleY="${v[1] ?? v[0]}"`;
	if (name === 'rotate') return `android:rotation="${v[0]}" android:pivotX="${v[1] ?? 0}" android:pivotY="${v[2] ?? 0}"`;
	const [a, b, c, d, e, f] = v;
	if (Math.abs(a - d) > 1e-6 || Math.abs(b + c) > 1e-6) throw new Error(`unsupported matrix: ${v}`);
	const scale = round(Math.hypot(a, b));
	const rotation = round((Math.atan2(b, a) * 180) / Math.PI);
	return `android:scaleX="${scale}" android:scaleY="${scale}"${rotation ? ` android:rotation="${rotation}"` : ''} android:translateX="${e}" android:translateY="${f}"`;
}

/** An SVG transform list → nested groups, the leftmost op outermost (it applies last). */
function groups(transform) {
	if (!transform) return ['<group>'];
	const ops = [...transform.matchAll(/(\w+)\(([^)]*)\)/g)];
	const rest = transform.replace(/(\w+)\(([^)]*)\)/g, '').trim();
	if (!ops.length || rest) throw new Error(`unsupported transform: ${transform}`);
	return ops.map(([, name, args]) => {
		if (!['translate', 'scale', 'rotate', 'matrix'].includes(name)) throw new Error(`unsupported transform: ${transform}`);
		return `<group ${op(name, args.split(/[\s,]+/).map(Number))}>`;
	});
}

function shape(tag, name) {
	const a = attrs(tag);
	let d = a.d;
	if (name === 'circle' || name === 'ellipse') {
		const [cx, cy] = [a.cx, a.cy].map(Number);
		const [rx, ry] = name === 'circle' ? [Number(a.r), Number(a.r)] : [Number(a.rx), Number(a.ry)];
		d = `M${cx - rx},${cy}a${rx},${ry} 0 1,0 ${2 * rx},0a${rx},${ry} 0 1,0 ${-2 * rx},0Z`;
	}
	const out = [`android:pathData="${d}"`];
	if (a.fill && a.fill !== 'none') out.push(`android:fillColor="${a.fill.toUpperCase()}"`);
	if (a.stroke && a.stroke !== 'none') {
		out.push(`android:strokeColor="${a.stroke.toUpperCase()}"`);
		out.push(`android:strokeWidth="${a['stroke-width'] ?? 1}"`);
		out.push('android:strokeLineCap="round"');
		out.push(`android:strokeLineJoin="${a['stroke-linejoin'] ?? 'round'}"`);
	}
	for (const key of Object.keys(a)) {
		if (!['d', 'cx', 'cy', 'r', 'rx', 'ry', 'fill', 'stroke', 'stroke-width', 'stroke-linejoin', 'id'].includes(key))
			throw new Error(`unsupported attribute ${key} on ${name}`);
	}
	return `<path ${out.join(' ')}/>`;
}

let body = svg.slice(svg.indexOf('>', svg.indexOf('<svg')) + 1, svg.lastIndexOf('</svg>'));

// <clipPath id> holds one path; a <g clip-path="url(#id)"> becomes a group whose first child is
// <clip-path> (same coordinates: the clip is in the user space of the group that uses it).
const clips = {};
body = body.replace(/<clipPath\b[^>]*id="([^"]+)"[^>]*>([\s\S]*?)<\/clipPath>/g, (_, id, inner) => {
	const paths = [...inner.matchAll(/<path\b[^>]*>/g)];
	if (paths.length !== 1) throw new Error(`unsupported clipPath ${id}: one path only`);
	clips[id] = attrs(paths[0][0]).d;
	return '';
});

const parts = [];
const open = [];
for (const match of body.matchAll(/<(\/?)(g|path|circle|ellipse)\b([^>]*?)(\/?)>/g)) {
	const [tag, closing, name, , selfClosing] = match;
	if (closing) parts.push('</group>'.repeat(open.pop()));
	else if (name === 'g') {
		const a = attrs(tag);
		const opened = groups(a.transform);
		const clip = a['clip-path']?.match(/^url\(#(.+)\)$/)?.[1];
		if (a['clip-path'] && !clips[clip]) throw new Error(`unknown clip-path ${a['clip-path']}`);
		parts.push(opened.join('') + (clip ? `<clip-path android:pathData="${clips[clip]}"/>` : ''));
		if (selfClosing) parts.push('</group>'.repeat(opened.length));
		else open.push(opened.length);
	} else parts.push(shape(tag, name));
}
const unknown = body
	.replace(/<(\/?)(g|path|circle|ellipse)\b[^>]*>/g, '')
	.replace(/<!--[\s\S]*?-->/g, '')
	.trim();
if (unknown) throw new Error(`unsupported content: ${unknown.slice(0, 80)}`);

const xml = `<?xml version="1.0" encoding="utf-8"?>
<!-- acerola-brand mascot (logos/mascot/default/svg/foreground.svg) as a VectorDrawable. Never recolor,
     stretch, rotate or redraw it: change the brand file and convert again. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${width}dp"
    android:height="${height}dp"
    android:viewportWidth="${vw}"
    android:viewportHeight="${vh}">
    <group android:translateX="${-vx}" android:translateY="${-vy}">
        ${parts.join('\n        ')}
    </group>
</vector>
`;
writeFileSync(output, xml);
console.log(`ok ${output} (${parts.length} elements, ${width}x${height}dp)`);
