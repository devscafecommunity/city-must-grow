# Villagers, ofícios, painéis e governação: a proposta (arquivo)

Texto da conversa de desenho tal como o operador a trouxe, em 2026-12-11, sem edição. A decisão
que dela sai, com as correções da revisão, está em
[`villagers-oficios-e-governacao.md`](villagers-oficios-e-governacao.md).

---

eu acho que estamos fazendo isso muito mais complicado do que deveria ser na questão dos villagers

Minhas ideias -> Substituir villagers vanilla completamente pelos nossos mas mantendo a mesma base de entidade para ele ser tratado como villagers -> Comportamentos simples se expandem para complexos, pois se formos dizer cada passo dos villagers isso é super passivel de quebrar tudo, ou seja deve ser feito por heranças dispersas ou seja villager tem os comportamentos de villager, quando ele tem um officio ele ganha os comportamentos daquele oficio, ex: ferreiro, ele é um villager, mas o officio dele obriga ele a reparar iron golens, forjar etc, clerigo continua sendo um villager mas o officio dele o obriga a curar os villagers,

alem disso vamos ter mais blocos par o nosso mod ser mais vivo, 
mesa do estrategista -> Cria officio de guardas (varios podem ter o officio com apenas um bloco mas é limitado por nivel da vila e população) 

Mesa de negocios -> Cria mercadores,

Os villagers tem paineis novos e eles deixam de negociar por si proprios devendo ir na mesa dos villagers que fazem troca e interagindo para abrir um painel novo,

na pagina dos villagers podem ter interações sociais, muito proximo ao que o comes alive fazia porem queremos algo mais estilizado ao que temos 

Assim vamos poder criar uma historia rotina e etc para a vila ser mais

Concordo com a direção: uma base simples, comportamentos por ofício, blocos novos e a troca feita nas mesas. Discordo só num ponto, que é substituir a entidade, e acho que simplifica ainda mais não o fazer.

Estender em vez de substituir

O vanilla já oferece o mecanismo que descreveu: ofício, bloco de trabalho e nível. Um mod com cliente pode registar ofícios novos com blocos novos, e os villagers reclamam-nos sozinhos, sobem de nível e mostram a roupa do ofício. Não é preciso tipo de entidade novo.

	Estender (ofícios novos)	Substituir (tipo novo)
Código vanilla que compara o tipo	Continua a funcionar	Partido (conversão de zombie e cura, relâmpago em bruxa, /summon, ovos de spawn, advancements e loot por tipo)
Mundos existentes	Funcionam	Exigem conversão
Outros mods	Reconhecem-no	Podem ignorá-lo
Mixins	Poucos	Mais
Controlo da IA	Total (o Brain é substituível)	Total

Se mais tarde se provar que é necessário, a subclasse de Villager com conversão fica como plano B. Para começar, não vejo o que ela traga que os ofícios não deem.

Comportamento por composição

Concordo com "simples que se expande". Eu faria composição e não herança: cada ofício é dados mais uma lista de módulos de comportamento, e o villager base mantém só o essencial (dormir, comer, fugir, socializar).

java
interface RoleModule {
    Id id();
    boolean applicableTo(VillagerContext v);   // nível, necessidades, stock
    Optional<Order> propose(VillagerContext v); // propõe uma ação com prioridade
}
Ferreiro: RepairGolem, Forge (as cadeias de ofício da R1.32). Clérigo: Heal. Cartógrafo: Plan, Explore. Guarda: Patrol, Defend, Formation.
O nível do villager desbloqueia módulos, com a mecânica vanilla (pedra a diamante).
Isolamento de falhas: cada módulo corre dentro de um try/catch. Se falhar muitas vezes, é desativado para aquele villager e fica no registo. Assim um módulo partido não derruba a vila nem o servidor.
Árbitro (a Utility AI que já tem) escolhe entre as ordens propostas, e cada módulo é testável sozinho.

Isto responde ao seu receio de descrever cada passo. Ninguém reescreve o villager, só acrescenta módulos.

Blocos e ofícios
Mesa do estratega → ofício de guarda. O vanilla permite vários villagers por um mesmo ponto de interesse (o ponto de reunião, pelo que sei, aceita dezenas). O limite por nível da vila e população fica num controlador seu que escolhe quem pode ser promovido, e não no número de vagas do bloco. Confirmar no spike.
Mesa de negócios → ofício de mercador.
Ofícios vanilla existentes (ferreiro, clérigo, cartógrafo) ganham módulos sem bloco novo.

