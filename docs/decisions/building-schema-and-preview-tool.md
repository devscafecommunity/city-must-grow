# Esquema de construções (import/export) e ferramenta de pré-visualização

Projeto: City Must Grow (mod de Minecraft) + repositório irmão `minetest` (ferramenta de
desenvolvimento, github.com/LyeZinho/minetest).
Estado: decisão tomada para o formato e a arquitetura; implementação em curso (ver secção 6).

## 1. Contexto

O editor de mundo próprio (`/citymustgrow edit`, Fase 7) e o gerador procedural de estruturas
(Fase 6) precisam de duas coisas que ainda não existem:

1. Um formato de ficheiro para importar e exportar construções (editor → ficheiro → editor,
   ou editor → gerador), que sirva também de ponte com ferramentas já existentes no ecossistema
   Minecraft (WorldEdit/FAWE).
2. Uma forma rápida de testar visualmente uma construção (gerada ou importada) sem ter de abrir
   o Minecraft completo nem correr o mod — útil para agentes e scripts que validam o gerador em
   lote (várias sementes/estilos/terrenos, como já fazem os testes de propriedade da Fase 6).

## 2. Decisão: formato do schema

O editor usa **Sponge Schematic v3** (`.schem`) como formato de import/export — o formato atual
do WorldEdit/FAWE (NBT, paleta de block states + lista de posições relativas a uma origem).
Escolhido em vez de um formato JSON próprio ou do `.schematic` legado do MCEdit porque:

- É lido/escrito por qualquer instalação de WorldEdit ou FAWE já existente, sem conversão.
- É NBT, o mesmo formato de serialização que o mod já manipula nos templates vanilla (Fase 2).
- Tem paleta de block states (não só ids), preservando orientação, estado de portas/escadas, etc.

O editor de mundo ganha dois comandos novos:
- `export <ficheiro>.schem` — grava a seleção atual do editor.
- `import <ficheiro>.schem` — materializa um `.schem` na posição do editor.

O `StructureRecipe` do gerador (Fase 6) não muda de formato por causa disto: o `.schem` é uma
via de import/export para humanos e ferramentas externas, não o formato interno de replay
determinístico do gerador.

## 3. Decisão: ferramenta de pré-visualização (`minetest/`)

Repositório separado (`git@github.com:LyeZinho/minetest.git`), **não é um submódulo git** do
`city-must-grow` — está clonado solto dentro da árvore de trabalho (`minetest/`, aparece como
`?? minetest/` no `git status` do repo principal) e tem o seu próprio histórico e remoto.

Usa o motor Luanti (antigo Minetest, pacote `luanti` no repositório `cachyos-extra`) como
visualizador leve: não precisa de Minecraft, da JVM nem do mod completo a correr — só do
ficheiro `.schem` e de uma tabela de mapeamento de blocos.

Requisitos do pedido original, todos cobertos pelo desenho abaixo:

1. **Usável via MCP** — servidor MCP standalone em Python (`server/`), não acoplado a esta
   sessão; qualquer agente ou script liga-se a ele.
2. **100% compatível com o schema do WorldEdit** — lê diretamente ficheiros Sponge Schematic v3
   (a mesma decisão da secção 2), sem formato intermédio.
3. **Agentes/scripts manipulam ângulo de câmara e tiram screenshots** — tools MCP dedicadas.
4. **Rápido, leve e eficiente** — headless/offscreen only (sem janela visível), decisão fechada
   com o utilizador; nada de abrir um cliente gráfico para um humano acompanhar.

### 3.1 Estrutura do repositório `minetest/`

```
minetest/
  README.md                  # visão geral e quick start
  docs/ARCHITECTURE.md        # pipeline completo (este documento resume; lá está o detalhe)
  schema/                    # pacote Python: ler/escrever/validar Sponge Schematic v3
    sponge_schematic/
    tests/
  mapping/
    block_to_node.json        # bloco Minecraft -> nó Luanti (só visual, curado à mão)
  mod/citymustgrow_preview/   # mod Luanti: fila de comandos, posicionamento, VoxelManip
    mod.conf
    init.lua
  server/                    # servidor MCP (Python): tools load/camera/screenshot
    mcp_server.py
    tests/
```

