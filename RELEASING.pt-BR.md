[English](RELEASING.md) · **Português (Brasil)**

# Como publicar versões do Plume

Cada versão é uma tag do Git (`v0.1.0`, `v0.2.0`, …) com um APK anexado.
A partir da v0.2.0, o workflow **Build APK** anexa o APK sozinho quando uma versão é publicada.

## Antes de publicar

1. Aumente `versionCode` (+1) e `versionName` em `app/build.gradle.kts`.
2. Envie o código e espere a compilação ficar verde em **Actions**.

## Publicar

1. **Releases › Draft a new release**.
2. **Choose a tag**: digite a nova tag (por exemplo, `v0.7.0`) e escolha **Create new tag on publish**.
3. **Target**: `main` (ou o commit exato, para uma versão mais antiga).
4. **Release title**: `Plume v0.7.0`.
5. Cole as notas e clique em **Publish release**.
6. Espere de 5 a 10 minutos: `plume-v0.7.0.apk` aparece em **Assets**.

## Notas de versão

### v0.9.1

**Corrigido**
- O modo Desfocar da ferramenta Esfumar agora produz um desfoque suave e macio. Antes, ele ficava quadriculado e quase não alterava a tinta opaca.
- O desfoque agora segue o controle Intensidade e a borda suave do pincel, e respeita seleções e a transparência travada.

### v0.9.0

**Novo**
- As camadas agora são combinadas na GPU (OpenGL ES 3.0). Telas grandes com muitas camadas continuam fluidas enquanto você desenha, move camadas ou muda a opacidade, o modo de mesclagem ou a visibilidade de uma camada. Só a área alterada é enviada à GPU e redesenhada.
- O visual é o mesmo de antes: os mesmos 17 modos de mesclagem, máscaras, grupos de recorte, opacidade de pasta, xadrez de transparência e sombra do papel.
- Configurações › Layout e resposta › Desenhar com o chip gráfico (GPU), ligado por padrão. Se a GPU não estiver disponível, ficar sem memória ou apresentar um erro, o app volta sozinho para a CPU, sem perder nada.

**Observações**
- Os traços do pincel ainda são desenhados pela CPU, só na área do traço; desenhá-los na GPU é o próximo passo.
- Por enquanto, obras em cor ampla (Display P3) são combinadas na CPU.

### v0.8.0

**Novo**
- Salvar como PSD: Tela e exportar › Salvar como PSD (camadas), ou Exportar como PSD (camadas) no menu de uma obra na galeria. Você escolhe onde salvar (Arquivos, Drive…). Cada camada mantém seus pixels, nome, visibilidade, opacidade, modo de mesclagem, recorte, trava e máscara; pastas continuam sendo pastas. Abre no Photoshop, Krita, GIMP, Procreate, Affinity e outros. Obras em cor ampla são convertidas para sRGB.

**Corrigido**
- Na tela de posicionar a assinatura, os botões Cancelar e Exportar ficavam embaixo da barra de navegação em aparelhos que usam os três botões, e não dava para tocar neles. Agora essa tela fica longe das barras, como o resto do app.

**Alterado**
- Todos os controles do app agora ficam longe da barra de status, da barra de navegação (embaixo ou na lateral) e do recorte da câmera: a barra superior, a barra lateral, a barra de ferramentas e os painéis do editor, as telas iniciais, a galeria, o jardim e as mensagens na parte de baixo. As artes e os fundos continuam indo de borda a borda.
- A janela de referência flutuante e sua bolha não podem mais ser arrastadas para baixo de uma barra do sistema, e voltam a aparecer depois que a tela gira.
- Em telas estreitas, os botões da área de assinatura e da tela de posicionar a assinatura passam para uma segunda linha em vez de serem empurrados para fora. A área de assinatura rola em telas baixas.

### v0.7.0

**Novo**
- Assinatura: assine direto no app em uma pequena área (pressão da caneta, cor da tinta, espessura; o fundo fica transparente) ou escolha um PNG dela (uma foto de papel também serve: o papel fica transparente). Ao salvar ou compartilhar uma imagem, você pode colocá-la em qualquer lugar da obra, arrastá-la, usar a pinça ou o controle para ajustar o tamanho, ou enviá-la para um canto.

**Alterado**
- As legendas das telas iniciais agora fazem parte do ambiente: uma placa de latão, uma etiqueta de papel, letras gravadas a fogo na caixa. Elas ficam no objeto que nomeiam e nunca sobre uma obra.
- Telas iniciais mais fotográficas: um grão fino sobre o ambiente e, no estúdio de vidro, o jardim levemente fora de foco. Os dois são desenhados uma única vez, então desenhar continua tão rápido quanto antes.
- Os menus estão organizados em cartões por assunto, como na tela Nova tela: Configurações, Tela e exportar, Ajudas e guias, ajustes do pincel e Compartilhar.
- A mesa do estúdio de vidro: uma base de corte com uma folha nova presa com fita nos cantos, um lápis de verdade e tubos de tinta.

