# Livros-guia: o manual de um ofício, aberto na hora

> Pedido (2026-12-22): «Já que estamos a trabalhar no ofício do ferreiro, vamos alargá-lo. Fazer
> LIVROS GUIA; a nossa base é o Tinkers' Construct. Estes livros devem ter uma UI a explicar o básico
> dos ofícios e as mecânicas do jogo. O primeiro será "Man at Forge": explica como funciona a forja do
> jogo, cada coisinha e detalhe.»

O Tinkers' Construct é o modelo da **experiência** (um item que abre um livro ilustrado), não de
arte nem de texto: nada dele foi copiado. Vão seguir-se mais livros, um por ofício ou mecânica, por
isso o sistema conta tanto como o primeiro livro.

Não confundir com os **livros de perícia** ([`livros.md`](livros.md), `citymustgrow:skill_book`):
esses leem-se devagar, em dias de jogo, e dão experiência. Um livro-guia abre-se na hora, não ensina
nada à ficha e não tem tempo de leitura. São dois itens, dois componentes e duas capas.

## 1. Decisões

| Decisão | Opções | Escolha | Porquê |
|---|---|---|---|
| O que é um livro-guia | um item por livro; um item com o livro num componente | **um item** (`citymustgrow:guide_book`) com o id do livro no componente `citymustgrow:guide` | um livro novo são dados, não código (o padrão de `skill_book`) |
| Onde vive o livro | data pack (servidor); recursos (cliente) | **recursos do cliente**: `assets/<ns>/citymustgrow/guide/<id>.json` | é apresentação; um resource pack junta ou reescreve livros; o servidor só conhece os ids dos que entrega (`common.guide.Guides.SHIPPED`) |
| Quando se lê o ficheiro | *reload listener*; ao abrir | **ao abrir** (`GuideBooks.read`) | sem listener nos dois loaders; um F3+T vê-se na abertura seguinte; um livro partido diz o erro no log e «faltam as páginas» na barra de ação |
| Como abre | pacote do servidor; no cliente pelo componente | **só no cliente**: `GuideBookItem.use` chama o gancho que as entradas de cliente dos loaders ligam a `GuideBooks::open` (o caminho do mapa do reino) | sem pacote e **sem mexer no `ProtocolVersion`** (continua 43) |
| Textos | no JSON; chaves de língua | **chaves de língua** (ou texto simples), com `*ênfase*`, `[ligações](capítulo/página)` e `{factos}` | as duas línguas de sempre; o livro pagina-se sozinho em qualquer delas |
| Números | escritos nas frases; factos | **factos**: nenhuma frase tem um algarismo; o livro traz `"facts"` e um teste confere cada um com as regras do jogo (§4) | o livro não apodrece quando o equilíbrio muda |
| Receitas | lidas do cliente; escritas no livro | **escritas no livro** pela ferramenta, lidas do ficheiro da receita, e conferidas por teste | em 1.21.11 o cliente não recebe as receitas do servidor |
| Paginação | à mão; automática | **automática e pura** (`GuideLayout`, sem classes do jogo): a fonte é só uma medida | traduções de comprimentos diferentes nunca transbordam; testa-se e pré-visualiza-se sem o jogo |
| Ecrã | textura de livro; kit de UI | **kit de UI** (`KitScreen`, tema pergaminho): moldura de madeira, duas folhas, botões do kit | regra do projeto; muda com o tema |
| Capa | um modelo por livro; tinta | **um modelo** (`guide_book_cover` tingida por `custom_model_data.colors[0]` + `guide_book_trim` com latão e uma bigorna), desenhado no `itemsmith` | um livro novo não precisa de textura; distingue-se do livro de perícia (vista de frente, cantos de latão) |
| Nome | `item_name` no stack; pelo item | **pelo item** (`GuideBookItem.getName`: o título do livro pelo id) | um livro feito por receita, comprado ou dado por comando tem o mesmo nome |
| Como se arranja | — | receita sem forma **livro + lingote de ferro**; o armeiro da vila vende-o no **nível 1 por 1 esmeralda**; aba **Mercadorias** do criativo | barato de propósito |
| Oferta ao primeiro uso de uma estação | sim; não | **não feito** | pedia um registo persistente por jogador de «já o teve»; fica para depois (§8) |

## 2. O formato

