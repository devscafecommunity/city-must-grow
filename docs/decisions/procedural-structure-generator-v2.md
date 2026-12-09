# Gerador procedural de estruturas — v2 do algoritmo

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.x)
Estado: proposta aceite para implementação faseada; 3 decisões de desenho fechadas por default
recomendado (sem resposta do operador a tempo — ver secção 8), revisitável a qualquer momento.

## 1. Contexto

A Fase 2 (Construção) resolveu construir vilas reaproveitando **templates NBT vanilla inteiros**
(`BuildingType.templatesFor`, um por bioma/estilo). Funciona e é barato, mas tem o teto óbvio:
nenhuma variação dentro do mesmo template, sem muros/postes/torres próprios, sem adaptação real
ao lote (a casa é o que o template já é, não o que o lote permite), e sem caminho para operações
incrementais (acrescentar andar, subir nível de muro) porque não há nenhum modelo simbólico por
trás do NBT — só blocos.

Este documento regista a v2 do algoritmo (symbolic-first, depois voxel) que substitui esse modo de
construção por um gerador próprio, pure-Java no `core`, com validação em duas camadas, perfis de
agente, e operações incrementais sobre uma receita determinística. O texto completo da proposta
(pipeline, modelo de dados, muros/postes/poços/torres, pontuação, testes) está arquivado em
`docs/decisions/procedural-structure-generator-v2-proposal.md` — este ficheiro só regista a
decisão, as integrações com o código existente e as questões fechadas.

## 2. Decisão

Substituir gradualmente `BuildingType` + templates NBT por um gerador procedural próprio,
mantendo os templates vanilla como *fallback* enquanto cada `TipoDeEstrutura` não tiver gerador
equivalente (migração tipo a tipo, nunca tudo de uma vez — ver secção 7, ordem de implementação).

## 3. Encaixe na arquitetura atual

- Tudo em `core` (pure Java, sem Minecraft), como o `LotPlanner` já faz: grelha `short[]` densa,
  sem objeto por bloco. A paleta (papel semântico → `BlockState`) é a única fronteira que conhece
  blocos reais, e vive em `common`/`client-common` consoante precise de paleta cliente.
- **Colisão de nome:** já existe `core.economy.Recipe` (receita de crafting, input→output). A
  "Receita" da proposta (operações + seed + versão do gerador) deve chamar-se outra coisa no
  código — `StructureRecipe` ou `BuildPlan` — para não colidir nem confundir com `Recipe`
  existente. Decisão: `StructureRecipe`.
- `BuildingType` ganha um campo opcional `generator` (id de `TipoDeEstrutura`) a par de
  `byLandscape`/`fallback`; se presente, o construtor tenta gerar primeiro e só cai para templates
  NBT se o gerador rejeitar (sem seed viável) — mesma filosofia de fallback que já existe por
  bioma.
- Pipeline de falha precoce encaixa diretamente no `LotPlanner`: hoje ele já decide "cabe/não cabe"
  por lote; a v2 troca esse boolean por K candidatas simbólicas pontuadas antes de tocar em
  blocos, reaproveitando o `Site`/`Ground` que o planeador já calcula.
- RNG por fase: usa o mesmo padrão que `SimRandom` já estabeleceu para a vila (determinismo
  auditável, R0.13) — aqui à escala da estrutura (`rng(fase, id, contador)`), não da vila.
- Validação por perfil de agente generaliza o que a Fase 3 (Defesa) já precisa de pontos de
  interesse e rondas (`DefenseScan`, âncoras de arqueiro) — as "âncoras semânticas" do `Plan` são o
  mesmo conceito que a Utility AI já consome para guardas.

## 4. Testes e GameTests

Segue o padrão já estabelecido (`GrowthGameTests.shippedTemplatesAreBuildableAtAFairPrice`):
propriedades no `core` primeiro (grafo ligado, camas ≥ N, apoio, luz, selagem, custo > 0,
determinismo — tudo testável sem Minecraft), golden tests em texto, e só os GameTests mínimos para
confirmar que a emissão de blocos no mundo bate com o plano simbólico. Atenção ao R0.18 (grid de
GameTest): qualquer GameTest novo desta funcionalidade pode reativar o flake de posicionamento —
isolar e confirmar como o documentado antes de assumir bug de lógica.

## 5. Desempenho

