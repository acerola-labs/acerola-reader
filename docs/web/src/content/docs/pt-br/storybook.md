---
title: Storybook
description: Catálogo público de componentes do design system Acerola.
section: Docs externas
order: 1
---

<script>
	import CardGrid from '#lib/mdsvex/card-grid.svelte';
	import Card from '#lib/mdsvex/card.svelte';
	import { STORYBOOK_URL } from '#lib/constants/site.ts';
</script>

O Storybook cataloga os componentes de UI do Acerola isolados por variante e estado, fora do fluxo normal do app — útil para revisão visual e testes de componente.

O Storybook público é um só, o do design system, mantido no [acerola-brand](https://github.com/acerola-labs/acerola-brand):

<CardGrid>
	<Card title="Storybook" href={STORYBOOK_URL}>
		Componentes do design system Acerola, no escuro e no claro.
	</Card>
</CardGrid>

## Storybooks do Reader

O site de docs e o app desktop têm cada um o seu Storybook, com os componentes que só existem neles. Eles não são publicados: rodam na sua máquina, e o CI executa cada story como teste.

| Projeto | Pasta | Abrir | Testar |
| --- | --- | --- | --- |
| Site de docs | `docs/web` | `npm run storybook` | `npm run test:storybook` |
| App desktop | `acerola/desktop` | `npm run storybook` | `npm run test:storybook` |
