# Proposta original — gerador procedural de estruturas, v2 do algoritmo

> Arquivo de referência. A decisão, o encaixe na arquitetura e as questões fechadas estão em
> `docs/decisions/procedural-structure-generator-v2.md`; este ficheiro só preserva o texto
> integral da proposta tal como trazida pelo operador, para consulta.

## O que muda face à primeira proposta

1. Primeiro simbólico, depois voxel. Valida-se em volumes, salas e aberturas antes de gerar
   blocos. Rejeitar cedo é barato.
2. Dois níveis de validação: simbólica (programa, circulação) e voxel (apoio, caminhos, luz,
   selagem).
3. Perfil de agente na validação (villager, ator próprio, jogador), em vez de uma única noção de
   "caminhável".
4. Fluxos de aleatoriedade estáveis por fase, para mudar o detalhe sem alterar a volumetria já
   gerada.
5. Operações incrementais (acrescentar andar, melhorar o muro) em vez de regenerar tudo.
6. Ordem de construção que mantém qualquer estado parcial utilizável.
7. Muros, postes de luz, poços e torres com algoritmos próprios, não só gramática de casas.

## 1. Modelo de dados (todo em Java puro, no `core`)

- Grelha: um `short[]` denso em coordenadas locais (índice = y·W·D + z·W + x), sem objeto por
  bloco (como já fez no `LotPlanner`). Cada célula guarda um papel semântico (PAREDE, PLINTO,
  FRISO, PISO, TELHADO, JANELA, PORTA, ESCADA+direção, LUZ, CAMA_CABEÇA/PÉ, POSTO_TRABALHO...) e
  bits de orientação. A paleta só os traduz em blocos no fim.
- Local (Site): mapa de alturas, classe de superfície, máscara de água, declive, polígono do
  lote, direção da rua e recuos.
- Pedido (Brief): tipo, programa (camas, posto de trabalho, arrumação), intervalo de tamanho,
  genes de estilo, materiais disponíveis, orçamento e seed.
- Receita (Recipe): versão do gerador, parâmetros, seed e lista ordenada de operações.
  Serializável e pequena.
- Plano (Plan): colocações ordenadas, caixa, âncoras semânticas (postos de arqueiro, rondas,
  abrigos, camas), custo em materiais.

## 2. Pipeline com falha precoce

```
Pedido → Programa → Pegada e massas → Planta → Fachadas → Estrutura → Interior
       → [validação simbólica] → Voxelização → Detalhe → Luz
       → [validação voxel] → Pontuação → Emissão
```

Cada seta pode devolver "inviável", e a vila tenta outra seed sem ter gerado um único bloco.

### Programa
Um grafo de espaços: nós com área mínima e máxima, arestas com adjacência (entrada → sala →
quartos). A casa para N villagers exige N camas. Para um poço ou um poste o programa é trivial.

### Pegada e massas
- Pegada: retângulo base dimensionado pela soma das áreas do programa mais circulação, com
  proporção vinda dos genes. Depois, alas opcionais (L, T, U) dentro do lote menos recuos.
- Andares: o piso superior fica contido no inferior, com balanço opcional (estilo medieval) e
  consolas.
- Telhado por campo de alturas: cada massa gera uma água dupla com cumeeira no eixo maior. Nas
  junções de alas usa-se o máximo dos campos de alturas, e os vales surgem sozinhos. As células
  ficam como escada ou lajeta pela inclinação.

### Planta
Subdivisão BSP, ou treemap, de cada piso, respeitando a área mínima das salas. Atribuição de
tipos de sala segundo o grafo do programa, por busca com retrocesso (poucas salas, por isso é
barato). Portas entre salas adjacentes seguindo o grafo, entrada virada para a rua, e um núcleo de
escada que liga os pisos.

### Fachadas
O ritmo das aberturas é periódico e simétrico em torno da porta, com peitoris por piso, afastado
dos cantos e das paredes interiores. Uma quota mínima de envidraçado nas salas habitadas. A
fachada da rua pesa mais.