Meta ≤ 20 ms por estrutura fora da thread do servidor, mesmo critério que já rege o `LotPlanner`
(2–8 ms medidos, 1 vez por dia por vila ativa) — a v2 deve ficar na mesma ordem de grandeza porque
a rejeição precoce (camada simbólica) é o que torna isto viável antes de voxelizar.

## 6. Extensibilidade

Interfaces públicas (`Primitiva`, `Regra`, `Validador`, `Pontuador`, `Paleta`, `TipoDeEstrutura`)
seguem o mesmo princípio Open/Closed já usado em `BuildingType`/economia por data pack
(`citymustgrow/building/*.json`, `citymustgrow/price/*.json`). A gramática do programa fica em
Java no `core` na v1 (ver secção 8) e migra para data pack quando a "casa mínima" estiver validada
e estável — evita desenhar um schema antes de saber que formas ele precisa de expressar.

## 7. Ordem de implementação (adotada do documento de proposta, sem alterações)

1. Casa mínima: caixa, telhado de duas águas, porta, uma cama, validador (apoio, caminho, altura,
   selagem) e `StructureRecipe` determinística.
2. Fachadas e janelas com ritmo, luz por cobertura.
3. Planta com várias salas e programa.
4. Variantes de telhado e andares, pontuação com K candidatas.
5. Terreno (pisos desnivelados, estacas).
6. Poço, poste de luz, posto de vigia (substitui o item roadmap em aberto da Fase 3).
7. Muros por níveis e âncoras para a defesa.
8. Operações incrementais e reparação.

Cada item só avança para o roadmap principal (`docs/roadmap.md`) quando tiver testes de
propriedade a passar — ver a nova Fase 6 nesse ficheiro.

## 8. Decisões em aberto — fechadas por default recomendado

Perguntadas ao operador, sem resposta a tempo; adoto o default já proposto no documento original e
registo aqui para revisão fácil. Qualquer uma pode reabrir com evidência em contrário.

1. **Gramática em Java ou data pack já na v1?** → **Java no `core` primeiro.** Mesma lógica do
   resto do mod: provar a forma antes de versionar um schema (`R1.3` já exige validação cara de
   schema para data packs existentes; não vale a pena duplicar esse custo numa gramática que ainda
   vai mudar de forma nas primeiras 2-3 iterações da "casa mínima"). Migra para data pack no passo
   3-4 da ordem de implementação, reaproveitando o padrão de `citymustgrow/building/*.json`.
2. **Paleta por stock disponível ou fixa por estilo/bioma?** → **Por stock disponível.** Já é como
   o resto da economia de construção funciona (`material_cost/*.json`, orçamento como restrição
   dura na Fase 2) — ter a paleta decidir por bioma mas ignorar o stock da vila quebraria essa
   consistência e o "encaixe"/"custo" da pontuação (secção 5 da proposta) perderia sentido sem
   stock real a condicionar a escolha de materiais.
3. **Blocos próprios na paleta desde a v1?** → **Sim.** Já estava decidido em
   `docs/decisions/server-client-transition.md` secção 4: "Blocos e itens próprios: o contrato como
   item ou bloco, o posto de mercado e os postes de luz. **O gerador de estruturas pode usá-los na
   paleta.**" Esta pergunta já tinha resposta registada antes deste documento existir; mantém-se.

## 9. Impacto no roadmap

Ver nova "Fase 6 — Gerador procedural de estruturas" em `docs/roadmap.md`, com a ordem da secção 7
como checklist. A Fase 2 (`BuildingType`/templates NBT) não é removida: fica como fallback até cada
`TipoDeEstrutura` ter gerador próprio testado.

## 10. Passo 1 implementado (casa mínima): o que se decidiu ao fazer

Registo do que o código do passo 1 fixou, onde a proposta deixava em aberto ou o código atual
pedia outra coisa. Detalhe técnico em `docs/architecture.md`, secção "Gerador de estruturas".

1. **A receita vive no id do blueprint**, não num registo novo por obra. As obras em curso
   (`Construction.State`), as obras feitas (`WorksSavedData.Work`), as reparações e a inspeção já
   conhecem um edifício só pelo id, e o `Look` (lote 8) já guarda o estilo e a cor no id. Um id
   gerado (`citymustgrow:generated/house/v1/7x9/oak/<seed>`) resolve-se em
   `TemplateBlueprints.find` voltando a gerar: nenhum formato de save mudou. As operações
   incrementais (passo 8) acrescentam segmentos ao id ou, se ficar comprido de mais, um registo
   por obra: decide-se nesse passo.
