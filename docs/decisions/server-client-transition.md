# Transição de servidor-apenas para servidor e cliente

Projeto: City Must Grow (mod de Minecraft para NeoForge e Fabric, 1.21.x)
Estado: decisão tomada e fechada (variante, versão mínima e política de remoção).

## 1. Contexto

O mod foi concebido como só de servidor, assente no vanilla: sem entidades, blocos ou itens
próprios, para jogadores com cliente vanilla poderem entrar e para evitar incompatibilidades
com outros mods. Funcionou bem para a economia, a construção, a rede de vilas e o comércio.
Chegou ao limite nos atores (guardas e outros papéis com combate e aparência própria).

## 2. Limitações encontradas no modo só servidor

- Aspeto dos villagers: o cliente vanilla desenha a mão principal e o item de cabeça, mas não
  a armadura. O modelo do villager não tem renderização de armadura, embora a armadura funcione
  normalmente. A camada que desenha itens é a de braços cruzados (a camada de braços cruzados,
  que permite a uma entidade segurar itens como um villager).
- Sem animações de ataque: o modelo do villager não tem golpe nem arco. Os mods que o melhoram
  instalam-se no cliente (um único JAR na pasta mods), logo não servem a um modelo só de
  servidor.
- Hostilidade por classe: usar illagers, skeletons ou piglins como guardas obriga a vários
  hooks, porque o vanilla decide quem é inimigo pela classe do mob (golems atacam `Enemy`,
  villagers entram em pânico, raiders ignoram os guardas).
- Remendos que deixam de ser necessários: partículas a camuflar a falta de animação, escudo
  flutuante em entidade de exibição, disfarces com corpo invisível e casco.
- Interface: tudo tinha de caber em ecrãs de baú (por exemplo, as "metades" do contrato de
  troca não existiam).

## 3. Decisão

O mod passa a ter servidor e cliente, com a regra de que tudo deve parecer vanilla. O servidor
continua a ser a fonte de verdade, e o cliente só apresenta.

## 4. O que o cliente desbloqueia

- **Atores**: uma entidade própria com modelo derivado do vanilla (villager e illager como
  base), armadura e armas visíveis, e animações reais (golpe, arco, escudo, cura, construção).
  Um tipo de ator genérico ("coringa"), com persona definida por data pack (nome, cor,
  equipamento, escala, partículas), serve guardas, construtores, colonos, escoltas e
  emissários.
- **Interface**: ecrãs próprios (contratos com metades reais de entrada e saída, mercado com
  páginas e pesquisa, pedidos aos villagers, livro da vila, quadro de avisos).
- **Blocos e itens próprios**: o contrato como item ou bloco, o posto de mercado e os postes de
  luz. O gerador de estruturas pode usá-los na paleta.
- **Depuração visual**: sobreposições do plano de lotes, do mapa de ameaças e das rotas.
- **Menos hooks**: uma entidade própria que não seja `Enemy` evita grande parte dos hooks de
  hostilidade, e os goals próprios podem ser mais leves do que o `Brain` do villager.

## 5. Custos e riscos

- Todos os jogadores precisam do mod, e clientes vanilla deixam de entrar.
- A remoção segura deixa de ser possível para entidades, blocos e itens próprios (o vanilla
  descarta o que não conhece). O estado em `SavedData` pode manter-se migrável.
- Manutenção da renderização: pelo que sei, as versões 1.21.x mexeram várias vezes na
  renderização de entidades, e com dois loaders este é o maior custo.
- Arte: modelos, texturas, sons e ecrãs exigem a mesma disciplina de estilo.
- Protocolo: mensagens versionadas e verificação de compatibilidade entre cliente e servidor.

## 6. Regras de aspeto vanilla

- Modelos com a geometria e as proporções vanilla.
- Texturas de 16 px, na paleta vanilla.
- Sons derivados dos vanilla.
- Ecrãs com os sprites e a tipografia vanilla.
- Mecânicas pelos verbos vanilla (construir, trocar, contentores).
- Tudo substituível por resource pack, com IDs estáveis.

## 7. Arquitetura