Quanto à aparência dos guardas, o villager não renderiza armadura, mas agora há cliente: uma variante de modelo para o ofício de guarda (braços livres, arma com animação, armadura pintada ou numa camada própria).

A troca passar para as mesas

A ideia é coerente com a economia (preços da Fase 4, contratos), mas custa caro em vanilla, por isso peço uma decisão consciente:

Perde-se o halls de troca dos jogadores (descontos por cura, trocas bloqueadas) e a compatibilidade com mods que mostram ou automatizam as trocas dos villagers.
Ganha-se o centro económico único, o painel novo e a rotina "o villager trabalha, o mercador vende".
Meio-termo: um interruptor vanilla_trading (ligado, desligado, ou só nas mesas). Recomendo o interruptor, com a mesa como modo padrão.
O painel social

O que descreve (rotina, história, relações, ao jeito do Comes Alive) é um subsistema grande. Para não crescer sem fim, faria uma fatia vertical em camadas:

Rotina: horário por ofício e fase do dia (o sistema de horários vanilla).
Necessidades: comida, descanso, segurança e convívio, poucas e simples.
Relações: um grafo mínimo (família, amigos, rivais) com poucos tipos de aresta.
Diálogo: frases por modelos (ofício, traços, eventos recentes, reputação do jogador) em data packs, com chaves de tradução, sem texto livre.
Crónica da vila: registo de eventos (raids, nascimentos, obras) que alimenta o livro do bibliotecário mais tarde.

Estado mínimo por villager (traços e poucas relações), atualizado a baixa frequência, com envelhecimento abstrato quando o chunk está descarregado.

Riscos
Âmbito social: é o mais perigoso. A fatia vertical acima é o contrapeso.
Compat da troca: a decisão do interruptor.
Arte: texturas de ofício e blocos novos, e os modelos por ofício.
Mudança em relação ao que já está decidido: os guardas deixam de ser "atores" próprios e passam a ser villagers com ofício. O R3.25 simplifica, e o H3.3 (coringa) vira o ofício base.
Spike sugerido
Registar um bloco, um ofício e um tipo de ponto de interesse novos e ver a reclamação por villagers, incluindo mais de um por bloco.
Cancelar a interação de troca e abrir um painel próprio.
Variante de modelo e de animação para o ofício de guarda.
Trocar o Brain por uma estrutura de módulos com isolamento de falhas, e medir o tick.

Duas respostas para avançar: aceita estender em vez de substituir, e prefere o interruptor vanilla_trading em vez de tirar a troca vanilla à partida?

- Perde-se o halls de troca dos jogadores (descontos por cura, trocas bloqueadas) e a compatibilidade com mods que mostram ou automatizam as trocas dos villagers.
- Ganha-se o centro económico único, o painel novo e a rotina "o villager trabalha, o mercador vende".
- Meio-termo: um interruptor vanilla_trading (ligado, desligado, ou só nas mesas). Recomendo o interruptor, com a mesa como modo padrão.

A questão e que por exempo o painel atual você abre em qualquer lugar ao carregar em um botão por exemplo o atual pode passar para um painel no mercador ou então se não tiver um faz-se igual no Mount and blade a vila se faz troca no centro dela, ou seja o lectern vira o painel da vila, o que eu acho ruim e ter isso em qualquer lugar, uma boa ideia e copiarmos coisas boas do M&B Wb e Civ6 alem disso eu acho que o ui pode ter um rework por exemplo um inventario de villagers (Garrison ou Censo), assim a vila continua autonoma mas te da mais informações a mesma coisa com a arvore de construções que continua plana

A regra "o painel não abre em qualquer lado" é boa, por três razões: dá presença física à vila, o comércio fica limitado ao sítio onde há alguém a vender, e fecha uma superfície de exploits em multiplayer (negociar à distância). Assumo que continuamos com a abordagem de estender os villagers com ofícios novos, e digo-o já se não for isso.

Painéis distribuídos pelas mesas

Cada ofício passa a governar um painel, e a vila deixa de ter um ecrã único e global:

