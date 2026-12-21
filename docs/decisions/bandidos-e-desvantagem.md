# Bandidos e a desvantagem

> Pedido (2026-12-20): «Durante a gameplay pode haver encontros aleatórios com bandidos, que são
> decididos pelo estado do jogador, seu grupo e seus itens. Se o user anda sozinho as chances podem ser
> maiores, porém não pode ser toda hora para não se tornar insuportável, mas deve ser frequente o
> suficiente para o player ponderar recrutar mercenários. Se o user anda num grupo maior e poderoso a
> chance de bandidos aparecerem é menor, e quando aparecem é feita uma conta entre o poder médio e
> números dos dois grupos: se o grupo do player for mais poderoso do que o dos bandidos, os bandidos
> fogem até desaparecerem ou entrarem em combate direto (sendo este valor chamado de **desvantagem**,
> deve ser uma mecânica bem feita, documentada e agnóstica, pois poderá ser usada noutras situações).
> Se o user tem muitos itens valiosos os bandidos podem ponderar atacar mesmo que estejam em
> desvantagem. Uma construção nova é o **bandit hut**, marcado no mapa: um esconderijo de bandidos; as
> áreas ao redor são mais suscetíveis a bandidos, as vilas em volta tendo mais ataques.»

Estado: **fatia 1** no ramo `feat/bandidos` (por cima de `feat/tavernas-e-mercenarios`, PR #187).

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| Onde vive a conta | dentro dos bandidos; um pacote próprio | **`core.power`**, sem saber de bandidos, jogadores nem Minecraft | o pedido diz «agnóstica»: a mesma conta serve bandidos × séquito, saqueadores × guarnição, e amanhã exércitos e cercos |
| De que é feito o poder de alguém | nível da tropa; o equipamento; a vida | **o que de facto luta**: vida, armadura, dano por golpe e um multiplicador de perícia | o nível de uma tropa já está na vida e no equipamento da sua persona; um jogador de diamante e um de pano não podem valer o mesmo; serve para qualquer criatura |
| Poder de um grupo | soma; média × número | **lei quadrática de Lanchester**: número × soma do poder (= número² × poder médio) | o pedido fala em «poder médio e números»: com combate corpo a corpo de todos contra todos, o número pesa ao quadrado; dois homens médios valem mais do que um herói |
| A desvantagem | diferença; razão | **log₂ da razão** das forças, de −8 a +8 | 0 é paridade, +1 «eles são o dobro», −1 «nós somos o dobro»; é antissimétrica (trocar os lados troca o sinal), cresce com o número e o poder do outro lado |
| Itens valiosos | ignorar; uma lista | **tentação**: o valor do que se leva, em log, até **+1** de desvantagem aceite | os bandidos atacam um grupo até ao dobro deles se a bolsa compensar; nunca um exército por umas esmeraldas |
| Quando atacam | sorteio; regra | **regra**: atacam se a desvantagem deles ≤ tentação; senão fogem | é o pedido; sem sorte escondida na decisão (a sorte é só *se* aparecem) |
| A meio da luta | lutam até ao fim; reavaliam | **reavaliam a cada segundo**: com desvantagem > tentação + ½ debandam | uma luta que corre mal acaba em fuga, como no Mount & Blade; a margem de ½ evita que mudem de ideias a cada golpe |
| Quem foge | some logo; foge e some | **foge e some quando já ninguém o vê** (a mais de 24 blocos sem linha de vista, ou a mais de 64) | é o pedido: «fogem até desaparecerem ou entrarem em combate» — quem os apanha luta com eles |
| Com que frequência | tempo fixo; probabilidade | **probabilidade por verificação** (de 30 em 30 s), com **pausa** depois de cada encontro e **máximo por dia** | nunca constante («não pode ser toda hora») e nunca previsível ao minuto |
| Determinismo | `Random` do jogo; semeado | **`SimRandom`** semeado pelo mundo, o jogador, o dia e a verificação | igual em todos os testes; um encontro não se «re-sorteia» a sair e entrar |
| Quem é poupado | ninguém; novos; vilas | **jogadores novos** (os primeiros 2 dias de jogo), **dentro das terras de uma vila** e quem está **morto/espectador** | regra do projeto: mecânicas que castigam poupam o início |
| Os bandidos | monstros vanilla; atores nossos | **atores nossos** (personas `bandit/*`, traje `bandit` do skinsmith) | lutam com o código dos soldados (arco, escudo, espada), já têm figura e nome |
| Corpos | guardados; efémeros | **efémeros** (`Actor#makeEphemeral`) | um bando não sobrevive a um chunk descarregado nem a um reinício: o encontro acabou |
| Inimigos de quem | só do jogador; de todos | **marca `citymustgrow.outlaw`** (`common.actor.Foes`): guardas, séquito e combatentes lutam com quem a tem, as pessoas fogem dela, a defesa da vila conta-a como ameaça | três linhas em código partilhado, e serve para qualquer fora-da-lei futuro |
| O esconderijo | modelo NBT; estrutura de worldgen; gerador próprio | **gerador próprio** (`core.bandit.HutPlan`) num **sítio determinístico por região** do mundo, erguido quando um jogador se aproxima | sem NBT nem registos de worldgen (que obrigariam a mundo novo); a semente diz onde há esconderijo, igual para todos |
| Mapa | não; sim | **`party/bandit_hut`** (cabana com fogo) e **`party/bandits`** (bando em movimento) pelo ponto de extensão `MapParties` | é o pedido; o mapa já tinha o ponto de extensão para bandidos |
| Vilas à volta | nada; mais encontros; ataques | **ataques à noite** a vilas a menos de 192 blocos, com probabilidade que cai com a distância | «as vilas em volta tendo mais ataques»; os guardas defendem com o código de defesa existente |
| Limpar o esconderijo | destruir blocos; matar o chefe | **matar o chefe** | é o objetivo claro de uma missão futura; o esconderijo sai do mapa e deixa de pesar |
| Interruptor | não; sim | **secção `bandits`** na config (`enabled` e os números) e o sistema `bandits` em `systems` | regra do projeto |

## 2. A desvantagem (`core.power`)

### 2.1 O lutador

Um lutador é o que conta numa luta, venha de onde vier (`Fighter`):

| Campo | O que é | Num jogador / ator do Minecraft |
|---|---|---|
| `health` | vida agora | `getHealth()` |
| `armor` | pontos de armadura | `getArmorValue()` |
| `attack` | dano de um golpe | atributo `attack_damage` com a arma na mão (um arco conta 6) |
| `skill` | multiplicador de perícia (1 = nenhum) | jogador: 1 + 2 % por nível principal da ficha, até 1,5 |

**Poder** de um lutador:

```
vida efetiva = vida / (1 − min(0,8; armadura / 25))       (a armadura vanilla tira 4 % por ponto, até 80 %)
poder        = √(vida efetiva × dano) × perícia
```

A raiz faz do poder uma média geométrica de «quanto aguenta» e «quanto tira»: dobrar só um dos dois não
dobra o poder. Um ferido vale menos (a vida é a de agora).

Exemplos (os números dos testes):

| Quem | Vida | Armadura | Dano | Poder |
|---|---|---|---|---|
| jogador nu, de punhos | 20 | 0 | 1 | 4,5 |
| jogador de ferro, espada de ferro | 20 | 15 | 6 | 17,3 |
| salteador (`bandit/looter`) | 16 | 4 | 4 | 8,7 |
| infante das Planícies (mercenário) | 24 | 12 | 7 | 18,0 |

### 2.2 A força de um grupo

```
força = N × Σ poder = N² × poder médio            (lei quadrática de Lanchester)
```

Um grupo vazio tem força 0.

### 2.3 A desvantagem

```
desvantagem(nós, eles) = log₂(força(eles) / força(nós)),   presa a [−8, +8]
```

- **0**: paridade. **+1**: eles têm o dobro da nossa força. **−1**: nós temos o dobro da deles.
- **Antissimétrica**: `desvantagem(a, b) = −desvantagem(b, a)`.
- **Monótona**: juntar alguém ao outro lado (ou dar-lhe melhor equipamento) nunca a baixa; juntar alguém
  ao nosso nunca a sobe.
- Nós vazios contra alguém: +8 (perdidos); eles vazios: −8; os dois vazios: 0.

Estas propriedades são testadas com jqwik (`DisadvantagePropertiesTest`, 1000 grupos ao acaso cada).

### 2.4 A tentação

O valor do que um alvo leva (`Valuables`), em pontos:

| O quê | Pontos |
|---|---|
| esmeralda | 1 (bloco de esmeraldas: 9) |
| diamante | 4 |
| lingote de netherite | 16 |
| cada objeto encantado (armas, armaduras, ferramentas, livros) | 12 |
| cada objeto raro ou épico | 16 |
| o livro que está a ler (`// WAVE1-LIVROS:`, placeholder a 0 até o ramo dos livros entrar) | 8 |

```
tentação = min(1; log₂(1 + valor / 64) / 2)
```

64 pontos dão ½; 192 pontos (o teto) dão 1, «atacamos um grupo até ao dobro de nós».

### 2.5 A postura (`Stance`)

Do ponto de vista de quem ataca (os bandidos), com `d = desvantagem(bandidos, alvo)` e `t = tentação`:

| Condição | Postura |
|---|---|
| `d ≤ −1` (eles têm o dobro) | **exigem** (uma fala: «A bolsa ou a vida!») e atacam 5 s depois |
| `d ≤ t` | **atacam** |
| senão | **fogem** |
| já em luta e `d > t + ½` | **debandam** (fogem) |

## 3. Encontros (`core.bandit.EncounterOdds`)

De 30 em 30 segundos, por jogador, uma verificação.

### 3.1 Quem é poupado (a primeira regra que se aplica responde)

| Regra | Porquê |
|---|---|
| sistema desligado (`bandits.enabled`, `systems.bandits`, dimensão) | interruptor |
| espectador, criativo ou morto | não é presa |
| **jogador novo**: menos de `grace_days` (2) dias de jogo | o início não é castigado |
| **nas terras de uma vila** (`Land.around` do centro) | a vila protege quem lá está |
| **pausa**: menos de `cooldown_ticks` (12 000, meio dia) desde o último encontro | nunca seguidos |
| **orçamento**: já `most_per_day` (2) encontros hoje | nunca constante |
| um bando dele ainda anda por aí | um de cada vez |

### 3.2 A probabilidade

```
p = base × fraqueza × noite × esconderijo × ermo × engodo,  no máximo max_chance
```

| Fator | Valor |
|---|---|
| `base` | `base_permille` (25 ‰) |
| fraqueza | `2^(−d)`, entre 0,15 e 2, com `d = desvantagem(bando típico, grupo do jogador)` — o bando típico são 3 salteadores |
| noite | 1,5 |
| esconderijo | `1 + 2 × (1 − distância / hut_radius)` dentro de `hut_radius` (160) de um esconderijo |
| ermo | 1,25 longe (> 256 blocos) de qualquer vila |
| engodo | `1 + tentação / 2` |

Exemplos de um dia (20 min) inteiro no ermo (números do `BanditRulesTest`):

| Quem | p por verificação | Encontros esperados por dia |
|---|---|---|
| sozinho, de ferro | 6,3 % | ~1,1 (um a cada ~8 min depois da pausa de meio dia) |
| com um companheiro de ferro | 3,5 % | ~0,8 |
| com quatro mercenários | 0,55 % | ~0,2 (um a cada 5 dias) |
| sozinho ao pé de um esconderijo, à noite | 28 % | ~1,7 (quase o máximo de 2) |

Numa semana simulada de um jogador sozinho (verificado a cada 30 s, como o servidor faz) há entre 4 e 14
encontros, nunca mais de 2 num dia e nunca dois a menos de meio dia um do outro.

### 3.3 O bando (`BanditBand.compose`)

- Tamanho: 2–4 + metade do grupo do jogador, no máximo 8.
- Cada um: a tropa da paisagem (metade das vezes) ou um salteador.

| Tropa | Nível | Onde | Equipamento |
|---|---|---|---|
| `bandit/looter` salteador | 1 | todo o lado | espada de pau, capuz e gibão de couro |
| `bandit/forest_bandit` bandido da floresta | 2 | floresta, taiga, selva, cerejeiras, pântano, planícies | arco, couro |
| `bandit/desert_raider` salteador do deserto | 2 | deserto, savana, badlands | espada de ferro, couro |
| `bandit/mountain_bandit` bandido da montanha | 3 | montanha, neve, taiga, badlands | machado de ferro, malha |
| `bandit/sea_raider` pirata | 3 | costa | machado de ferro, escudo |
| `bandit/chief` chefe de bandidos | 4 | o esconderijo | espada de ferro, escudo, malha, elmo de ferro |

- Aparecem **fora da vista**: 28–40 blocos atrás do jogador, sem linha de vista; aproximam-se e decidem
  (§2.5). Quem foge corre para longe do jogador e desaparece quando ninguém o vê.

## 4. O esconderijo (bandit hut)

- **Onde** (`HutSites`): o mundo dividido em regiões de 768 × 768; metade das regiões tem um sítio,
  sorteado pela semente e pela região, a pelo menos 64 blocos da borda. Nenhum a menos de 256 blocos do
  ponto de origem nem a menos de 160 do centro de uma vila. Os 256 (e não mais) garantem que a faixa de
  distâncias da missão «Covil» (160–400 do centro da vila, veja `missoes.md`) fica sempre livre para
  uma vila nascida perto da origem — o caso comum — sem o que a missão nunca podia de facto apontar
  para um esconderijo real (fix `bandidos-nao-nascem`).
- **Quando se ergue**: quando um jogador que já passou os seus primeiros dias (`grace_days`) chega a 128
  blocos do sítio, com o chão carregado; um sítio em água ou a menos de 160 blocos de uma vila fica inútil
  para sempre.
- **Como é** (`HutPlan`, gerador determinístico): uma cabana de 5–7 × 5–6, paredes de troncos e tábuas
  da madeira da paisagem, telhado de lajes, porta aberta, uma arca com o saque (esmeraldas), uma cama de
  palha e uma fogueira à porta.
- **Quem lá está**: o chefe e dois bandidos da paisagem, efémeros, dados de novo quando faltam e um
  jogador está perto. Defendem a casa: atacam quem chega a 16 blocos (a casa dá-lhes +1 de tentação).
- **No mapa**: `party/bandit_hut`, «Esconderijo de bandidos».
- **À volta**: encontros até 3× mais prováveis (§3.2) e **ataques às vilas** (§5).
- **Limpo**: matar o chefe tira o esconderijo do mapa e do mundo dos vivos para sempre (os blocos ficam,
  com a arca); os jogadores perto ouvem «O esconderijo de bandidos foi limpo».

## 5. Ataques às vilas

- Uma vez por dia, depois do pôr do sol, cada vila a menos de `raid_radius` (192) de um esconderijo de pé
  sorteia um ataque com probabilidade `raid_permille` (400 ‰) × (1 − distância / raio).
- Poupadas: as vilas com menos de `village_grace_days` (5) dias e as que não estão a ser vistas (o centro
  não está carregado: ninguém assiste, ninguém é atacado).
- O bando (2–4 da tropa do esconderijo) nasce a 40 blocos do centro, fora das terras, e vai sobre as
  pessoas; a defesa da vila conta-os como ameaça (`ThreatFilter`) e os guardas lutam com eles. Com a
  mesma desvantagem: contra os guardas à vista, se perdem, debandam (§2.5); ao nascer do sol fogem.

## 5.1 Como se vê

![Um bando que exige a bolsa](img/bandidos-encontro.png)
![O esconderijo no mundo](img/bandidos-esconderijo.png)
![O esconderijo no mapa do reino](img/bandidos-esconderijo-mapa.png)

## 6. Config

```json
"systems": { "bandits": true },
"bandits": {
  "enabled": true, "grace_days": 2, "cooldown_ticks": 12000, "most_per_day": 2,
  "base_permille": 25, "max_chance_permille": 300, "hut_radius": 160,
  "raid_radius": 192, "raid_permille": 400, "village_grace_days": 5
}
```

## 7. Comandos de depuração

- `/citymustgrow debug bandits odds` — a probabilidade agora e a regra que poupa, se alguma.
- `/citymustgrow debug bandits encounter` — um bando já, atrás do jogador (passa por cima das regras).
- `/citymustgrow debug bandits hut` — ergue um esconderijo aqui.
- `/citymustgrow debug bandits raid` — o esconderijo mais perto ataca a vila mais perto, já.

## 8. Roadmap

- [x] **Fatia 1** (esta): `core.power` (lutador, força, desvantagem, tentação, postura); encontros com
  pausa, orçamento e poupados; bandos por paisagem; fuga e debandada; esconderijo gerado, no mapa, com
  chefe; ataques às vilas à volta; config; comandos.
- [ ] **Fatia 2**: **pagar** a exigência (dar esmeraldas para que se vão), **render-se** e ser assaltado
  em vez de morrer; prisioneiros (a vara do caravaneiro, vaga 2).
- [ ] **Fatia 3**: missões «limpar o esconderijo» (fonte `bandits` em `core.quest`) e recompensas; os
  bandidos no mapa a mexer-se entre o esconderijo e as estradas; o séquito a dar-lhes caça.
- [ ] **Depois**: a mesma desvantagem nos exércitos e cercos, nas formações (vaga 2) e na escolha das
  guarnições; a tabela de tropas de bandidos num ficheiro de dados próprio.

## 9. Estado (fatia 1)

- `core.power`: `Fighter`, `Strength`, `Disadvantage`, `Valuables`, `Stance`.
- `core.bandit`: `BanditSettings`, `Traveller`, `EncounterOdds`, `Ledger`, `BanditKind`, `BanditBand`,
  `HutSites`, `HutPlan`, `HutRaids`.
- `common.bandit`: `Bandits` (fachada), `BanditSavedData`, `Bands`, `FighterOf`, `PlayerValuables`,
  `HutBuilder`, `BanditDebug`; `common.actor.Foes`.
