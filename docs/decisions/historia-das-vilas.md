# História das vilas: ascensão, declínio e lore

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.11)
Estado: **aceite** (2026-12-17). Feito: a primeira parte do declínio (secção 13) e a primeira fatia
da crónica em prosa (passo 6, em [`lore-e-cronicas.md`](lore-e-cronicas.md)). A ordem de
trabalho está na secção 10.
Proposta original, sem edição: [`historia-das-vilas-proposal.md`](historia-das-vilas-proposal.md).

## 1. Objetivo

Hoje as vilas só crescem. A proposta junta três coisas:

1. **Declínio.** Como no mundo real, uma vila pode estagnar, entrar em crise, encolher, ser
   abandonada e ficar em ruínas.
2. **História procedural.** Cada vila gerada no mundo tem um passado calculado só com matemática,
   a partir da seed e da posição: um circuito fechado de valores determinísticos. Sem simular dia a
   dia e sem gerar blocos que ninguém vê, o mundo pode ter impérios, cidades no apogeu, reinos
   falidos e aldeias abandonadas, cada tipo com uma probabilidade.
3. **Lore sem LLM.** Crónicas, nomes e conversas dos villagers saem dos factos dessa história, com
   cadeias de Markov e texto escrito com antecedência.

Isto continua a [geração das vilas](geracao-de-vilas.md) (Fase 9). Lá, a idade da vila já era uma
função pura de seed e posição (secção 5). Aqui essa idade passa a ser uma história inteira, com
subidas e quedas.

## 2. O que já existe e se aproveita

- **Determinismo**: o `SimRandom` (SplitMix64, `fork(salt)`) e a regra de que o `core` não tem
  relógio nem aleatoriedade própria. Uma história é um `SimRandom` bifurcado por seed e posição.
- **Simulação** online ≡ catch-up offline (`VillageSimulator.advanceTo`). Já há perdas: a fome
  faz gente sair (`Feeding`) e há racionamento.
- **Ciclo de vida** (R0.3, `Lifecycle`): ativa, dormente, abandonada, dissolvida, contado pelos
  dias sem ninguém.
- **Nível e prosperidade** (`VillageLevel`, `rules.Prosperity`), com contadores por janela de dias.
- **Crónica** (`village.Chronicle`): entradas com chave de tradução, dia e um número.
- **Receitas puras** (`core.structure`): tipo, medidas, paleta e seed dão sempre os mesmos blocos.
  São executadas pelo worldgen (`FoundingHallPiece`) e pelo construtor físico.
- **Conversas** ([`conversas-e-relacoes.md`](conversas-e-relacoes.md)): linhas escolhidas de forma
  determinística por pessoa, dia e tema, com chaves de tradução e argumentos.
- **Nomes** (`naming.VillageNamer` por prefixo e sufixo; `village.PersonNamer`).
- **Cliente obrigatório** ([`server-client-transition.md`](server-client-transition.md)): o
  cliente tem sempre o mod e as traduções, por isso o texto pode ser montado no cliente, na língua
  do jogador.

## 3. Revisão da proposta

| Ponto da proposta | Decisão | Porquê |
|---|---|---|
| As vilas também decrescem | **Sim**, também no jogo vivo (secção 4) | Se só o worldgen fizer reinos falidos, a vila gerada e a vila viva deixam de obedecer às mesmas regras |
| Gerar as vilas de forma procedural e calcular os estados com matemática, num circuito fechado | **Sim** (secção 5) | Já é a forma do `core`: funções puras de seed, sem relógio |
| "Sem simular tudo" | **Sim, até ao primeiro contacto** | Depois de adotada, a vila é a simulação viva, porque o que os jogadores fazem não cabe numa fórmula. A história dá o passado e o estado inicial; o futuro joga-se |
| Super vila de nível 100 | **Sim, com hierarquia** (secção 8) | Uma estrutura do jogo só chega a ~8 chunks do início. Um império é um plano de região com várias estruturas, não uma estrutura enorme |
| x% de impérios, vilas abandonadas, reinos falidos | **Sim**, por data pack | As percentagens são a forma da cadeia, testadas por amostragem (secção 5.4) |
| Cadeias de Markov | **Sim, sobre os acontecimentos e os nomes**; não sobre as palavras das frases | Ver secção 7: um Markov de palavras soa bem por pedaços, mas não segue um fio nem põe os factos certos |
| Texto gerado com IA para alimentar a cadeia | **Sim, offline**: para escrever muitas variantes dos modelos, revistas antes de entrarem | Nada de LLM em jogo; o corpus vai com o mod e é versionado |
| Dar lore a tudo | **Sim** | A lore lê a mesma história que decide o estado da vila: o que se conta aconteceu mesmo |