### Interior
Colocação por padrões de mobília com pontuação (cama encostada à parede, posto de trabalho junto
à janela, arca junto à porta), mantendo sempre um corredor livre de 1 bloco. Cada cama exige um
bloco livre ao lado e altura livre de 2.

### Detalhe e luz
Variação ponderada de blocos (rachado, musgo), idade do edifício (musgo junto ao chão),
floreiras. A luz por cobertura: simula a propagação e adiciona fontes de forma gulosa onde acendem
mais células escuras, até todo o chão caminhável cumprir o limiar. WFC só para micropadrões
decorativos (telha, pavimento, jardins), com as restrições vindas da camada simbólica.

## 3. Terreno

- Nível do piso: escolher Y0 que minimiza o movimento de terras (Σ|terreno − Y0|) com um teto.
- Se a variação for grande: pisos desnivelados (cada ala com o seu nível e degraus), estacas
  (pilares, com custo) ou terraços.
- Transição: rampas de 2 blocos à volta da fundação, para não ficar uma casa em pedestal.
- O corte e o aterro entram no custo e na pontuação.

## 4. Validação

Simbólica: programa cumprido, tamanho mínimo das salas, grafo ligado, porta por sala, quota de
janelas, pegada dentro do lote.

Voxel (por perfil de agente {altura de degrau, trepa escadas, abre portas, largura, altura}):
- Apoio: flood fill desde o chão, nada a flutuar para além de balanços permitidos.
- Caminhos: BFS ou A* da entrada a cada cama e posto de trabalho, sem saltos nem quedas
  impossíveis.
- Altura livre: 2 blocos em todo o chão caminhável.
- Luz: limiar atingido no interior e no perímetro.
- Selagem: um flood fill do exterior só entra pelas portas.
- Pontos de interesse: camas com as duas metades, postos de trabalho acessíveis.

Se falhar, reparação local com orçamento (acrescentar escada, porta, janela ou luz). Se não
chegar, rejeita e repete.

## 5. Pontuação e escolha

Geram-se K candidatas (4 a 8) em paralelo e pontuam-se:
- Encaixe: uso do lote, movimento de terras, custo das fundações.
- Custo: dentro do orçamento (restrição dura) e adequado ao stock.
- Estética: proporção largura/altura, razão telhado/parede, ritmo da fachada, silhueta, no máximo
  4 ou 5 materiais, penalização de "ruído" aleatório.
- Diversidade: distância de genes face aos vizinhos recentes.
- Função: luz, compacidade da circulação.

Depois um torneio e 2 ou 3 rondas de refinamento local (mutar os parâmetros das duas melhores e
re-avaliar). Tudo no nível simbólico, por isso é barato.

## 6. Estruturas especiais

### Muros de vários níveis
1. Contorno: casco aproximado das construções com margem, simplificado numa polilinha e desviado
   de água e falésias.
2. Segmentação: troços retos até um comprimento máximo, torre de canto nas curvas acima de 45°,
   torre intermédia a cada ~24 blocos (alcance de arco), portões nos cruzamentos com estradas.
3. Perfil de altura: segue o terreno com degraus de 1 bloco máximo, rampas e escadas no caminho de
   ronda.
4. Secção transversal por nível (gramática): paliçada, muro baixo com passadiço de madeira, muro
   completo com caminho de ronda e ameias (padrão merlão/seteira), muro espesso com torres.
5. Melhoria no local: o nível seguinte substitui a secção reaproveitando os blocos cujo papel
   coincide.
6. Âncoras: postos de arqueiro nas ameias, rotas de ronda, pontos de choque nos portões, abrigos
   nas torres. A Utility AI consome-os.
7. Crescimento: quando a vila cresce recalcula o contorno e reaproveita os troços sobrepostos.

### Postes de luz
Entrada: as polilinhas das estradas, cruzamentos e praça. Postes primeiro nos cruzamentos, depois
ao longo dos troços no espaçamento máximo que a simulação de luz permite, em lados alternados com
pequena variação determinística. Extra em portões e pontes.

### Poço
Primitiva radial (raio, profundidade, cobertura opcional). Deve garantir água funcional (duas
fontes se o interior for pequeno).