Âncora no mundo	Painel	Conteúdo
Quadro da Vila (praça, ao lado do sino)	Resumo	População, comida em dias, tesouraria, prosperidade, alertas, crónica recente
Mesa de Negócios / mercador	Mercado	O painel atual de compra e venda, contratos, procura da vila
Mesa do Estratega	Guarnição	Guardas e golems, equipamento, postos, prontidão
Mesa do Cartógrafo	Obras e rede	Planos de obra, expansão, colónias, vilas vizinhas, caravanas
O villager (interagir)	Social	Conversa, presentear, perguntar pela vila

Escolheria um bloco novo para a âncora do resumo, e não o lectern nem o sino. O lectern é o posto de trabalho do bibliotecário, e os villagers vão reclamá-lo. O sino já toca o alarme da Fase 3, e usá-lo para abrir um painel confundia as duas funções. O gerador de estruturas coloca o quadro automaticamente na praça.

Se uma vila ainda não tem mercador, o mercado vive no quadro (modo M&B: troca-se no centro). Quando passa a haver mesa e mercador, o mercado muda para lá.

O que copiar do Mount & Blade e do Civ6

Mount & Blade (Warband):

O comércio no centro da povoação, com preços e stock por local (já o tem na Fase 4).
Barras simples de prosperidade e de relação.
O ecrã de guarnição.
Os "notáveis" que pedem tarefas, que podem ser os pedidos da vila (R4.8).

Civ6:

A explicação do rendimento (de onde vem cada número), que casa com os seus comandos why.
Habitação e comodidades, que correspondem a camas e contentamento.
A lista de edifícios com custo, requisitos e estado.
As rotas de comércio e os níveis de reputação com benefícios.

A evitar: a microgestão (gerir casa a casa) e as folhas de cálculo. O jogador influencia, não manda: sugere prioridades, doa materiais, faz encomendas.

Censo e Guarnição

Serve de inventário de villagers sem tirar autonomia à vila:

Censo: lista filtrável por ofício, nível, atividade atual, casa, necessidades (fome, cansaço), ferimentos. Quantos empregos há contra quantos estão ocupados, quantas camas livres, dias de comida.
Guarnição: guardas e golems, equipamento, patrulhas, "classificação de defesa" e as ameaças conhecidas.
Ação segura: destacar um villager no mundo (um brilho do lado do cliente), sem controlá-lo.
Obras: o catálogo plano

Percebi que quer manter o catálogo de edifícios plano (sem árvore de dependências). Concordo, e proponho torná-lo informativo em vez de hierárquico:

Cada tipo mostra o estado (construído, planeado, bloqueado) e porquê (falta cartógrafo nível 2, faltam 40 de pedra), o custo e o benefício.
Pistas do que desbloqueia ("com cartógrafo: muros") sem desenhar uma árvore.
Uma fila de obras visível, com ordem, custo e tempo. Pode "sugerir" uma prioridade gastando reputação, e a vila decide.
Informação por reputação (opcional)

Os detalhes (stock exato, relações, planos) só aparecem acima de certo nível de reputação com a vila. Evita sobrecarga e dá valor às relações.

Estilo e arquitetura
Aspeto vanilla: separadores como os do inventário criativo, sprites de GUI vanilla, ícones com itens vanilla (esmeralda, pão, ferro) para os recursos.
O cliente só apresenta: o servidor monta modelos de vista no core (CensusView, GarrisonView…, testáveis com instantâneos), envia-os por mensagens versionadas e atualiza-os a baixa frequência enquanto o painel está aberto.
Multiplayer: cada jogador vê a sua vista (pela reputação), com limite de frequência nos pedidos.
Duas confirmações
A âncora do resumo é um bloco novo, o Quadro da Vila, junto ao sino, em vez do lectern?
O catálogo "plano" é isto: uma lista informativa com estados, motivos e requisitos, sem árvore de dependências?
A evitar: a microgestão (gerir casa a casa) e as folhas de cálculo. O jogador influencia, não manda: sugere prioridades, doa materiais, faz encomendas.

Eu ainda vou mais longe! o user pode ter a possibilidade de gerir porem ele 1. Deve comprar cidadania na vila (pode ter varias cidadanias) deve ter uma reputação super alta para virar prefeito etc.

isso pode ser uma boa adição, alem disso pode-se comprar casas por isso o construtor ganha tambem uma mesa de trabalho

É uma boa adição, e resolve uma tensão que tínhamos: como dar poder ao jogador sem tirar autonomia à vila. O jogador conquista um papel, e o que esse papel faz é definir a direção, não dar ordens. A vila decide a execução.