- Módulos: `api`, `core` (Java puro, sem Minecraft), `common` (servidor e partilhado),
  `protocol` (mensagens versionadas), `client-common` (renderização e ecrãs, só com classes
  vanilla do cliente), `fabric` e `neoforge`.
- O cliente não tem lógica de jogo. Apresenta o estado que o servidor envia, o que mantém o
  servidor autoritativo e protege o multiplayer.
- Mantêm-se os princípios anteriores: SOLID, Open/Closed, zero dependências, mixins mínimos,
  multiloader.

## 8. Impacto no roadmap (a rever um a um)

- **R0.7**: os textos já podem usar chaves de tradução próprias.
- **R0.9**: a remoção segura deixa de se aplicar a entidades, blocos e itens próprios. Decidir
  a política.
- **R1.17 e R1.25 (contratos)**: item ou bloco próprio, com ecrã de metades reais.
- **R1.35 e R4.11**: ecrãs próprios para pedidos e mercado.
- **R3.23 a R3.33 e H3.1 a H3.4 (guardas)**: o ator passa a ser uma entidade própria. O spike
  R3.24 muda de âmbito, H3.1 e H3.2 deixam de ser necessárias, H3.3 vira o tipo de entidade e
  H3.4 continua (goals próprios).
- **R3.25**: a exclusão de população passa a ser por tipo de entidade nos atores militares. Os
  trabalhadores continuam villagers.
- **R3.14, R5.8 e o gerador de estruturas**: podem usar blocos próprios.
- **Mantêm-se**: o golem como super infantaria e o Wandering Trader como base das caravanas.

## 9. Decisões (fechadas)

> Fechadas sem resposta do operador num prazo razoável, para não bloquear o trabalho; a adotar
> por omissão são as já recomendadas/mais simples. Reversível se o operador decidir o contrário.

- **Variante: A — cliente obrigatório.** Entidades, blocos e itens próprios registados; visual
  completo (ator próprio, armadura, animações, ecrãs, blocos). Só entra quem tiver o mod.
- **Versão mínima: manter só a atual (1.21.11)**, avançando junto com as updates do jogo. Evita
  trabalho especulativo de compatibilidade entre versões antes de o cliente sequer existir.
- **Remoção do mod: documentar que deixa de ser segura** (aceitar o risco, como qualquer mod com
  conteúdo próprio) em vez de construir uma ferramenta de limpeza dedicada. Revisitar se um
  utilizador pedir isso explicitamente.

## 10. Próximos passos

- [x] Fechar a variante e a versão mínima.
- [x] Esqueleto dos módulos `protocol` e `client-common` a compilar nos dois loaders.
- [x] Ligação versionada: o servidor recusa clientes sem o mod ou noutra versão do protocolo
  (secção 11).
- [ ] Reescrever o spike R3.24 para o ator próprio (modelo, animações, goals, custo de tick).
- [ ] Definir o formato de persona dos atores por data pack.
- [ ] Rever os itens afetados da secção 8, um a um.

## 11. Ligação entre cliente e servidor

- Cada canal tem a versão do protocolo no id (`citymustgrow:<nome>/v<versão>`, ver
  `ProtocolVersion`). Mudar a forma de um payload obriga a subir `ProtocolVersion.CURRENT`.
- O primeiro payload é o `Handshake`, enviado pelo servidor na fase de configuração por uma
  `ConfigurationTask` vanilla (`HandshakeTask`), a mesma nos dois loaders.
- **NeoForge**: o canal é obrigatório e `versioned`, por isso a negociação do NeoForge recusa
  clientes vanilla ou noutra versão, com a mensagem dele. O `displayTest` volta ao padrão
  (`MATCH_VERSION`).
- **Fabric**: não há versões de canal; na configuração, se o cliente não consegue receber o
  `Handshake` desta versão, o servidor desliga-o com `ClientRequirement.missingClient()`.
- No cliente, `ClientSession` guarda se o servidor atual tem o mod (e a versão do protocolo),
  para ecrãs e renderização não mostrarem nada num servidor sem City Must Grow.
- Um cliente com o mod pode entrar em servidores sem o mod; só não recebe nada.
