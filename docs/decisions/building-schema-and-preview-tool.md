# Esquema de construções (import/export) e ferramenta de pré-visualização

Projeto: City Must Grow (mod de Minecraft) + repositório irmão `minetest` (ferramenta de
desenvolvimento, github.com/LyeZinho/minetest).
Estado: decisão tomada para o formato; arquitetura da ferramenta corrigida depois de uma
primeira proposta (Luanti pilotado via Xvfb) ser descartada por complexidade desnecessária —
ver secção 3. Implementação em curso (secção 6).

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
`?? minetest/` no `git status` do repo principal) e tem o seu próprio histórico e remoto. O
nome é histórico; a implementação final **não usa o motor Luanti/Minetest nem nenhuma engine
de jogo** — é um programa Python à parte, sem qualquer dependência de Minecraft ou de Minetest
para correr (primeira versão desta decisão propunha pilotar um cliente Luanti real via Xvfb +
simulação de teclas; descartado por ser desnecessariamente pesado e frágil para o que é pedido:
uma vista simplificada, não um render de jogo).

Requisitos do pedido original, todos cobertos pelo desenho abaixo:

1. **Usável via MCP** — servidor MCP standalone em Python (`server/`), não acoplado a esta
   sessão; qualquer agente ou script liga-se a ele.
2. **100% compatível com o schema do WorldEdit** — lê diretamente ficheiros Sponge Schematic v3
   (a mesma decisão da secção 2), sem formato intermédio.
3. **Agentes/scripts manipulam ângulo de visualização e tiram "screenshots"** — a câmara não é
   livre (não há motor 3D real): há 4 ângulos fixos (rotações de 90° em torno do eixo vertical),
   escolhidos por uma tool `render(angle)`, que devolve um PNG.
4. **Rápido, leve e eficiente** — processo Python puro, sem framebuffer virtual, sem engine de
   jogo a arrancar; um render demora milissegundos.

### 3.1 Estrutura do repositório `minetest/`

```
minetest/
  README.md
  docs/ARCHITECTURE.md          # pipeline completo (este documento resume; lá está o detalhe)
  texturepacks/                 # resource pack(s) Minecraft (.zip) usados como fonte de texturas
  schema/                       # pacote Python: ler/escrever/validar Sponge Schematic v3
    sponge_schematic/
    tests/
  renderer/                     # pacote Python: grelha de voxels -> PNG isométrico texturado
    citymustgrow_preview_renderer/
      texture_atlas.py            # lê PNGs de dentro do .zip do resource pack
      block_mapping.py            # bloco Minecraft -> nome(s) de textura
      block_textures.json         # tabela curada à mão
      iso_render.py               # projeção isométrica 2:1, shear por afim, pintura back-to-front
      schematic_grid.py           # SpongeSchematic -> grelha numpy (height,length,width)
    tests/
  server/                       # servidor MCP (Python): tools validate/load/render
    citymustgrow_preview_server/
      core.py                     # lógica pura, testável sem transporte MCP
      server.py                   # wiring MCP (mcp.server.mcpserver.MCPServer)
    tests/
```

### 3.2 Pipeline de renderização