## 4. Declínio no jogo vivo

Regras novas no `core`, com o mesmo `advanceTo` de sempre:

- **Condição da vila** (`village.Condition`): florescente, estável, em declínio, em crise,
  decadente. Sai da tendência da prosperidade e da população nas janelas de dias que já existem.
  É o que o atril, o HUD e a crónica mostram ("Cidade em declínio").
- **Emigração.** Além da fome, a prosperidade baixa durante muito tempo faz gente partir. Se houver
  vilas na rede, vai para a mais próxima que tenha camas livres (as pessoas mudam de vila, não
  desaparecem); senão, sai do mundo. Fica registado na crónica.
- **Manutenção.** Cada edifício custa um pouco de material por semana (madeira, pedra, conforme a
  paleta). Sem esse material, o edifício ganha desgaste, de 0 a 3. O desgaste aparece nos blocos
  através do executor de desgaste (secção 6). Reparar passa a ser uma necessidade (`maintenance`)
  na escada do `GrowthNeeds`, como as outras.
- **O nível pode descer.** Isto muda uma regra de
  [`village-progression.md`](village-progression.md) §3 ("o nível só sobe"). Uma vila cujos
  requisitos de nível falham durante `decline.level_fall_after_days` dias seguidos (20 por omissão)
  desce um nível. A histerese evita que um raid tire o nível a uma cidade. O **pico** fica guardado
  na vila para a lore e para os títulos ("antiga capital"). Os edifícios de um nível perdido ficam
  de pé e são reparados, mas a vila não ergue mais nenhum até voltar a subir.
- **Abandono e ruína.** O ciclo de vida da R0.3 mantém-se. Uma vila **dissolvida** sai do registo
  mas os edifícios ficam no mundo. Ruína é o nome desses edifícios sem dono.
- **Refundar.** Colonos (Fase 2, colonos) ou um sino posto pelo jogador numa ruína fundam lá uma
  vila. Os lotes de pé são adotados como os da câmara gerada (`GeneratedHall`), e a crónica abre
  com o passado do lugar.
- **Interruptor**: `decline.enabled` (sim por omissão). Desligado, o comportamento é o de hoje:
  só a fome faz partir e o nível só sobe.

## 5. A história procedural

### 5.1 Forma

```
historia = Historia.de(seed do mundo, região, célula da vila, paisagem)
```

Pacote `core.history`, puro (sem Minecraft, sem relógio; verificado pelo ArchUnit).

- **Fases** (`Phase`): fundação, crescimento, apogeu, estagnação, crise, recuperação, declínio,
  abandono, ruína.
- **Uma cadeia de Markov sobre as fases.** Cada passo é uma **era** com duração em anos de jogo,
  sorteada. A fase seguinte é escolhida pelos pesos de transição da fase atual. Os pesos vêm do
  data pack e mudam com a paisagem e com a fase da região (secção 8): num reino em queda, as vilas
  caem mais.
- **Acontecimentos** em cada era, sorteados da tabela da fase: peste, fome, raid, incêndio, guerra
  com uma vizinha, rota comercial aberta ou perdida, filão descoberto, colónia fundada. Cada
  acontecimento tem efeitos sobre o estado abstrato (população, prosperidade, edifícios perdidos,
  nível) e uma chave de crónica.
- **Estado final** (`Fate`): nível, pico, condição, população, prosperidade, edifícios de pé,
  edifícios em ruína com o desgaste de cada um, stock inicial e guarnição.
- **Custo limitado.** No máximo `history.max_eras` eras (12 por omissão) e poucos acontecimentos
  por era: microssegundos, sem alocar mundo. A história não se guarda: recalcula-se da seed sempre
  que é precisa (adoção, livro da vila, conversas).

### 5.2 O circuito fechado

O que torna barato "simular tudo com matemática" é ninguém precisar de simular dias.
O estado de uma vila em qualquer ano da sua história lê-se diretamente: percorre-se a lista de
eras e soma-se o efeito dos acontecimentos até esse ano. A simulação diária só começa quando a
vila é adotada, e começa a partir desse estado.