### v0.6.0

**Novo**
- Duas telas iniciais, escolhidas em Configurações › Tela inicial. O ateliê clássico continua sendo o padrão, agora com uma parede de obras: as obras mais recentes presas em uma grade de arame, cada uma em sua própria proporção. O novo estúdio de vidro é visto do seu lugar na mesa de trabalho, com o jardim em volta: o papel na mesa começa uma nova tela, as tintas e os pincéis abrem a bancada de pincéis, o cavalete mostra e continua sua obra mais recente, e a caixa embaixo da mesa guarda a galeria.
- Legendas pequenas e discretas mostram o que pode ser tocado na tela inicial (dá para desligá-las em Configurações).
- Bancada de pincéis: um espaço próprio para testar pincéis em uma folha de papel, pegar cores dos potes de tinta ou da roda de cores, e criar, duplicar e ajustar pincéis.

**Alterado**
- Gradiente: arraste para posicionar, depois arraste as duas pontas para ajustar, mude as cores ou o modo, e escolha Aplicar ou Cancelar. Um toque ou um movimento mínimo não altera mais a tela.
- Nova tela: as opções estão agrupadas em cartões (tamanho, papel, foto, camadas e gravação, impressão e cor), com o nome e o tamanho sempre no topo.
- Ao aproximar a caneta, aparece o nome da ferramenta e, abaixo, em texto menor, o que ela faz.
- O triângulo e o quadrado de cor estão menores e deixam mais espaço no painel de cor.
- Ao redimensionar uma nova tela, o encaixe nas proporções comuns é mais firme e as mantém com exatidão.

### v0.5.1

**Corrigido**
- O app fechava ao criar uma nova tela ou abrir uma obra.

**Alterado**
- O jardim atrás da janela do ateliê é novo: Haru e Indi Maria sentam lado a lado sob o céu. Indi faz carinho na bochecha de Haru com a patinha, depois os dois se aproximam e se aconchegam enquanto vaga-lumes giram ao redor (de dia, pontinhos de luz).
- Indi Maria agora tem o peito, a barriga e as patas brancas, com pelo rajado nas costas, na cabeça e na cauda.

### v0.5.0

**Novo**
- Nomes ao aproximar: mantenha a S Pen (ou o mouse) sobre um botão ou ferramenta, sem tocar, para ver o nome e o que ele faz.
- Transformar tem três formas: Livre (mover, redimensionar, girar), Perspectiva (arraste cada canto separadamente) e Malha (dobre a imagem com uma grade de pontos).
- Texturas de papel para novas telas: grão fino, aquarela prensada a frio, tela de linho e kraft. Elas também podem ficar sobre o desenho, para que o grão apareça através da tinta.
- No ateliê, toque na janela para olhar o jardim.

**Alterado**
- O ateliê tem uma luz mais suave e natural (luz na parede, sol no piso, sombras suaves) e fica abaixo da barra de título, não mais atrás dela.
- Só os próprios objetos reagem ao toque: a parede abre a galeria, o cavalete começa uma tela, a janela abre o jardim. Os móveis, o piso e as cortinas não fazem nada.
- Nomes mais claros, como em outros apps de desenho: Máscara de recorte, Forma rápida, Esmaecer / Duas cores (gradiente), Borracha de traço inteiro, Encaixar na tela e outros. Muitos textos em português foram revisados.
- As camadas iniciais da tela Nova tela são uma lista clara ("Esboço, arte-final e cor").

**Corrigido**
- Gradiente: tocar na tela não trava nem fecha mais o app. O gradiente é desenhado só enquanto você arrasta, e só dentro da seleção.
- Se o app fechar sozinho logo depois de abrir, na próxima vez a tela inicial abre em uma forma mais simples, para que ele não continue fechando.
- Laço: a seleção segue exatamente o contorno desenhado, com uma prévia enquanto você desenha.
- As pétalas e os vaga-lumes agora ficam do lado de fora, atrás das molduras das janelas.
- Mover e desenhar estão mais fluidos: a tela atualiza uma vez por quadro, o salvamento automático espera você fazer uma pausa, a tela inicial para por completo enquanto você desenha, e a memória do desfazer se adapta ao aparelho.

### v0.4.1

**Corrigido**
- A v0.4.0 não compilava (quatro erros de compilação: a constante de cor ampla, uma função auxiliar de desenho e duas verificações de tamanho na tela Nova tela).

**Novo**
- Mesa de luz: coloque a referência sobre a tela, com a opacidade que quiser, e decalque. Ela nunca é salva na obra.
- Grade de cópia: a mesma grade com marcações (A1, B2…) na tela e na referência, para copiar um quadrado por vez.
- Arraste as camadas pela alça para reordená-las; solte sobre uma pasta para colocar a camada dentro dela.
- Máscaras de camada: esconda partes de uma camada sem apagá-las. Na máscara, o pincel oculta e a borracha traz de volta. Inverta, desligue, aplique ou exclua uma máscara; adicione uma a partir de uma seleção.
- Arquivos de projeto: salve uma obra inteira (camadas, máscaras, pastas, referência) como um arquivo .plume no Drive ou em Arquivos, e abra de novo depois.
- Escolha quais obras ficam expostas no ateliê (até três) no menu de cada obra na galeria.

