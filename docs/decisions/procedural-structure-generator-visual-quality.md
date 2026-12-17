# Gerador procedural de estruturas — critério mínimo de interesse visual

Projeto: City Must Grow — segue `docs/decisions/procedural-structure-generator-v2.md` (Fase 6).
Estado: proposta, baseada em evidência visual real (renders do `HouseGenerator` v1 e de uma
referência externa, via a ferramenta `minetest/`), a aprovar antes de mexer em
`HouseGenerator.java`.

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

## 2. Referência externa: o que torna uma construção interessante

O utilizador trouxe um `.schem` de terceiros (referência visual apenas — **não é importado nem
copiado no mod**, só analisado com `minetest/` para extrair princípios). É uma sequência de 8
torres/pavilhões fantásticos (351×66×51, 138 blocos distintos na paleta, a maior parte do volume
sobre plataformas de betão/`concrete`). Analisado em texto (contagem de blocos, bounding box) e
visualmente (render isométrico texturado, ver `minetest/docs/examples/` para o método).

Padrões concretos que fazem a diferença, generalizáveis sem copiar a forma:

1. **Massa em patamares (tiered massing)**: cada "andar" é mais estreito que o de baixo (como um
   pagode), com o telhado de cada patamar a fazer de alpendre/beiral do patamar de cima. É o
   oposto exato do defeito 3 da secção 1 (caixa única esticada) — a lição não é "um segundo
   telhado", é **reduzir a pegada a cada nível**.
2. **Paredes em treliça/lattice**: em vez de parede 100% sólida, uma grelha diagonal de postes
   (log) e vigas (fence) com vão **vazio** entre eles — o contraste vem do que falta, não só do
   que está lá. É uma alternativa (ou complemento) às janelas pontuais da secção 2.A: ritmo por
   **espaço negativo**, não só por recorte pontual.
3. **Material por patamar, não por papel único**: cada nível troca de madeira/pedra, em vez de
   uma paleta de madeira única para a casa inteira (hoje: `Palettes.wood` é um valor só por
   `StructureRecipe`). Isto é uma mudança de modelo maior que o item B da secção 3 (que só dá
   contraste por `Role`, não por altura) — fica registado como extensão futura, não bloqueia B.
4. **Vegetação integrada**: folhagem (`leaves`/`fern`) encostada à estrutura quebra a silhueta
   geométrica sem exigir geometria nova — barato de pôr num gerador (nascer folhagem nos cantos
   do telhado/base), caro de pôr bem (não pode tapar porta/janela nem a selagem).
5. **Acento vertical fino**: um poste/chaminé isolado, mais alto que o resto, quebra o perfil
   horizontal da silhueta — barato (1 coluna de blocos), mesmo princípio que `Role.LIGHT` já usa
   para iluminação, só que pensado para silhueta em vez de função.

## 3. Critério mínimo proposto (testável, ao estilo dos testes já existentes)