### 5.3 Coerência com o jogo vivo

A cadeia é um resumo das regras da secção 4, não uma cópia delas. O que se garante, e se testa:

- **Validade**: todo o `Fate` que a cadeia produz é um estado em que a vila viva pode estar.
  Propriedade jqwik: adotar um `Fate` qualquer e simular 60 dias não parte nenhum invariante
  (população ≤ camas, stock ≥ 0, nível ≤ pico, edifícios de pé ⊆ planta).
- **Tendência**: uma vila adotada em declínio continua a decair se nada mudar, e uma no apogeu
  não cai logo sem causa. Os efeitos dos acontecimentos ficam calibrados contra a simulação.

### 5.4 Distribuição

As metas por omissão (afináveis no data pack) para o que o jogador encontra:

| Resultado | Meta |
|---|---|
| Aldeia viva, modesta (nível 1–2) | 45% |
| Vila a crescer ou estável (nível 3–4) | 22% |
| Cidade no apogeu ou centro de reino (nível 5–6) | 8% |
| Decadente ou em crise (qualquer nível, a encolher) | 15% |
| Abandonada ou em ruínas | 10% |

Um teste amostra 10 000 posições e confere cada meta com tolerância. Quem mudar os pesos no data
pack vê, num `debug history stats`, as percentagens que os pesos dão.

## 6. Desgaste e ruínas: o terceiro executor das receitas

A [proposta da geração](geracao-de-vilas-proposal.md) previa três executores das receitas:
worldgen, construtor e reparação. O desgaste é o quarto modo, e o mais barato:

- `structure.Decay`: recebe a saída de uma receita, a seed, o desgaste (0–3) e a paisagem, e
  transforma cada bloco por um hash da sua posição. Assim o resultado não depende da ordem por que
  os chunks são gerados.
- **Regras por ordem**: o telhado cai antes das paredes (de cima para baixo); o vidro parte; as
  tábuas apodrecem; a pedra ganha musgo e rachas; crescem trepadeiras, teias e erva lá dentro. As
  tabelas de troca (`cobblestone → mossy_cobblestone`, ...) vêm do data pack, por paisagem
  (areia no deserto, neve na tundra).
- **A mesma função em três lugares**: o worldgen (uma vila gerada decadente ou em ruínas), o jogo
  vivo (o desgaste da manutenção em falta) e a reparação (o construtor sabe o que falta porque
  conhece a receita e o desgaste).

## 7. Lore: texto sem LLM

### 7.1 Factos, nomes e texto

Separar três coisas é o que torna a lore fiável:

| Camada | Fonte | Onde corre |
|---|---|---|
| **Factos** (quem, o quê, quando, quanto) | A história (secção 5) e a crónica viva | Servidor (`core`) |
| **Nomes** (vilas, reinos, pessoas, acontecimentos: "a Peste de Ervedal") | Markov de letras por cultura | Servidor, iguais para todos os jogadores |
| **Texto** (crónicas, inscrições, conversas) | Gramáticas por língua, com os factos nos lugares | Cliente, na língua do jogador |

### 7.2 Nomes por Markov

- `naming.MarkovNamer`: uma cadeia de letras de ordem 2–3, treinada no carregamento a partir de
  listas de nomes por cultura e paisagem no data pack. É pequena (milhares de entradas) e rápida.
- Sorteio determinístico com o `SimRandom`. Rejeita nomes curtos ou longos de mais, nomes já
  usados no mundo, nomes iguais aos da lista de treino e nomes que estão numa lista de palavras
  proibidas.
- O `VillageNamer` de hoje (prefixo e sufixo) fica como alternativa e como recurso quando uma
  cultura não tem lista.

### 7.3 Texto por gramáticas

- Uma gramática por língua, nos recursos do cliente (`assets/citymustgrow/lore/<língua>/*.json`).
  Cada símbolo tem alternativas com peso. Os espaços para os factos têm **género e número**, porque
  em português "a vila foi tomada" e "o burgo foi tomado" não se escrevem da mesma maneira.
- Expansão determinística: o servidor manda os factos e uma seed, e o cliente expande. A mesma
  crónica lê-se sempre igual, e cada jogador lê-a na sua língua.
