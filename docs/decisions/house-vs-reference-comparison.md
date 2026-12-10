# Comparação concreta: casa gerada vs. torre de referência

Projeto: City Must Grow — segue `docs/decisions/procedural-structure-generator-visual-quality.md`.
Estado: análise comparativa, antes de implementar o eixo A (janelas) do critério.

Imagem lado a lado: `minetest/docs/examples/reference-analysis/side_by_side_house_vs_tower.png`
(casa `dark_oak` 11×13 gerada pelo `HouseGenerator` v1, depois do item B já implementado —
cume em `stone_bricks`, platibanda em tronco — vs. uma das 8 torres da referência externa).

## 1. Números, não impressão

Medidos diretamente no `core` (casa) e no `.schem` de referência (torre), via `minetest/`:

| | Nossa casa (dark_oak 11×13) | Uma torre de referência |
|---|---|---|
| Materiais distintos (sem ar) | **9** (cobblestone, dark_oak_door/log/planks/stairs, dirt, stone_bricks, torch, white_bed) | **31** (ver lista completa abaixo) |
| Footprint por andar (blocos ocupados a cada nível Y) | `143,143,143,143,117,91,65,39` — sobe reto, desce **monotonamente** (é só a inclinação do telhado) | `139,202,136,104,101,121,177,242,227,209,141,…,11,7,0,0` — sobe e desce **repetidamente** (alpendres/varandas salientes a meio, não só no topo) |
| Vegetação | 0 tipos | **8 tipos** (`allium`, `cornflower`, `fern`, `large_fern`, `peony`, `rose_bush`, `tall_grass`, `jungle_leaves`) |
| Elementos funcionais/decorativos além de cama+porta+luz | 0 | `campfire`, `ladder`, `note_block`, `jungle_trapdoor`/`oak_trapdoor` (usadas como portadas/decoração), `jungle_fence_gate` |
| Aberturas na parede | só a porta | treliça em losango com vão vazio ao longo de quase toda a parede (ver secção 2) |

Materiais da torre (uma fatia de ~45 blocos, uma das 8): `allium, birch_planks, birch_slab,
birch_stairs, brown_concrete, brown_concrete_powder, campfire, cornflower, end_stone,
end_stone_bricks, fern, grass_block, jungle_fence_gate, jungle_leaves, jungle_trapdoor, ladder,
large_fern, note_block, oak_log, oak_trapdoor, oak_wood, peony, quartz_block, rose_bush,
sandstone, sandstone_stairs, spruce_door, spruce_fence, spruce_planks, spruce_slab, tall_grass,
white_concrete`.

## 2. O que a imagem lado a lado mostra

- **Silhueta**: a nossa casa é uma caixa + rampa de telhado reta, sem nenhuma quebra — a torre
  tem reentrâncias e saliências visíveis em vários níveis, patamares de tamanhos diferentes.
- **Parede**: a nossa é opaca do chão ao beiral — a torre tem uma grande área em **xadrez
  diagonal de prancha com vão vazio** (não vidro, não recorte pontual — é a própria parede
  construída como treliça), que deixa ver através e quebra a sombra de forma orgânica.
- **Cor/material**: a nossa já tem 4 materiais desde o item B (prancha, tronco, stone_bricks,
  cobblestone) mas concentrados em bandas horizontais lisas — a torre mistura madeira, pedra
  (`end_stone`, `sandstone`, `quartz_block`), betão (`concrete`/`concrete_powder`) e plantas
  numa mesma fachada, sem bandas tão limpas.
- **Escala do vocabulário**: 9 vs. 31 materiais não significa que a casa precise de 31 — mas
  31 inclui **3 categorias inteiras que a casa não tem nenhuma**: plantas, elementos
  funcionais decorativos (fogueira, escada de mão, portadas) e betão/pedra clara como
  acabamento, não só fundação.

## 3. O que isto muda na ordem de implementação (secção 3 de `procedural-structure-generator-visual-quality.md`)

Confirma a ordem já proposta (B feito → A → C), mas com dois ajustes concretos ao eixo A e um
item novo:

- **A (janelas) deixa de ser só "um buraco com vidro"**: a referência sugere que a abertura
  mais barata e com mais impacto é a **treliça em losango** (eixo E do critério), não uma
  janela pontual — vale a pena implementar E antes ou junto com A, não depois, porque é mais
  simples de gerar (um padrão periódico sobre toda a parede) do que decidir onde pontuar
  janelas individuais, e dá o maior salto visual nesta comparação.
- **Vegetação é quase grátis**: plantar 1-2 blocos de folhagem/erva nos cantos externos da
  casa (fora da pegada construída, não validado por `VoxelValidator` porque não é parte da
  estrutura) é uma alteração pequena com retorno visual desproporcional — candidato a entrar
  **antes** da quebra de silhueta (C), que é a mudança mais arriscada dos três eixos originais.
- **C continua a ser a mudança maior**: a referência mostra quebra de massa a cada poucos
  blocos de altura, não só uma vez — mas replicar isso por inteiro exige o sistema de "várias
  salas"/andares já listado à parte no roadmap (Fase 6, "Planta com várias salas"), não é
  realista para esta ronda. Proposta: manter C como está (uma quebra de massa, não várias).

## 4. Ordem revista

1. **E (treliça em losango)** — promovido: mais barato que uma janela pontual (um padrão
   periódico, sem novo `Role` de "vão a decidir onde"), maior impacto nesta comparação.
2. **Vegetação de canto** — novo, barato, fora da validação estrutural.
3. **A (janelas pontuais)** — mantém-se, mas pode acabar redundante com E dependendo de quanto
   da parede a treliça já cobrir; decidir depois de ver E em vilas reais.
4. **C (quebra de silhueta)** — inalterado, continua o maior risco.
