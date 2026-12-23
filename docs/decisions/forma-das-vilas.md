# A forma das vilas

Decisão de 2026-12-22. Estado: **avenidas feitas**; bairros e terraplanagem desenhados, por fazer.

## 1. O reparo

Do dono do projeto, depois de ver a capital gerada do alto: «as vilas estão um pouco quadradas demais
em forma». E, à pergunta sobre o que devia mudar:

- ruas principais a sair da praça em ângulos tirados da seed, não alinhadas aos eixos, com as casas ao
  longo delas: a vila cresce em braços e o contorno fica irregular;
- «deve ser agrupado em distritos, e tudo deve ir se agrupando»: não faz sentido uma quinta ao lado do
  centro da vila, nem as oficinas espalhadas;
- casas em buracos: tirar a altura das casas e tratar como anomalia a que fica fora da dos vizinhos; a
  geração corrige pondo terra **no buraco inteiro**, não só debaixo da casa («isso ajuda a prevenir
  quedas de villagers; isso é que significa terraformar o espaço da vila»).

## 2. O que se mediu antes

Vilas crescidas pelo ensaio (`GrowthReplay`) até aos níveis 3 a 6, em terreno plano e em colinas:

- O contorno já saía arredondado (a muralha segue a forma da vila). O que se lia como «quadrado» era o
  miolo: lotes todos alinhados com a grelha, colados à mesma distância uns dos outros, em disco à volta
  da praça, **sem rua nenhuma** entre eles (só os carreiros de cada porta).
- Na capital, 27 (plano) e 29 (colinas) dos 69 lotes estavam em cima das linhas por onde hoje passam
  as avenidas.

## 3. Avenidas (feito)

`core.planning.Avenues`. Cada vila tem três ou quatro avenidas: linhas retas que saem da praça.

| Regra | Valor | Porquê |
|---|---|---|
| Quantas | 3 ou 4, pela seed | menos de três não dá bairros; mais de quatro não deixa chão entre elas |
| Rumo | da seed do mundo e do centro da vila | a mesma vila tem sempre as mesmas, no ensaio da geração e em jogo |
| Fora da grelha | nunca a menos de 15° dos eixos | é o que tira o ar de tabuleiro |
| Entre si | espalhadas por igual, cada uma virada até 12°; nunca a menos de 36° | sem duas avenidas coladas |
| Coração | começam a 12 blocos do centro | junto à praça a vila fica como era; a câmara não é empurrada |
| Faixa livre | a coluna da linha e 3 de cada lado | uma rua de 3 e uma berma |
| Braços | o chão conta como mais longe da praça pela distância à avenida mais próxima | a vila estica-se ao longo delas |
| Calçada | 3 de largura, até cada edifício que lhe fica de frente | os carreiros das portas ligam-se a ela |

- **Nenhum lote em cima de uma avenida**, e uma casa não cresce para dentro dela. Exceção: a câmara e
  o lote reservado para ela, que são planeados como numa vila sem avenidas: ficam na praça, no mesmo
  sítio de sempre, seja qual for a avenida que de lá sai.
- **A vila calça a avenida à medida que constrói ao longo dela**, antes do carreiro de cada edifício.
  Só em chão natural e seco; contorna um lote na linha e pára na água, no que estiver construído e num
  degrau de mais de um bloco (calça-se até onde se anda).
- **Interruptor**: o sistema `avenues` em `systems` da configuração do servidor. Desligado, as vilas
  que crescem em jogo planeiam e calçam como antes. As vilas geradas nascem sempre com avenidas (a
  geração não lê a configuração do servidor).

### O que mudou, medido

![Capital crescida pelo ensaio, antes e depois: plano em cima, colinas em baixo](img/forma-avenidas-antes-depois.png)

| Capital (69 lotes) | Lotes nas linhas das avenidas | Lote mais distante do centro | Colunas de caminho | Colunas de muralha |
|---|---|---|---|---|
| plano, antes | 27 | 53 | 690 | 496 |
| plano, depois | 0 (só a câmara e o seu recinto) | 68 | 1288 | 574 |
| colinas, antes | 29 | 56 | 774 | 507 |
| colinas, depois | 0 (só a câmara e o seu recinto) | 72 | 1301 | 611 |

- A vila chega uns 28 % mais longe ao longo dos braços; a muralha fica 16 a 21 % mais comprida.
- Custo do ensaio de uma capital, uma corrida de cada: 1469 → 1724 ms no plano, 1342 → 1469 ms em
  colinas (os anéis passam a ser calculados por vila, e há a calçada).
- Num mundo normal (seed 20261220, teste de cliente `-PclientOnly=explore`): a capital nasce em 3,7 s
  (antes 2,5 a 3,1 s), com 55 edifícios e ao nível 6, e o teste passa.

![A capital da seed 20261220 com avenidas, vista por um jogador](img/forma-capital-com-avenidas.png)

A mesma capital sem avenidas está em `img/vilas-capital-explorada.png` (decisão `geracao-de-vilas`).

### Provas