`client-common/src/main/resources/assets/citymustgrow/citymustgrow/guide/<id>.json`:

```json
{
 "title": "citymustgrow.guide.man_at_forge.title",
 "subtitle": "citymustgrow.guide.man_at_forge.subtitle",
 "cover": "#7A2E1E",
 "facts": {"heat.red": "650", "grind.from": "6"},
 "chapters": [
  {"id": "heating", "title": "citymustgrow.guide.man_at_forge.heating.title", "pages": [
   {"id": "bands", "elements": [
    {"type": "heading", "text": "..."},
    {"type": "paragraph", "text": "Rubro aos {heat.red} graus; vê [a têmpera](quenching)."},
    {"type": "items", "items": ["citymustgrow:forge", {"id": "citymustgrow:weapon_part", "model": ["sword/blade_type_xii"], "tint": "#C2C3C7"}], "caption": "..."},
    {"type": "recipe", "recipe": "citymustgrow:smiths_hammer", "grid": ["minecraft:iron_ingot", "minecraft:iron_ingot", null, "...9 células"], "result": "citymustgrow:smiths_hammer", "shapeless": false, "label": "..."},
    {"type": "steps", "steps": [{"hold": "minecraft:charcoal", "text": "..."}, {"text": "..."}]},
    {"type": "table", "widths": [3, 2], "header": ["...", "..."], "rows": [["...", "{heat.red}°"]]},
    {"type": "callout", "kind": "tip|warning|note", "text": "..."},
    {"type": "image", "texture": "citymustgrow:textures/...png", "width": 64, "height": 32, "caption": "..."}
   ]}
  ]}
 ]
}
```

- Um **capítulo** começa numa página nova com o seu título; cada **página** do autor começa numa
  página nova e continua pelas seguintes quando é comprida. O **índice** é gerado (primeiras páginas).
- Uma ligação aponta para `capítulo` ou `capítulo/página`.
- Um item é um id, ou `{id, model, tint}` para os itens cujo aspeto vem dos componentes (as
  *strings* e a cor de `custom_model_data`: peças de arma, lupa, metal em obra).
- Uma receita sem forma desenha-se numa linha (o que entra, seta, o que sai e o nome).
- Leitura tolerante: tipo de elemento desconhecido é **saltado com aviso** no log; estrutura partida
  (sem título, linha de tabela com células a menos, grelha sem nove células, cor inválida) recusa o
  livro com a mensagem a dizer onde (`man_at_forge: chapter heating/bands: table: ...`).
- Os factos são texto neutro de língua (ponto decimal nas duas línguas).

## 3. Como juntar um livro

1. `tools/guides/<livro>.py`, ao lado de `man_at_forge.py`: um `Book(id, (título EN, título PT),
   (subtítulo...), "#cor")` e os capítulos com `chapter`, `page`, `h`, `p`, `steps`, `table`,
   `tip`/`warn`/`note`, `items`, `recipe("<id da receita>")` (lê a grelha do ficheiro da receita) e
   `fact("nome", valor)` para cada número. Cada texto é um par `(inglês, português)`.
2. `minetest/.venv/bin/python -B tools/guides/<livro>.py` escreve o JSON do livro e as chaves
   `citymustgrow.guide.<id>.*` nos dois ficheiros de língua (tira as antigas do livro e põe as novas).
3. Se o mod o entrega: uma entrada em `common.guide.Guides.SHIPPED` (id e cor da capa) e a receita
   `recipe/guide_book_<id>.json` (com `citymustgrow:guide` e a cor em `custom_model_data.colors`).
4. Um teste de verdade para o livro (§4): copiar `GuideBookTruthTest` e trocar a tabela `truth()`.
5. Pré-visualizar (§5), olhar, corrigir.

Um livro de um resource pack de terceiros não precisa de nada disto: basta o JSON e as suas línguas;
dá-se com `/give @s citymustgrow:guide_book[citymustgrow:guide="ns:livro"]`.

## 4. Como os factos se mantêm verdadeiros

Fez-se a opção **(b)** do pedido, com metade da (a):

- **(a, em parte)** a ferramenta lê do data pack o que lá está (`forging/rules.json`, famílias,
  materiais, qualidades, contagens de peças, e as receitas todas); as constantes Java (calor,
  estações, regras de golpe, preços do ferreiro) estão escritas no script com o nome da classe ao lado.