Sem motor de jogo nenhum: o `renderer/` lê o resource pack Minecraft diretamente do `.zip``
(`assets/minecraft/textures/block/*.png`, o mesmo layout que qualquer resource pack vanilla),
projeta a grelha de voxels do schematic numa vista isométrica dimétrica 2:1 (só 3 faces de
cubo são alguma vez visíveis: topo, e dois lados fixos) e desenha com `Pillow`, usando uma
transformação afim (3 pontos de correspondência chegam, a 4ª esquina do paralelogramo é
implícita) para distorcer cada textura quadrada no losango/paralelogramo da face. A ordem de
pintura (back-to-front) é a clássica de jogos isométricos: `sort key = (y, x+z, x)`.

Não há câmara livre nem motor 3D: "mudar de ângulo" roda a grelha 90° em torno do eixo Y antes
de projetar (`rotate_y`), dando 4 vistas (`n`/`e`/`s`/`w`). Testado visualmente com uma casa
sintética (chão de cobblestone, paredes de tronco/tábua, janela de vidro translúcida, telhado
de tijolo) nas 4 rotações — a janela e o vão de porta ficam visíveis e corretos.

### 3.3 Mapeamento de blocos (`renderer/citymustgrow_preview_renderer/block_textures.json`)

Curado à mão, começa só com os blocos mais comuns e os já auditados em
`references/vanilla-template-research.md`. Para um bloco sem entrada curada, `block_mapping.py`
tenta um nome plausível (`<nome>`, `<nome>_top`, `<nome>_bottom`) antes de desistir; se mesmo
assim a textura não existir no `.zip`, `texture_atlas.py` desenha o clássico "missing texture"
(xadrez magenta/preto) em vez de falhar o render inteiro — `render()` devolve
`missing_textures: [...]` com os nomes em falta, para a tabela crescer sob demanda sem bloquear
quem só quer ver a construção.

### 3.4 Vistas em camadas (2026-12-22)

Pedido do operador: «a capacidade de vista em camadas, ou seja sem parede ou sem telhado ou o
exterior apenas», porque «o interior e o exterior das construções ainda estão um pouco medíocres» e a
vista de fora não deixava julgar o interior.

- `minetest/tools/StructureDump.java` passa a escrever, além dos blocos, **para que serve cada célula**
  (`roles`, o papel do gerador), **as células de interior** (`indoors`, de `Indoors.of`) e os papéis
  que são mobília (`furniture`).
- `minetest/tools/render_layers.py` desenha, por estrutura, uma folha com as vistas: `exterior`,
  `back` (por trás), `no_roof` (sem telhado, paredes de pé), `no_walls` (sem paredes), `open` (casa
  de bonecas: sem telhado e sem as duas paredes do lado da câmara; as divisórias ficam), `interior`
  (só pavimentos, escadas e mobília) e `storey N` (um piso de cada vez, sem o que está por cima).
- As camadas saem do **papel**, nunca do bloco: um telhado de tábuas e um soalho de tábuas não se
  confundem. O que está construído acima da divisão mais alta conta como telhado (o remate de pedra de
  uma torre não tem papel de telhado). Regras em `citymustgrow_preview_renderer.layers`, com testes.
- Um `.schem` não tem papéis: para esses continuam os cortes por contagem do servidor
  (`cutaway_roof`/`cutaway_walls`).

Uso em `minetest/tools/README.md`. Exemplo (casa de dois pisos):

![Camadas de uma casa](../../minetest/docs/examples/layers/house_11x13_2f4b_oak_stone_2.png)

## 4. Não é uma nova Fase do roadmap

O roadmap do mod (`docs/roadmap.md`) exige que cada fase seja "jogável sozinha". Isto é
infraestrutura de desenvolvimento (ferramenta de teste), não uma fase de jogo — por isso não
ganha `Fase N`; fica cross-linked a partir da Fase 6 (gerador) e da Fase 7 (editor de mundo),
que são as duas consumidoras.

## 5. Riscos e limitações conhecidas

- A vista é só isométrica em 4 ângulos fixos, cores sólidas de textura sem iluminação real
  (sombreado fixo por face: topo/este/sul) — serve para validar forma e encaixe, não para
  avaliar estética fina.
- O mapeamento de blocos é curado à mão; blocos exóticos sem entrada caem no fallback
  automático ou no "missing texture" — `missing_textures` na resposta de `render()` é o sinal
  para ampliar `block_textures.json`.
- Depende de ter um resource pack Minecraft (`.zip`) disponível localmente
  (`texturepacks/VanillaXBR - 1.21.3.zip` neste repo); sem ele não há fonte de texturas.
- Não há paridade de física/gameplay nenhuma — é puramente visual.

## 6. Estado da implementação

- [x] Decisão de formato (Sponge Schematic v3) e arquitetura do pipeline (este documento,
      corrigido depois de descartar a abordagem via Luanti/Xvfb).
- [x] Pacote `schema/` (leitura/escrita/validação de `.schem`), testado (6 testes).
- [x] Pacote `renderer/` (projeção isométrica texturada, 4 ângulos, fallback de textura em
      falta), testado (11 testes) e verificado visualmente com uma casa sintética.
- [x] Servidor MCP standalone (`server/`) com as tools `validate_schematic`, `load_schematic`,
      `render`, `forget_schematic`; lógica (`core.py`) testada (6 testes) sem precisar de
      transporte MCP; arranque do servidor confirmado (`list_tools()` devolve as 4 tools).
- [ ] Comandos `export`/`import` no editor de mundo do mod (lado Minecraft) — por fazer.
- [ ] Ampliar `block_textures.json` para além do conjunto inicial curado, à medida que
      `missing_textures` for apontando lacunas em construções reais do gerador.