2. **A reparação continua a ser por comparação com o blueprint** (`LevelRepairs`), como nos
   templates: o blueprint regenera-se da receita. O "registo de danos" da proposta fica para o
   passo 8; o que já protege as alterações do jogador é a regra existente (só se repõe o que falta
   e só o que é natural é substituído).
3. **Corre na thread do servidor.** O mod não tem execução assíncrona e uma casa gera-se e
   verifica-se em 0,07 a 0,3 ms (medido). "Fora da thread" só volta a ser questão com K candidatas
   (passo 4).
4. **Paleta por stock, gravada na receita**, mais a cor da vila pelo `Look`. Sem estilo de
   paisagem por agora: como os dois se combinam decide-se com as fachadas (passo 2).
5. **O gerador vive em `core.structure`**, acima de `core.building` e abaixo de `core.app`
   (regra ArchUnit nova). Não vê `core.planning`: o terreno real entra no passo 5 como dado do
   pedido (`Site`), não como dependência.
6. **O piso fica ao nível do terreno.** A camada de baixo de um lote substitui o bloco de cima do
   chão (`Lot.origin.y` é o Y do chão), por isso a porta abre diretamente para o terreno, sem
   degrau.
7. **Muros, postes de luz e torres já existem** (`core.defense.Walls` e `Lamps`, torres de
   arqueiro), ao contrário do que a secção 1 dá a entender. Os passos 6 e 7 são, por isso,
   migrações para o gerador, a avaliar pelo que acrescentam ao que já funciona.

## 11. Versão 2 da casa (progressão da vila, passo 6): o que se decidiu ao fazer

As vilas passaram a construir as casas do gerador (`docs/decisions/village-progression.md`, passo
6). Para isso a casa cresceu, fora da ordem da secção 7: tem partes dos passos 2, 3, 4 e 8.

1. **A forma entra na receita.** `StructureRecipe` ganhou `floors` e `beds`, e o id passou a
   `generated/house/v2/7x9/1f1b/oak/<seed>`. A versão 1 deixou de existir (nunca foi construída
   por uma vila fora do comando de debug, e o projeto não mantém compatibilidade).
2. **A operação incremental é a mesma receita com outra forma** (passo 8, em parte). Como cada
   fase tira do seu fluxo, a receita com mais uma cama, mais um andar ou outra paleta mantém a
   caixa, a porta, as janelas e a primeira cama. Não foi preciso registo por obra nem segmentos
   novos no id: a melhoria é `recipe.formed(andares, camas).in(paleta)`, e a obra de melhoria que
   já existia (passo 5 da progressão) troca só os blocos que mudam.
3. **Janelas por regra, sem sorteio** (passo 2, em parte): a um compasso par contado das duas
   pontas de cada parede. A luz continua a ser uma tocha por piso; a luz por cobertura fica por
   fazer.
4. **Segundo andar com um lanço direito encostado a uma parede** (passo 4, em parte). O villager
   do jogo não planeia caminho por escadas de mão, por isso são degraus (blocos de escada), um por
   nível, com o poço aberto no soalho. O validador já tratava degraus como blocos de um de altura;
   só a altura livre passou a ser verificada em todos os pisos. Debaixo do segundo degrau fica um
   bloco cheio, porque aí não se cabe de pé. Com paredes de 4 o lanço tem 5 degraus e não cabe
   numa casa de 7: a receita dá "inviável" no passo `STAIRS` e a vila pede a seguinte, mais larga.
5. **Várias camas sem várias salas** (passo 3, em parte): as camas são postas uma a uma, cada uma
   onde não corta o caminho às anteriores nem ao pé da escada. Salas ficam por fazer.
6. **Paleta pela paisagem e pelo nível, não pelo stock.** Revê a decisão 2 da secção 8: a
   progressão pede que a vila se leia pelo nível (madeira, pedra, tijolo), e o estilo por paisagem
   já existia (`Style`). O stock continua a limitar pelo custo: a vila paga a casa como paga um
   template. `Palettes.forStock` fica só para quem o quiser usar.
7. **Telhado plano no deserto.** A paleta de arenito diz que a casa acaba em terraço
   (`Palette.flatRoofed`): é como o deserto constrói e poupa as empenas.