### v0.4.0

**Novo**
- A tela inicial do ateliê agora é um estúdio de quintal ilustrado: boiserie marfim, parquet de carvalho, portas francesas para o jardim, luminárias de latão para quadros. Suas três obras mais recentes ficam na parede.
- Toque na parede para entrar na galeria, onde todas as obras ficam emolduradas e iluminadas. Toque no cavalete para começar uma tela.
- O modo claro é uma tarde de primavera e o modo escuro, uma noite quente de verão. Em Configurações › Estações do ateliê, a cena pode seguir a estação da sua região (pela data e pelo fuso horário, sem acesso à localização) ou ficar sempre em uma estação.
- Tela Nova tela: arraste os cantos para redimensionar (com encaixe em proporções comuns), digite o tamanho em px, mm, cm ou pol, de 72 a 600 DPI, ou escolha um tamanho pronto. Salve seus próprios tamanhos.
- Opções da tela: papel branco, transparente, colorido, kraft ou de aquarela; papel pautado, quadriculado ou pontilhado em uma camada travada separada; começar de uma foto (como camada, como referência ou ambos); camadas iniciais (Esboço, Arte-final, Cor ou uma quantidade à sua escolha); cor ampla Display P3; vídeo do processo ligado ou desligado em cada obra.
- Camadas: selecione várias camadas para excluir, ocultar, mostrar ou mover para uma pasta de uma vez (um único desfazer traz todas de volta).

**Alterado**
- Painel de camadas: mais espaço para a lista, miniaturas maiores, uma barra fina para modo de mesclagem, opacidade e ações rápidas, e "Mais" para todas as opções da camada. Mais largo em tablets.
- A tela Nova tela fica acima do teclado no modo paisagem.
- O botão que antes dizia "Stretch canvas" (esticar a tela) agora é "Criar tela".
- A opção de vídeo do processo em Configurações agora é o padrão para novas obras; cada obra tem sua própria opção.

### v0.3.0

**Novo**
- Tela inicial do ateliê: as obras ficam na parede de um estúdio como telas esticadas, com um visual de dia e outro de noite.
- Nova tela em um cavalete: a prévia assume as proporções escolhidas; os tamanhos prontos incluem A4.
- Imagem de referência: janela flutuante (mover, redimensionar, minimizar) ou tela dividida; pinça para zoom; pegue cores dela.
- Borracha de traço, que remove traços inteiros, ao lado da borracha de pixels (padrão).
- Ações do botão da S Pen: clicar para alternar a borracha (padrão), segurar para apagar, segurar para pegar cor, clicar para desfazer.
- Ferramenta de esfumar e desfocar; ajustes de imagem (matiz, saturação, brilho, contraste, desfoque).
- Segurar para criar uma forma (linha, círculo, elipse) e segurar para pegar uma cor; os dois ligados por padrão e fáceis de desligar.
- Grade e guias de perspectiva com um ou dois pontos, com régua de perspectiva.
- Ferramenta de texto, pastas de camadas, paletas salvas (também a partir da referência), curva de pressão.
- Tela: espelhar, girar, redimensionar, tamanho da tela, recortar pela seleção.
- Gravação do processo e exportação em MP4; exportação e compartilhamento em JPG.
- Salvamento automático a cada 2 minutos; digite o tamanho e a opacidade exatos; dicas de gestos no primeiro uso.

**Alterado**
- O anel de matiz com triângulo é o seletor de cor padrão; a opção de ignorar a palma da mão vem ligada; "Só S Pen" vem ligado em aparelhos com caneta.
- Corrigidos textos e ícones difíceis de ler no modo escuro.

### v0.2.0

**Novo**
- Estúdio de pincéis: crie, duplique, edite, renomeie, exclua e restaure pincéis, com prévia ao vivo e área de teste.
- Seletor de cor: anel de matiz com triângulo, que pode ser trocado pelo seletor quadrado.
- Idiomas: English, Português (Brasil), Español, Français, Deutsch, Italiano, 日本語, 简体中文.
- Modo Só S Pen e opção de ignorar a palma da mão.
- Mensagens de status depois de cada ação; opções de camada mais claras.
- Tocar fora de um painel o fecha.

**Alterado**
- Interface flutuante mais limpa; desfazer e refazer foram para a barra lateral.
- Prévia do tamanho do pincel na tela enquanto o controle de tamanho se move.

### v0.1.0

Primeira versão.
- Pincéis com pressão da caneta, estabilizador, réguas e simetria.
- Camadas com modos de mesclagem, recorte, travas e trava de transparência.
- Seletor de cor, conta-gotas, balde de tinta e gradiente.
- Laço, varinha mágica e transformação.
- Galeria com salvamento automático, exportação em PNG e importação de imagens.