### 3.2 Pipeline de renderização (headless)

Luanti não tem uma API de screenshot "server-side" nem um modo totalmente headless com pixels
reais (o `minetestserver` dedicado não renderiza nada; um cliente com driver nulo também não
produz pixels). A combinação que dá pixels reais sem janela visível é:

1. `minetestserver` dedicado, com o mod `citymustgrow_preview`, a correr em loopback.
2. Um **cliente real** do Luanti (não o dedicado), lançado sob `Xvfb` (framebuffer virtual X11),
   ligado ao servidor local — isto renderiza de verdade (OpenGL contra o framebuffer virtual),
   só não há monitor a mostrar a janela.
3. O mod `citymustgrow_preview` (server-side) lê uma fila de comandos (ficheiros JSON em
   `server/commands/`, um por pedido) a cada `globalstep`: `load_schematic`, `set_camera`,
   `clear`. Carregar um schematic usa `VoxelManip` para colocar os nós em lote (rápido mesmo
   para construções grandes). Definir câmara é `player:set_pos` + `player:set_look_horizontal` /
   `set_look_vertical` no jogador-fantoche que o cliente controla.
4. O screenshot em si é um atalho do **cliente** (`/screenshot` ou a tecla F12), não uma função
   de mod Lua — é simulado a enviar essa tecla ao processo do cliente dentro do Xvfb (`xdotool
   key F12`), e o ficheiro PNG resultante é lido da pasta de screenshots do mundo do cliente.
5. O servidor MCP (`server/mcp_server.py`) orquestra tudo isto: escreve o comando, espera o
   `ack` do mod, dispara o `xdotool`, espera o PNG aparecer, devolve o caminho ao chamador MCP.

### 3.3 Mapeamento de blocos

`mapping/block_to_node.json` é uma tabela curada à mão, não gerada automaticamente: começa só
com os blocos já auditados em `references/vanilla-template-research.md` (os que os templates
vanilla do mod realmente usam) e cresce sob demanda quando um `.schem` tem um bloco sem entrada
(o loader falha alto e cedo, nomeando o bloco em falta, em vez de desenhar um nó genérico
errado). É puramente visual — não há gameplay do lado do Luanti.

## 4. Não é uma nova Fase do roadmap

O roadmap do mod (`docs/roadmap.md`) exige que cada fase seja "jogável sozinha". Isto é
infraestrutura de desenvolvimento (ferramenta de teste), não uma fase de jogo — por isso não
ganha `Fase N`; fica cross-linked a partir da Fase 6 (gerador) e da Fase 7 (editor de mundo),
que são as duas consumidoras.

## 5. Riscos e limitações conhecidas

- O Luanti não está instalado nesta máquina de desenvolvimento (só disponível via `pacman -S
  luanti`, que pediu senha interativa de sudo e não foi possível instalar nesta sessão) —
  bloqueia validar o pipeline de 3.2 de ponta a ponta até alguém com sudo interativo o instalar.
- O mapeamento de blocos é só visual: um bloco com a mesma aparência pode ter comportamento de
  jogo diferente no Luanti (irrelevante aqui, mas documentar para não confundir com paridade de
  jogo).
- A automação do screenshot via `xdotool` depende de o atalho de teclado do cliente Luanti
  continuar mapeado a F12 (configurável pelo utilizador; o mod devia também conseguir ler
  `minetest.conf` do cliente para confirmar o bind antes de simular a tecla).

## 6. Estado da implementação

- [x] Decisão de formato (Sponge Schematic v3) e arquitetura do pipeline (este documento).
- [x] Esqueleto do repositório `minetest/` com o pacote `schema/` (leitura/escrita/validação de
      `.schem`, com testes).
- [ ] Comandos `export`/`import` no editor de mundo do mod (lado Minecraft).
- [ ] Mod `citymustgrow_preview` (fila de comandos, `VoxelManip`, câmara) — esqueleto escrito,
      não testado contra um Luanti real (ver riscos).
- [ ] Orquestração Xvfb + cliente + `xdotool` + servidor MCP — desenhada, não validada
      ponta-a-ponta (depende de instalar o Luanti).
- [ ] Mapeamento de blocos além do conjunto já auditado da Fase 2.