- **(b)** `common` → `GuideBookTruthTest` (5 testes) é quem garante:
  - **cada facto** do livro é igual ao que as regras dão (`Heat`, `Stations`, `Forging` com as regras
    carregadas, `HitRules`, `SmithWares`, `ForgeContent`, `MetalItem`, o data pack das armas); um
    facto que o teste não conheça falha; os limiares da qualidade e os pesos do processo são
    **sondados** nas próprias funções (`Forging.quality`/`process`), não copiados;
  - **nenhuma frase tem um algarismo** fora de `{factos}`, nas duas línguas;
  - todas as chaves existem nas duas línguas, com os mesmos factos, e não sobram chaves do livro;
  - todas as ligações apontam para uma página que existe;
  - cada receita desenhada é a do data pack (grelha, resultado, camada do ícone) e o livro mostra
    **todas** as das ferramentas, estações, os 20 punhos/hastes e a do próprio livro;
  - cada item mostrado existe (os nossos nos `items/` do mod, os vanilla no jar do jogo) e cada
    camada tem textura e modelo; a capa de cada livro entregue é a do seu ficheiro e a da receita;
  - as **afirmações por palavras** (os exemplos trabalhados: ferro forjado sem falha fica em bom
    equilíbrio a um ponto da boa têmpera, só os aços caldeado e temperado dão obra-prima, a tabela da
    feitura da arma montada, «a mais rápida», «a que mais dura»...) estão no teste uma a uma.
- `client-common` → `ShippedGuidesTest` pagina o livro inteiro nas duas línguas em dois tamanhos de
  janela (404x236 e 304x224) e falha se algo sair da página, se uma ligação ou um facto faltar.

Mudar um número do equilíbrio sem atualizar o livro falha o `:common:test` com o nome do facto;
corre-se a ferramenta do livro e, se o número vinha de uma constante Java, muda-se no script.

### Onde o código e o documento da forja não coincidem

Ao escrever o livro pelo código (que ganha), encontrou-se:

- `forja-e-armas.md` §2 diz «massa total = soma das peças × material»; no código (`Armoury.stats`) o
  fator do material pesa as peças **de metal** (cabeça, guarda, pomo), não o punho.
- O livro diz o que o código dá para os minérios ímpares (1 dá 1 lupa, 2 dão 3, 3 dão 4, 4 dão 6);
  o documento diz «1,5 por minério».
- Com punho feito à mesa (sempre comum) e o arredondamento para baixo, **uma arma do jogador nunca
  passa de «bom equilíbrio»**, e só com cabeça de boa têmpera (aço): nem com todas as peças forjadas
  em obra-prima passaria de «boa têmpera». O livro di-lo com todas as letras; é uma consequência das
  regras que talvez mereça revisão (punhos de melhor feitura para o jogador).
- Há duas peças ditas à parte em `rules.json` (montante e ponta quadrada de pique); o documento só
  fala da regra geral.

## 5. Pré-visualizar sem abrir o jogo

```
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
GUIDE_PREVIEW=$TMPDIR/guide-preview ./gradlew :client-common:test --tests '*ShippedGuidesTest*'
```

Escreve `<pasta>/<livro>/<língua>/spread-NN.png` (cada par de páginas, a 3x). É o **mesmo**
`GuideLayout` e as mesmas medidas de página do ecrã (`GuideScreen.metrics`); só a pintura é da
ferramenta (`GuidePreview`, nos testes do `client-common`): pergaminho liso, uma fonte do sistema
apertada às larguras da fonte do jogo, ícones lidos das texturas do repositório e do jar do jogo que
o Gradle guarda; os blocos nossos (modelos 3D de texturas vanilla) aparecem como um quadrado com
iniciais.

![Índice e primeiro capítulo](img/livros-guia-indice.png)
![A bigorna, passo a passo](img/livros-guia-bigorna.png)
![Receitas em português](img/livros-guia-receitas.png)

## 6. O ecrã

`client.guide.GuideScreen` (`KitScreen`): duas folhas lado a lado; ao fundo `<`, índice, voltar e
`>`; roda do rato, setas, A/D, PageUp/PageDown, Home/End e Backspace (voltar); ligações sublinhadas
que se clicam, com histórico; número de cada página; Esc fecha; não pausa. A janela encolhe com a
escala da GUI e o livro volta a paginar-se. A última folha de cada livro fica em
`config/citymustgrow-guides.json`. Passar o rato por um item mostra o seu nome.