### Posto de vigia
Prismas empilhados com estreitamento, escada interior (a escada de mão só se o perfil do agente a
permitir), plataforma com âncoras de arqueiro.

## 7. Determinismo estável

Um RNG por fase e por entidade, com fluxo próprio (por exemplo rng(fase, id, contador)). Mudar o
detalhe não desloca a volumetria. A receita leva a versão do gerador, e uma alteração de regras
que mude a saída sobe a versão.

## 8. Receitas, operações e reparação

- Operações puras e ordenadas (AcrescentarAndar, AcrescentarAla(lado), TrocarTelhado,
  SubirNívelMuro) aplicadas sobre o resultado simbólico.
- Reparação: regenerar a partir da receita e aplicar só os blocos que o registo de danos diz que
  se perderam, não uma comparação cega com o mundo. Assim não se desfazem alterações legítimas do
  jogador (R3.12).
- Ordem de construção feita para qualquer estado parcial ser aceitável: terras, fundação, piso,
  paredes (cantos primeiro), aberturas, telhado antes do interior, mobília, luzes, detalhe. Uma
  casa inacabada fica fechada e seca.

## 9. Desempenho

Uma casa típica tem 15×15×12 células (menos de 3000). Com a camada simbólica a rejeitar cedo, 6
candidatas devem custar poucos milissegundos, fora da thread do servidor. Meta inicial: ≤ 20 ms
por estrutura, medida no profiler.

## 10. Testes

- Propriedades sobre seeds × estilos × terrenos de teste: grafo ligado, camas ≥ N, altura livre,
  luz, selagem, apoio, caixa dentro do lote, custo > 0, determinismo, âncoras alcançáveis.
- Golden tests: fatias em texto de 5 seeds por tipo, com revisão de diferenças.
- Estatísticos: taxa de aceitação ≥ 95% com ≤ 3 repetições, número de silhuetas distintas em 100
  seeds.
- Meta-testes: estragar estruturas de propósito e verificar que o validador as apanha.
- Inspeção: renderizador em texto (e PNG isométrico como artefacto de CI), pré-visualização com
  seed e uma galeria em mundo de teste.

## 11. Extensibilidade (Open/Closed)

Interfaces públicas: Primitiva, Regra, Validador, Pontuador, Paleta, TipoDeEstrutura. A gramática
vive em data packs, referenciando primitivas por id, com esquema versionado e erros claros (como
na R1.3). Um excerto para ilustrar:

```json
{
  "type": "citymustgrow:house",
  "genes": { "floors": [1, 2], "roof": ["gable", "hip"], "pitch": [0.5, 1.0], "jetty": 0.2 },
  "program": [
    { "room": "living",  "area": [12, 24] },
    { "room": "bedroom", "count": "@beds", "area": [9, 16] }
  ],
  "rules": [
    { "name": "wall",   "expand": ["plinth(1)", "body(@h-2)", "cornice(1)"] },
    { "name": "facade", "expand": ["rhythm(window, every=3, symmetric=true, sill=1)"] }
  ]
}
```

## Ordem de implementação sugerida

1. Casa mínima: caixa, telhado de duas águas, porta, uma cama, validador (apoio, caminho, altura,
   selagem) e gerador de receitas determinístico.
2. Fachadas e janelas com ritmo, luz por cobertura.
3. Planta com várias salas e programa.
4. Variantes de telhado e andares, pontuação com K candidatas.
5. Terreno (pisos desnivelados, estacas).
6. Poço, poste de luz, posto de vigia.
7. Muros por níveis e as âncoras para a defesa.
8. Operações incrementais e reparação.

## Decisões que ainda estão em aberto

1. A gramática vive desde já em data packs (mais exigente) ou primeiro em código Java para provar
   a ideia?
2. A paleta por stock disponível é o que quer? Muda o desenho do custo.
3. Com o cliente próprio, os papéis podem mapear para blocos novos (por exemplo, fachadas,
   postes). Quer essa liberdade desde o início, ou só blocos vanilla na primeira versão?