Escada de estatuto
Nível	Como se chega	O que desbloqueia
Visitante	Por defeito	Mercado, trocas
Amigo	Reputação ≥ X	Descontos e mais informação no Quadro
Cidadão	Compra (taxa mais reputação ≥ Y)	Comprar ou encomendar casa, direito a proteção, painéis de Censo e Guarnição
Notável	Reputação ≥ Z mais contributos (obras financiadas, defesa)	Propor decretos ao prefeito
Prefeito	Reputação muito alta, ser cidadão com casa, e superar o prefeito atual (ou vaga)	Decretos

Várias cidadanias: sim, com custo crescente e um teto (por defeito 3), para um só jogador não coleccionar o mundo. Um limite à parte de vilas governadas (por defeito 1, ou 2 depois de provas dadas).

Decretos em vez de ordens

O prefeito altera políticas, que entram no motor de regras e na Utility AI como modificadores de pesos. A vila continua a decidir o resto:

Fiscalidade (imposto sobre trocas e propriedade, com limites).
Prioridades de obra (defesa, comida, habitação, expansão).
Postura militar (alerta, tamanho da guarnição).
Imigração e colonização (agressividade da expansão).
Comércio (acordos e embargos com vilas vizinhas).

Cada decreto custa influência (um recurso que regenera e cresce com o estatuto) e tem cooldown. A vila tem um indicador de aprovação. Decisões más fazem-na descer, e abaixo de certo ponto há emigração e perda do cargo. É o que mantém o poder equilibrado.

Comprar casas e a mesa do construtor
Casa: comprada a uma já existente, ou encomendada num lote livre. O construtor da vila fá-la, com o custo em materiais mais uma taxa. O preço vem do custo da obra e da prosperidade, e o dinheiro entra na tesouraria.
Limite de venda: só uma percentagem das casas é vendável (por defeito, cerca de 30%), para não esvaziar a vila de camas e travar o crescimento.
Imposto de propriedade recorrente. Se falhar o pagamento, a casa volta à vila. É um sumidouro de esmeraldas útil.
Mesa do Construtor → ofício de construtor. O número e o nível dos construtores limitam as obras em paralelo (R2.11) e a velocidade. As encomendas dos jogadores usam-nos.
Proteção: duas versões, a configurar. Uma suave (entrar ou mexer na casa de outro cidadão desce a reputação e chama os guardas), e uma dura (bloqueio de ações), que exige integração com plugins de claims por evento cancelável (o LotClaimCheck que já tínhamos previsto).
Salvaguardas em multiplayer

Esta é a parte que mais cuidado exige:

Prefeito único por vila, escolhido pelo ranking de estatuto, com histerese (margem de 20% e período de espera) para não haver trocas por pouco.
Sem poderes de destruição: o prefeito não expulsa nem destrói à vontade. Tem tetos de imposto e os embargos têm duração máxima.
Inatividade: se o prefeito não aparece em N dias reais, o cargo fica vago e a vila segue em autonomia total.
Registo de auditoria de decretos e compras (como a R4.4), e override para administradores.
Jogo a solo: funciona igual, com o jogador a ser o único candidato.
Riscos
Âmbito: governação é um subsistema grande ("um jogo dentro do jogo"). Fatia vertical: cidadania, compra de casas, prefeito com três ou quatro decretos.
Economia: taxas e impostos precisam de contrapartida para não haver inflação nem vilas falidas (liga à R4.7).
Estado novo: cidadanias, propriedade e governação em SavedData versionado.
Claims: a proteção dura depende da compatibilidade com mods de proteção.
Itens que eu registaria na Fase 4 (se quiser, depois)
Escada de estatuto e informação por nível (P1).
Cidadania: compra, teto e custo crescente (P1).
Propriedade: casa comprada, encomendada, venda limitada, imposto e reversão (P1).
Ofício de construtor e mesa (liga à R2.11) (P1).
Prefeito: eleição por ranking com histerese, inatividade, aprovação (P2).
Decretos como modificadores de pesos, com custo e cooldown (P2).
Auditoria e salvaguardas multiplayer (P1).
Proteção suave de propriedade, com a dura opcional (P2).
Duas decisões suas
Proteção de casas: começamos pela suave (reputação e guardas), com a dura como extra opcional?
Escolha do prefeito: ranking automático de estatuto com histerese (simples), ou queria já uma eleição em que os cidadãos votam?