Cinco eixos agora (A-D já estavam propostos; E vem da referência externa), cada um com uma regra
objetiva e uma forma de a testar sem Minecraft (propriedade ou golden test em `core`, como o
resto da Fase 6):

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
  parede, ou um segundo nível de telhado (não precisa ser andar habitável, só silhueta). A
  referência externa (secção 2.1) sugere a versão mais barata disto: **reduzir a pegada a cada
  nível** em vez de só variar o telhado.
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
- **Regra (feita, `feat/telhados-com-beiral`): nenhum telhado inclinado acaba rente a uma
  parede.** Passa um bloco além de cada parede lateral (beiral) e de cada empena (cobertura da
  empena), em todos os tamanhos.
  - É uma falha do `VoxelValidator` (`FLUSH_ROOF`). Todos os geradores passam por ele, por isso a
    regra vale para qualquer construção com telhado, incluindo as que vierem depois.
  - O que não é parede não conta: um beiral pode assentar nos seus postes, e um telhado que acaba
    contra uma parede mais alta (uma torre) não está rente. Os telhados planos do deserto ficam de
    fora.
  - **Casa:** o beiral e a cobertura da empena passaram a existir sempre (antes só a partir de 7 de
    largura e 10 de comprimento). Sob telhado inclinado uma casa tem agora 7 de lado no mínimo
    (`HouseGenerator.MIN_SLOPED`). A do deserto continua a poder ter 5.
  - **Tamanhos pedidos:** os edifícios passaram a pedir tamanhos maiores, e `Structures.design`
    nunca desce abaixo do mínimo do gerador para a paleta (`StructureGenerator.minSize(palette)`).
    - casa: 7–9;
    - casa melhorada: 7–11;
    - casa de dois andares: 7–11 × 10–12;
    - oficinas: 10–12.
  - **Outros geradores corrigidos:**
    - o campanário do salão passou a ter um telhado de quatro águas que passa um bloco além dos
      postes (`HallGenerator` v2);
    - na catedral, o beiral das naves laterais já não pára um bloco antes da torre
      (`ChurchGenerator` v2; a capela e a igreja ficam iguais).
  - **Versões:** subiram `HouseGenerator` 6, `WorkshopGenerator` 2, `HallGenerator` 2 e
    `ChurchGenerator` 2. O que já está construído foi feito com a versão anterior.

  ![Casas, oficinas e salão com beiral](img/telhados-com-beiral.png)

### E. Ritmo por espaço negativo (treliça/lattice)
- Opcional por nível/estilo (não substitui A nem B): uma secção de parede pode ser gerada como
  grelha de postes + vigas com vão vazio em vez de sólida — desde que `VoxelValidator.sealing`
  continue a passar (uma treliça não sela a casa contra o tempo; isto só serve para alpendres,
  varandas e estruturas acessórias abertas, nunca para a parede que fecha o quarto da cama).
- Teste: golden test de uma estrutura-exemplo com treliça, confirmando que `sealing` continua a
  falhar como esperado se a treliça for usada onde não devia (parede exterior fechada).

## 4. Ordem de implementação sugerida (do mais barato/seguro ao mais arriscado)

1. **B (remate do cume + platibanda + soleira)** — mexe só em `Palettes.java`, nenhuma mudança
   de massa nem de `VoxelValidator`; risco quase nulo, ganho visual imediato em todas as casas
   já existentes.
2. **A (janelas)** — novo `Role.WINDOW`, mexe em `voxelise()` e pede uma regra nova no
   `VoxelValidator` (uma janela não pode tapar o apoio nem a selagem — já coberto pelas checks de
   `support`/`sealing` se `WINDOW` for `Matter.SOLID` com uma variante vidro, ou `Matter.OPEN`
   com vidro sempre lá — a decidir). Teste de propriedade novo (secção 3.A).
3. **C (quebra de silhueta, versão "reduzir pegada por nível")** — o maior dos três originais:
   mexe em `Massing` e provavelmente nos critérios de `bed()`/`light()` (a sala deixa de ser
   sempre um retângulo perfeito). Só depois de A e B estarem testados e em vilas reais.
4. **E (treliça)** — só faz sentido depois de existir alguma estrutura acessória (alpendre da
   versão de C) onde aplicar; não é prioridade isolada.

## 5. Decisões em aberto

- Limiar exato de "casa grande" para exigir quebra de silhueta (proposta: `>= 9`, a confirmar).
- Se `Role.WINDOW` é vidro sempre, ou varia por nível/paleta (ex. janela fechada com tábua nas
  casas de nível 1, vidro a partir do nível 2 — ligaria a Fase 7, progressão da vila).
- Se o item D fica só registado como limitação da ferramenta de preview, ou se o mod ganha um
  bloco de telhado com textura própria (custo maior, fora do escopo "reaproveitar paletas
  vanilla" que o resto da Fase 2/6 segue).
- Se "material por patamar" (secção 2.3) vira um eixo F formal nesta ronda ou fica para uma
  revisão de `Palette`/`Palettes` maior (muda o modelo de dados: uma paleta por `StructureRecipe`
  passaria a várias, por nível de altura) — proposta: adiar, é a mudança mais estrutural das
  listadas e nenhuma das outras depende dela.
