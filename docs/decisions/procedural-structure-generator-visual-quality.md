# Gerador procedural de estruturas — critério mínimo de interesse visual

Projeto: City Must Grow — segue `docs/decisions/procedural-structure-generator-v2.md` (Fase 6).
Estado: proposta, baseada em evidência visual real (renders do `HouseGenerator` v1 via a
ferramenta `minetest/`), a aprovar antes de mexer em `HouseGenerator.java`. Ver também
[`docs/decisions/house-vs-reference-comparison.md`](house-vs-reference-comparison.md) —
comparação lado a lado com números concretos (materiais, footprint por andar) contra uma
referência externa, que reordena a secção 3 abaixo.

## 1. Diagnóstico (5 casas reais, 8 madeiras, visto via `minetest/`)

A casa mínima (v1) cumpre a validação estrutural (`VoxelValidator`: apoio, caminhos, selagem,
teto) mas fica monótona em todos os tamanhos e paletas testados. Defeitos concretos, por ordem
de impacto visual:

1. **Nenhuma abertura além da porta.** Toda parede (`Role.WALL`) é um único bloco de prancha
   repetido sem quebra nenhuma — a caixa inteira é opaca. Já é item em aberto no roadmap
   (Fase 6: "Fachadas e janelas").
2. **Só dois materiais no corpo da casa**: `WALL`/`GABLE`/`RIDGE`/`ROOF` são todos a prancha ou a
   escada da mesma madeira (`Palettes.wood`); só `POST` (tronco) e `PLINTH` (cobblestone)
   destoam, e são finos (1 bloco), pouco visíveis à distância — a casa lê-se como um bloco de cor
   só, mudando de tom no telhado quando muito.
3. **Silhueta sempre a mesma**: caixa retangular + telhado de duas águas, sem recuo, alpendre,
   variação de altura ou assimetria — aumentar `width`/`depth` só estica a mesma forma (visto
   claramente na casa 11x13: fica uma caixa comprida, não uma casa maior "mais interessante").
4. **Sem hierarquia de material por altura**: nada distingue visualmente o rés-do-chão do
   sótão/telhado (o `RIDGE`, que já é um `Role` à parte, usa o mesmo bloco que a parede).
5. **Interior nu**: uma cama, uma luz, nada mais — não é prioridade desta ronda (óbvio que um
   gerador de mobília é trabalho maior), mas fica registado.

O ponto (2) é importante: **diversidade de blocos não é só "pôr mais blocos diferentes"** — é
fazer o material acompanhar o papel estrutural (fundação ≠ parede ≠ remate ≠ telhado), que é
exatamente o que o modelo `Role` já foi desenhado para permitir (`Palette` já mapeia `Role` →
bloco um a um); falta só a paleta usar essa liberdade em vez de reaproveitar a prancha em quase
todos os papéis.

## 2. Critério mínimo proposto (testável, ao estilo dos testes já existentes)

Quatro eixos, cada um com uma regra objetiva e uma forma de a testar sem Minecraft (propriedade
ou golden test em `core`, como o resto da Fase 6):

### A. Aberturas (janelas)
- Toda parede com ≥ 5 blocos de vão livre (sem contar cantos/porta) tem pelo menos 1 janela.
- Janelas não ficam coladas ao chão nem ao teto (pelo menos 1 bloco de prancha acima e abaixo).
- Teste de propriedade: para toda casa gerada que passe `VoxelValidator`, toda sequência de
  `WALL` contígua de comprimento ≥ 5 numa mesma face contém ≥ 1 `Role.WINDOW`.

### B. Diversidade e contraste de material
- Mínimo de **4 materiais distintos visíveis do exterior** por casa (hoje: 2 — prancha e
  escada/mesma madeira; tronco e cobblestone contam pouco por serem finos). Candidatos baratos,
  sem mexer na massa:
  - `RIDGE` ganha um bloco de remate distinto da parede (ex. o tronco da paleta, ou um bloco de
    pedra clara) — 1 linha de código em `Palettes.wood`, zero risco estrutural.
  - `GABLE` (a platibanda entre beirais e telhado) ganha um acabamento diferente da parede do
    rés-do-chão (ex. tábuas verticais vs. prancha horizontal — já há bloco vanilla
    `*_planks`/variante, ou reaproveitar o próprio `*_log` na vertical).
  - Soleira da porta (`DOOR_LOWER`, à volta) em pedra, não prancha.
- Teste: contar `Set<ResourceId>` distintos nos papéis `built()` e exigir `size() >= 4`.

### C. Silhueta / proporção 3D
- Acima de um tamanho limiar (a definir — proposta: `max(width, depth) >= 9`), a casa ganha
  **pelo menos uma quebra de massa**: alpendre sobre a porta, recuo de 1 bloco numa secção da
  parede, ou um segundo nível de telhado (não precisa ser andar habitável, só silhueta). Não
  precisa ser o sistema de "várias salas" já planeado (esse é maior); só partir a caixa lisa.
- Proporção: razão altura-de-parede : maior lado não deve ficar < 0.25 nem > 0.8 (casa
  "achatada" ou "torre"), salvo decisão deliberada de estilo por paleta/nível.
- Teste: golden test em texto (como já existe) + uma propriedade geométrica simples sobre a
  bounding box dos papéis construídos.

### D. Telhado como elemento, não extensão da parede
- `ROOF`/`RIDGE` usam um bloco cuja textura real (não só o `ResourceId`) differencie de parede —
  hoje `*_stairs` e `*_planks` renderizam visualmente quase iguais (confirmado nos renders: a
  v2 do critério deve testar isto olhando para a textura do resource pack, não só o id do bloco,
  porque dois blocos distintos podem continuar a *parecer* um só). Isto é em parte um limite do
  resource pack usado para pré-visualizar (não tem textura de escada própria) — mas também vale
  a pena o telhado ganhar uma cor/material claramente distinta da parede nos dados do mod.

## 3. Ordem de implementação sugerida (do mais barato/seguro ao mais arriscado)

1. **B (remate do cume + platibanda + soleira)** — mexe só em `Palettes.java`, nenhuma mudança
   de massa nem de `VoxelValidator`; risco quase nulo, ganho visual imediato em todas as casas
   já existentes.
2. **A (janelas)** — novo `Role.WINDOW`, mexe em `voxelise()` e pede uma regra nova no
   `VoxelValidator` (uma janela não pode tapar o apoio nem a selagem — já coberto pelas checks de
   `support`/`sealing` se `WINDOW` for `Matter.SOLID` com uma variante vidro, ou `Matter.OPEN`
   com vidro sempre lá — a decidir). Teste de propriedade novo (secção 2.A).
3. **C (quebra de silhueta)** — o maior dos três: mexe em `Massing` e provavelmente nos
   critérios de `bed()`/`light()` (a sala deixa de ser sempre um retângulo perfeito). Só depois
   de A e B estarem testados e em vilas reais.

## 4. Decisões em aberto

- Limiar exato de "casa grande" para exigir quebra de silhueta (proposta: `>= 9`, a confirmar).
- Se `Role.WINDOW` é vidro sempre, ou varia por nível/paleta (ex. janela fechada com tábua nas
  casas de nível 1, vidro a partir do nível 2 — ligaria a Fase 7, progressão da vila).
- Se o item D fica só registado como limitação da ferramenta de preview, ou se o mod ganha um
  bloco de telhado com textura própria (custo maior, fora do escopo "reaproveitar paletas
  vanilla" que o resto da Fase 2/6 segue).
