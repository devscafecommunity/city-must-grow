# Geração das vilas pelo mod: a proposta (arquivo)

Texto da conversa de desenho tal como o operador a trouxe, em 2026-12-11, sem edição. A decisão
que dela sai, com as correções da revisão, está em [`geracao-de-vilas.md`](geracao-de-vilas.md).

---

no final disso tudo o objetivo final é substituir a geração das vilas por uma nossa

Então o gerador de vilas passa a ser o eixo de tudo, e o resto (governação, colonos, painéis) vira consequência dele. O ponto-chave é que a vila gerada no mundo e a vila que cresce em jogo devem sair do mesmo código.

Uma receita, três executores

A receita (tipo, parâmetros, seed, operações) já está no desenho do gerador. Cada receita pode ser executada de três maneiras:

Executor	Quando	Como emite
Worldgen	Ao gerar chunks	Instantâneo, por chunk
Construtor físico	Em jogo, quando a vila expande	Villager a colocar blocos, passo a passo
Catch-up / reparação	Chunks descarregados, danos	Instantâneo, a partir do registo de danos

Se a vila inicial e a vila que cresce usarem a mesma receita, ficam coerentes em estilo, e só há um gerador para manter e testar.

Como encaixa no worldgen vanilla
Registamos um StructureType próprio. A geração real fica num Structure que decide o ponto de início e devolve as peças.
O plano simbólico da vila (sítio, ruas, lotes, programa de edifícios) calcula-se no início da estrutura, como função pura de seed do mundo + posição.
Cada peça guarda receita + seed, não blocos. Cada chunk voxeliza só a sua parte quando é gerado.
O worldgen corre em várias threads e não pode tocar no mundo vivo nem em SavedData. Por isso o plano tem de ser puro, e a SiteProbe que já planeámos (amostrar alturas e bioma sem carregar chunks) passa a ser obrigatória.
Teste crítico: independência da ordem dos chunks. Gerar os mesmos chunks em ordens aleatórias tem de dar exatamente o mesmo hash de blocos. Sem isto, aparecem paredes cortadas nas fronteiras.
Desligar a vanilla sem partir nada
Neutralizar o conjunto de estruturas das vilas vanilla por data pack (e, se preciso, por modificação de biomas em cada loader).
Registar a nossa estrutura nas mesmas tags (#minecraft:village e as dos mapas de cartógrafo), para manterem /locate, mapas e compatibilidade com outros mods.
Há dependências da vanilla que preciso de verificar no spike, porque não as confirmei: deteção de raids, spawn de gatos e golems, e ocupação de terreno (terrain_adaptation) em peças não-jigsaw.
Opção vanilla_villages: manter | substituir, para mundos existentes.
Vila de idade zero, envelhecida de forma preguiçosa

O worldgen gera só um instantâneo pequeno (poço, sino, ruas e algumas casas), barato de calcular. No primeiro carregamento dos chunks:

A vila regista-se no SavedData (adoção).
Corre-se o catch-up offline que já temos (online ≡ offline), com construção instantânea em vez de física.
Resultado: o mesmo mundo-semente dá aldeias, vilas e cidades diferentes, sem custo no worldgen.
Paridade com o início de jogo

Sem isto, o início do jogo piora em relação à vanilla:

Baús de loot por data pack (camas, comida, ferro), para igualar o ritmo inicial.
Villagers com ofícios e camas atribuídos desde a geração, sino e golem.
Paletas por bioma (planície, deserto, savana, taiga, neve), com aspeto vanilla.
Opção de colocar uma raiz perto do spawn.
Ligação ao sistema de colonos

As vilas geradas no mundo são a geração A, as raízes de cada linhagem. O nosso StructurePlacement próprio (espaçamento maior que a vanilla) define o isolamento das raízes, e o resto da civilização nasce por colonização. O mundo fica com regiões de civilizações que crescem até se encontrarem, em vez de vilas dispersas e iguais.

Ordem de trabalho
Spike de worldgen: StructureType em Fabric e NeoForge, uma peça com receita + seed, e o teste de independência da ordem dos chunks.
Fatia vertical: uma casa completa (pipeline simbólico → voxelização por chunk), com a mesma receita a funcionar no worldgen e no construtor físico.
Layout da vila: o planeador de lotes e ruas atual passa a correr dentro do findGenerationPoint.
Substituição: desligar a vanilla, paridade de loot e villagers, paletas por bioma.
Envelhecimento e adoção: catch-up com emissão instantânea e adoção de vilas existentes.
Duas decisões
Worldgen real ou fundação preguiçosa? Recomendo worldgen real (estrutura própria), porque dá /locate, mapas e vilas visíveis ao explorar. A alternativa é fundar a vila quando o jogador se aproxima, mais simples mas sem integração com a vanilla.
Mundos existentes: só mundos novos, ou também adotar as vilas vanilla já geradas? Adotar custa pouco com a nossa deteção por POIs, mas as casas vanilla ficam com estilo diferente.