O cargo de prefeito/lider deve variar podendo ter villagers no lugar ou até mesmo o proprio player, talvez com uma eleição.

Isso resolve bem a tensão entre autonomia e poder do jogador. O cargo de líder existe sempre, e quem o ocupa varia (um villager ou um jogador). A vila nunca fica sem direção, e o jogador governa só quando ganha o cargo.

Um cargo, dois tipos de titular

O motor de governação só conhece "o líder da vila". Há duas implementações do mesmo contrato, o que dá um único caminho de código:

Líder NPC: um villager com prestígio. Escolhe os decretos sozinho, segundo o seu estilo de liderança.
Líder jogador: escolhe os decretos à mão, pagando influência (como já desenhámos).

Os decretos são os mesmos para os dois: modificadores de pesos no motor de regras e na Utility AI, em dados, com custo e cooldown.

Estilo de liderança dos NPC

O estilo vem do ofício e do percurso do villager, e dá carácter a cada vila sem ninguém desenhar nada:

Perfil	Origem típica	Tende a
Militarista	Estratega, guardas	Mais guarnição, muros, alerta alto
Mercantil	Mercador	Comércio e acordos com vizinhas, impostos baixos
Expansionista	Cartógrafo	Colonização e obras de expansão
Cuidador	Clérigo	Habitação, comida, saúde
Construtor	Construtor	Obras, infraestruturas
Eleição

Uma só mecânica serve para NPC e jogador. É um motor determinístico no core, testável sem o jogo:

Candidatos: até três NPC por prestígio (nível do villager mais feitos: defesa, comércio, obras). Jogadores elegíveis (cidadão com estatuto suficiente) candidatam-se na janela de candidaturas.
Eleitorado: os villagers adultos, agrupados em fações (agricultores, guardas, mercadores, artesãos, desempregados), cada uma com as suas preocupações lidas do estado da vila (fome, defesa, habitação, comércio). Mais os jogadores cidadãos, que votam explicitamente.
Votação: cada fação apoia o candidato cujo programa melhor responde às suas preocupações, mais um bónus pelas relações e pela reputação. Um pouco de ruído determinístico (seed) para desempates.
Peso do jogador: um voto de jogador vale vários NPC, com teto (por exemplo, até ~10% do eleitorado por jogador). Um jogador pesa, mas não decide sozinho numa vila grande.
Campanha (opcional): o candidato escolhe duas promessas. Cumpri-las sobe a aprovação, quebrá-las desce.

Os resultados vão para a crónica da vila e aparecem no Quadro.

Mandato e sucessão
Mandato por dias de jogo, com um período mínimo de candidaturas em tempo real (por exemplo, 48 h) para dar tempo a quem não está online.
Vagatura: se o líder NPC morre (num raid, por exemplo), o adjunto assume até à próxima eleição. Se o líder jogador fica inativo, o cargo fica vago e a vila entra em regência.
Voto de desconfiança: abaixo de certa aprovação, convoca-se eleição antecipada.
Vilas pequenas (abaixo de uma população mínima) não fazem eleição: o líder é o fundador ou o mais prestigiado.
Limite de mandatos consecutivos para jogadores, opcional.
Caminhos do jogador ao poder
Eleição normal, o caminho competitivo.
Patrocinar uma colónia (financiar a caravana de colonos) e ser o seu líder fundador. É a via com menos concorrência e liga ao sistema de colonos.
Riscos e salvaguardas
Âmbito: uma fatia vertical chega para começar: líder NPC com estilo, quatro decretos, ciclo de eleição com candidatos NPC e candidatura e voto de jogadores, e sucessão por morte e inatividade. A campanha e o voto de desconfiança vêm depois.
Sem poderes destrutivos nem para o NPC nem para o jogador (tetos de imposto e embargos com duração máxima), e registo de auditoria.
Dados: governação em SavedData versionado. As políticas e os estilos em data packs (Open/Closed).
Testes: propriedades do motor eleitoral (determinismo, monotonia: mais aprovação nunca dá menos votos, sem resultados negativos).
Duas decisões
Peso do voto do jogador: teto de ~10% do eleitorado por jogador, ou prefere um voto igual a um (e o NPC decide por maioria)?
Duração do mandato: em dias de jogo com janela mínima em tempo real (a minha recomendação), ou em tempo real puro?