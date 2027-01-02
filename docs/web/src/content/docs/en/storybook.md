---
title: Storybook
description: Public component catalog of the Acerola design system.
section: External docs
order: 1
---

<script>
	import CardGrid from '#lib/mdsvex/card/card-grid.svelte';
	import Card from '#lib/mdsvex/card/card.svelte';
	import { STORYBOOK_URL } from '#lib/constants/site.ts';
</script>

Storybook catalogs Acerola's UI components in isolation, by variant and state, outside the app's normal flow — useful for visual review and component testing.

There is a single public Storybook, with the components of the design system, the Reader (desktop and docs site) and Sync. It is assembled in [acerola-brand](https://github.com/acerola-labs/acerola-brand):

<CardGrid>
	<Card title="Storybook" href={STORYBOOK_URL}>
		Components of every Acerola app, in dark and light.
	</Card>
</CardGrid>

## Reader Storybooks

The docs site and the desktop app each have their own Storybook, which joins the public one on every acerola-brand release. You can also open each one on your machine, and CI runs every story as a test.

| Project | Folder | Open | Test |
| --- | --- | --- | --- |
| Docs site | `docs/web` | `npm run storybook` | `npm run test:storybook` |
| Desktop app | `acerola/desktop` | `npm run storybook` | `npm run test:storybook` |