- Onde a IA entra: **offline**, a escrever muitas variantes de cada símbolo. O texto é revisto e
  versionado como qualquer recurso. Nada corre em jogo.
- Um servidor que queira outra lore troca a gramática num resource pack.

### 7.4 E o Markov de palavras?

Treinar uma cadeia de palavras com texto gerado por IA dá frases que soam bem por pedaços mas não
seguem um fio, não metem o nome nem o ano certos, e em português falham concordâncias. Fica como
**spike** (secção 10, passo 6): o mesmo conjunto de factos é contado pela gramática e por um Markov
de ordem 2 e 3, e decide-se lendo os dois lado a lado. Se o Markov ganhar em variedade sem perder
os factos, entra só para frases de cor ("o vento soprava do norte..."), nunca para as que levam
factos.

### 7.5 Onde a lore aparece

- **Livro da vila**, separador *Crónica*: o passado gerado ("Fundada no ano 12 por colonos de
  Vale Escuro; a peste do ano 40 levou metade...") seguido da crónica viva.
- **Conversas**: o tema *Novidades* fala do presente. Um tema novo, *O passado*, conta histórias da
  vila, e quanto mais velha a pessoa, mais sabe. Os *Rumores* passam a falar de reinos e ruínas
  próximos.
- **Ruínas**: livros em baús, placas e estandartes gastos com o nome da vila que ali houve.

## 8. Regiões e reinos

- O mundo divide-se em **regiões** (células de `history.region_size` blocos, 2048 por omissão).
  Cada região tem a sua própria história (outra cadeia, à escala de reinos): terra de ninguém,
  reino em formação, império, reino falido, terras devastadas. O resultado condiciona os pesos das
  histórias das vilas que lá ficam.
- **Um império não é uma estrutura enorme.** O plano da região (capital, cidades vassalas,
  estradas) é uma função pura da seed da região. Cada cidade é uma estrutura própria que lê esse
  plano, e uma capital divide-se em **bairros**, cada um com a sua estrutura e o seu início, dentro
  do alcance do jogo. Este é o ponto de mais risco e fica para último, com um spike (alcance das
  peças, custo no `findGenerationPoint`, `/locate`).
- Os reinos ligam-se ao que já existe: as vilas de um reino gerado são uma linhagem, como as das
  colónias (`village-progression.md` §9), e a capital é a vila de nível 6 dessa linhagem.
- **Nível 100**: os níveis são data pack (`citymustgrow/level/<n>.json`) e um servidor pode ter
  mais. O mod continua a trazer 6. O "império" é uma questão de escala da região, não de número de
  nível.

## 9. Encaixe na arquitetura

- `core.history` (novo): `Phase`, `Era`, `HistoryEvent`, `History`, `HistoryChain`, `Fate`,
  `RegionHistory`. Regras (pesos, tabelas de acontecimentos, efeitos) em data pack,
  `data/<ns>/citymustgrow/history/*.json`.
- `core.village`: `Condition`, o pico do nível, a descida de nível com histerese.
- `core.sim`: `Emigration`, `Upkeep` (manutenção e desgaste). Entram na lista de sistemas do
  `StandardSystems`.
- `core.app`: a necessidade `maintenance` no `GrowthNeeds`; a adoção de um `Fate` (estado inicial).
- `core.structure`: `Decay`.
- `core.naming`: `MarkovNamer`.
- `core.lore` (novo): o motor de gramáticas, puro, usado pelo cliente. As gramáticas vão nos
  `assets`.
- `common.worldgen`: o plano lê o `Fate` para escolher o que pôr e com que desgaste; a adoção
  aplica o `Fate`.
- Protocolo: a crónica passa a mandar factos e seed (sobe a versão do protocolo).
- `debug history <x> <z>` (a história de uma posição) e `debug history stats` (a distribuição).
- SavedData: o pico, a condição e o desgaste por lote. Formato novo, sem migração (decisão do
  projeto).

## 10. Ordem de trabalho

Um PR por passo; cada passo fica jogável sozinho.

1. **Este documento.**
2. **Declínio no jogo vivo** (secção 4): condição, emigração, manutenção e desgaste em número, nível
   que desce com histerese e pico guardado, `decline.enabled`. *Pronto quando:* um GameTest leva
   uma vila de nível 3 sem comida nem material a nível 2, com a crónica a contar porquê, e o
   interruptor desligado repõe o comportamento de hoje.
3. **História pura** (secção 5): `core.history`, data pack, `debug history`. O `Fate` escolhe quantos
   passos de crescimento a vila gerada já deu ([`formula-das-vilas.md`](formula-das-vilas.md)). *Pronto quando:* os
   testes de determinismo, distribuição e validade (5.3 e 5.4) passam.
4. **Desgaste e ruínas** (secção 6): `Decay` nos três executores; o worldgen gera a vila no estado
   do seu `Fate` (uma câmara gasta, uma vila abandonada). *Pronto quando:* o teste de independência
   da ordem dos chunks passa com desgaste e há fotos de uma vila decadente e de uma ruína.
5. **Nomes por Markov** (secção 7.2).
6. **Crónica e lore** (secção 7): gramáticas PT-PT e EN, livro da vila, tema *O passado*, livros nas
   ruínas, spike do Markov de palavras.
7. **Regiões e reinos** (secção 8): spike de alcance e custo, depois o plano de região e os bairros.

## 11. Decisões

1. **A vila viva decai?** Sim, atrás de `decline.enabled`.
2. **O nível desce?** Sim, com histerese de 20 dias e o pico guardado.
3. **Língua da lore.** A do jogador, montada no cliente. PT-PT e EN primeiro.
4. **Markov.** Para os acontecimentos (a cadeia de fases) e para os nomes. Para o texto, gramáticas;
   o Markov de palavras só entra se ganhar o spike, e nunca nas frases com factos.

## 12. Riscos

- **Equilíbrio**: uma cadeia mal calibrada dá vilas adotadas que caem logo ou nunca caem. O teste
  de tendência (5.3) e `debug history stats` são a proteção.
- **Custo do worldgen**: o `/locate` e os mapas procuram vilas em centenas de chunks. Por isso a
  história é limitada em eras, e o plano só a calcula quando uma vila é mesmo posta.
- **Texto em português**: as concordâncias exigem que os factos levem o género e o número. Sem
  isso, as gramáticas falham como o Markov.
- **Explosão de escopo**: os reinos (passo 7) são o que mais pesa e ficam por último. Os passos 2 a
  6 valem sem eles.

## 13. Feito: declínio, parte 1

O passo 2 da secção 10 foi dividido em dois PRs. O primeiro, `feat/declinio-das-vilas`:

- **O nível desce** (`VillageProgress.decline`): uma vez por dia da vila, e só nos dias em que é
  vista, julga-se se os requisitos do nível atual se cumprem. Ao fim de
  `decline.level_fall_after_days` dias seguidos em falta (20), a vila desce um nível. Fica na
  crónica (`level_down`) e os jogadores perto são avisados. Um dia que cumpre zera a contagem, e
  depois de descer a contagem recomeça para o nível de baixo.
- **O pico** (`Fortune.peak`) fica guardado. A muralha e a calçada seguem o estilo do pico: uma
  cidade caída não refaz a muralha de tijolo em pedra nem troca a calçada por gravilha. O que a
  vila pode erguer de novo, as quotas de ofícios e os guardas seguem o nível atual.
- **Tempos difíceis** (`Emigration`): a prosperidade abaixo de
  `(nível − 1) × decline.hard_times_per_level` (10) faz de um dia um dia difícil, por isso um
  lugarejo nunca os tem e uma cidade espera 40. Passados `grace_days` (7) dias difíceis seguidos,
  cada aldeão parte com `leave_permille` (20 ‰) por dia. A crónica diz quando começam, quem parte e
  quando acabam.
- **Condição** (`Condition`, por tabela de sinais): em crise (racionamento), em declínio (dias em
  falta ou tempos difíceis), decadente (abaixo do pico), florescente (prosperidade 60 ou mais) e
  estável. Aparece no livro da vila, por baixo do nível, com "outrora <nível>" se a vila caiu, e no
  `debug village`.
- **Config**: secção `decline` (`enabled`, `level_fall_after_days`, `hard_times_per_level`,
  `grace_days`, `leave_permille`). Desligada, as vilas só crescem como antes.

Fica para a parte 2: a manutenção e o desgaste dos edifícios, e os emigrantes a mudarem-se para a
vila vizinha com camas livres (nesta parte saem do mundo, como os que partem com fome).