## 7. O que não está verificado

- **O ecrã nunca foi visto no jogo** (regra: só testes sem janela). Compila contra o 1.21.11 e a
  paginação é a testada, mas não se viu: a moldura e as folhas do kit a este tamanho, os glifos dos
  botões (`≡` e `↶` podem não existir na fonte do jogo), o sublinhado das ligações, os ícones
  compostos das peças (`custom_model_data` montado no cliente), o texto por cima dos botões do rodapé
  esquerdo numa página cheia, e se a imagem (`image`) desenha com o `blit` usado.
- A pré-visualização mede o texto com uma **tabela aproximada** das larguras da fonte do jogo (6 por
  glifo, os estreitos à parte); no jogo mede a fonte verdadeira, por isso as quebras de linha podem
  cair noutra palavra (nunca fora da página: a paginação é refeita com a medida real).
- O ícone da capa só foi visto na folha do `itemsmith`, não no inventário.
- NeoForge só compilado; o GameTest correu no Fabric.
- O elemento `image` não é usado pelo Man at Forge (sem imagens nossas que ajudem ainda).
- Um bloco que não se parte (uma linha de tabela, um aviso) mais alto do que a página inteira
  transbordaria: o `ShippedGuidesTest` apanha-o, o ecrã não o resolve.

## 8. Por fazer

- Oferecer o Man at Forge a quem usa uma estação da forja pela primeira vez (pede um registo por
  jogador; o gancho limpo é `Stations.use`).
- Desenhos próprios nas páginas (o forno com fole, as cores do calor) e as estações com o seu ícone
  verdadeiro na pré-visualização.
- Marcadores e pesquisa no livro; abrir o livro na página certa a partir de uma estação (clique com
  o livro na mão).
- Escudos: existem como itens da primeira vaga, feitos à mesa, e não passam pela forja; o livro não
  fala deles.

## 9. Os próximos livros

Um por ofício ou mecânica, cada um com o seu teste de verdade:

1. **A vila e o seu crescimento**: níveis, necessidades, edifícios e graus, o construtor.
2. **Comércio e caravanas**: o mercado, preços, encomendas, o mestre da caravana.
3. **A guarnição e as árvores de tropas**: alistar, promoções, o arsenal, formações.
4. **O mapa do reino**: camadas, marcadores, marchas, a Mão do cartógrafo.
5. **Gente e casamentos**: o censo, conversas, laços, namoro e família, a reputação.
6. **Reinar**: o Direito de Reinar, cargos, leis e tréguas.
7. **Os ofícios da vila**: cada posto de trabalho nosso e a sua cadeia de produção.
8. **Armas e mãos**: proficiências, duas mãos, escudos, a ficha do jogador e os perks.
9. **Missões e tavernas**: pedidos, mercenários, companheiros.
10. **Muralhas, ruas e estradas**: o cartógrafo, portões, pontes.

## 10. Estado

Feito no ramo `feat/livros-guia`: o sistema, o item, o ecrã, o Man at Forge (14 capítulos, EN e
PT-PT), o teste de verdade, a pré-visualização, a venda no armeiro e o GameTest.

## Como se obtém o livro

O mestre ferreiro entrega «O Homem à Forja» ao aceitar um aprendiz, uma só vez (decisão
[aprendizes](aprendizes.md)). Já não há receita de mesa (`recipe/guide_book_man_at_forge.json` foi
retirada) nem venda nas ofertas do ferreiro. Quem é ou foi aprendiz de ferreiro e não traz o livro
consigo compra outro por `SmithWares.GUIDE_PRICE` na ficha de qualquer ferreiro; a mais ninguém se
vende. O livro continua no separador criativo. Ganhou o capítulo «O Aprendiz de Ferreiro» (como
pedir, os graus, o caminho tarefa a tarefa sem revelar a escolha), com os números como factos
verificados pelo `GuideBookTruthTest` a partir de `apprenticeship/smith.json`, e o aviso sobre o teto
de qualidade passou a dizer o que o grau de ferreiro dá na bancada.

Um livro novo deixa de precisar de receita: precisa de um caminho que o entregue (`book` no JSON do
ofício) ou de outra forma de o obter, decidida com o livro.