- `AvenuesTest` (8), `LotPlannerAvenuesTest` (7) e um teste novo em `GrowthReplayTest`: 1000 vilas com
  3 ou 4 avenidas, nenhuma a menos de 15° da grelha nem a menos de 36° de outra; a faixa livre coluna a
  coluna; os braços; a calçada (largura, lote na linha, água, degrau, caminho já feito); a câmara na
  praça; uma casa que não cresce para a avenida; uma capital inteira sem lote em cima das avenidas e
  com caminho em cada uma.
- 20 mutantes, todos mortos. Três sobreviveram à primeira: dois ganharam teste (o z do centro conta;
  a avenida passa por uma câmara que o jogo lê como construída) e o terceiro era uma regra que não
  mudava nada (uma coluna a mais nos cantos da linha) e saiu.
- No jogo, o GameTest `a_building_that_fronts_an_avenue_has_it_laid_out_to_it`: 27 blocos de caminho
  (3 de largura, do coração até ao fim da casa) e nem um para lá dela; sem avenidas, só o carreiro; o
  planeador e o crescimento do nível usam as avenidas da seed; com o sistema `avenues` desligado, não
  há nenhuma. Cinco mutantes da ligação (calçada, crescimento, planeador, leitura e ligação do
  interruptor), cada um sozinho, deixam-no vermelho.

- Teste de cliente completo (mundo plano e exploração): verde, 191 screenshots. A vila do mundo plano
  é o palco dos ecrãs e corre com `avenues` desligado: com elas ligadas o teste falhou 2 de 2 vezes, em
  passos diferentes (numa, um guarda à frente da mira quando o jogador usa o quadro da vila); desligadas
  passou. O rumo das avenidas muda com o sítio onde o jogador nasce, que muda de corrida para corrida;
  **o que nas avenidas mexe com esses passos não foi encontrado**.

### Limites, à vista

- As casas continuam viradas para o centro, não para a avenida.
- A avenida é uma reta: não contorna um monte nem faz ponte. Onde pára, os edifícios para lá ligam-se
  pelos seus carreiros.
- A câmara pode ficar em cima de uma avenida (numa vila que a constrói ao lado do sino): essa avenida
  começa atrás dela.
- As quintas continuam a aparecer junto ao centro e há casas à beira de lagos e em buracos: são os
  dois passos seguintes.

## 4. Bairros (desenho, por fazer)

Cada tipo de edifício passa a dizer o seu bairro (`"district"` no JSON do edifício, como já diz
`"placement"`), e o planeador ordena os sítios pela distância ao **ponto do bairro**, não ao centro:

| Bairro | Edifícios | Onde fica o seu ponto |
|---|---|---|
| praça | câmara, mercado, poço, taberna, igreja | o centro |
| casas | casas de todos os graus | o centro, ao longo das avenidas |
| ofícios | forja, pedreiro, flecheiro, oficina do construtor, estalagem | numa avenida, a uns 28 blocos |
| campos | quinta, herdade, pescador | para lá das casas, entre duas avenidas, do lado da água se a houver |
| defesa | torre de vigia, torre de arqueiros, guarnição | a orla, como hoje (`edge`) |

- O chão à volta do ponto dos ofícios e dos campos fica reservado: as casas só lá entram quando não
  há mais onde (segunda passagem), para a vila nunca ficar parada por causa de um bairro cheio.
- As quintas que hoje nascem ao lado da praça passam a nascer já nos campos.

## 5. Terraplanagem (desenho, por fazer)

O que se mediu na capital gerada (decisão `geracao-de-vilas` §13.4.1): 36 das 55 construções sem
caminho até à porta, casas entre y = 64 e y = 78, um lago com quintas na margem.

Parte da ideia do dono do projeto (a casa cuja altura foge da das outras é uma anomalia, e corrige-se
o buraco inteiro) e de uma revisão que ele trouxe, que se aceita nos três pontos:

1. **Mediana, não média**: três casas num buraco fundo puxavam a média e estragavam as boas. O
   planeador já nivela cada lote pela mediana do seu chão.
2. **Vizinhos, não a vila toda**: numa encosta suave a média global faz anomalias do topo e da base.
   A altura esperada de um lote é a mediana dos 2 ou 3 lotes mais próximos e do ponto de rua mais
   perto (com avenidas, a avenida que lhe fica de frente). Anomalia: mais de 3 blocos de diferença.
3. **Margem de transição**: nada de pilares nem crateras. Enche-se (ou corta-se) o buraco inteiro até
   ao nível esperado e a borda desce em rampa num raio de 4 a 8 blocos.

Mais o que este código pede:

- Corrigir **antes de construir**: o planeador prefere o sítio que não precisa de correção; a
  terraplanagem é para quando o bairro ou a avenida mandam construir ali.
- O mesmo passo no ensaio da geração (as vilas geradas nascem terraplanadas) e em jogo (os
  construtores enchem com terra sem custo, como pediu o dono do projeto).
- A avenida entra na conta: nivelada em rampa de um bloco por passo, deixa de parar nos degraus.
- Medir primeiro, em sítios reais das duas seeds do e2e: quantos lotes são anomalia por esta regra,
  e quantas portas ficam sem caminho antes e depois.
