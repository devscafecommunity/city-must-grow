# Visão e design

As vilas vanilla são planas: villagers sem agência, vilas que nunca mudam e que o jogador
usa apenas como farms de trades. MineColonies resolve parte disto, mas faz do jogador o
prefeito. City Must Grow quer o oposto: vilas que decidem, crescem, comerciam e se defendem
sozinhas — simulação emergente ao estilo Dwarf Fortress / RimWorld, dentro do vanilla.

## Sistemas

### 1. Coração da vila (dados)
Cada vila é um registo persistente (SavedData por dimensão) com nome, nível, população,
armazém virtual, tesouro, plano de lotes, mapa de ameaças e relações com outras vilas.
A vila é detetada a partir dos POIs vanilla (sino, camas, blocos de profissão).

### 2. Economia real
- Trabalhadores recolhem recursos reais (lenhador corta e replanta, fazendeiro colhe,
  mineiro escava) e entregam-nos ao armazém.
- Expandir custa blocos reais do armazém.
- Mercados com troca em grandes quantidades; preço segue oferta/procura
  (`preço = base × f(stock/alvo)`, com limites e spread compra/venda contra arbitragem).
- Reputação por jogador (reaproveita o Gossip vanilla) influencia preços e acesso.

### 3. Defesa coordenada
- Civis que avistam perigo fogem para o centro e propagam o alerta por vizinhança
  (villager → villager → guarda), nunca por broadcast global.
- Guardas organizados em esquadrões com papéis: linha da frente e arqueiros.
- Torres de vigia com raio de deteção maior.
- Protocolo de raid: ao toque do sino os civis vão para um abrigo central e os guardas
  cercam-no. Liga-se ao sistema de Raid vanilla.
- Guardas são villagers vanilla com papel atribuído por dados; Iron Golems como reforço.

### 4. Expansão procedural
- Planeador urbano por lotes (grelha, ruas, zonas) sobre avaliação de terreno.
- Edifícios a partir das peças das vilas vanilla (estilo por bioma, compatível com
  data packs e resource packs).
- Fases: aldeia → vila murada (paliçada, muralha, portões, torres) → cidade.
- Construção visível, bloco a bloco, com orçamento de blocos por tick.

### 5. Rede de vilas
- Nome procedural por bioma e estandarte próprio.
- Estradas entre vilas próximas, construídas aos troços.
- Caravanas escoltadas: viagem abstrata que só vira entidades perto do jogador.

## Interface (vanilla)
Sem cliente obrigatório: livro da vila gerado pelo servidor, lectern do conselho,
title/actionbar, trades vanilla com ofertas dinâmicas.

## Riscos
1. Construção procedural feia ou bugada em terreno irregular.
2. Divergência entre simulação abstrata e entidades físicas (duplicação/perda).
3. Jogador não perceber o que acontece — por isso o livro da vila e o debug desde cedo.
4. Explosão de escopo — cada fase tem de ser jogável sozinha.
