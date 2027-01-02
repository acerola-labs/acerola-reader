---
title: Storybook
description: Catálogo público de componentes do design system Acerola.
section: Docs externas
order: 1
---

<script>
	import CardGrid from '#lib/mdsvex/card/card-grid.svelte';
	import Card from '#lib/mdsvex/card/card.svelte';
	import { STORYBOOK_URL } from '#lib/constants/site.ts';
</script>

O Storybook cataloga os componentes de UI do Acerola isolados por variante e estado, fora do fluxo normal do app — útil para revisão visual e testes de componente.

O Storybook público é um só e reúne os componentes do design system, do Reader (desktop e site de docs) e do Sync. Ele é montado no [acerola-brand](https://github.com/acerola-labs/acerola-brand):

<CardGrid>
	<Card title="Storybook" href={STORYBOOK_URL}>
		Componentes de todos os apps Acerola, no escuro e no claro.
	</Card>
</CardGrid>

## Storybooks do Reader

O site de docs e o app desktop têm cada um o seu Storybook, que entra no público a cada versão do acerola-brand. Você também pode abrir cada um na sua máquina, e o CI executa cada story como teste.

| Projeto | Pasta | Abrir | Testar |
| --- | --- | --- | --- |
| Site de docs | `docs/web` | `npm run storybook` | `npm run test:storybook` |
| App desktop | `acerola/desktop` | `npm run storybook` | `npm run test:storybook` |
