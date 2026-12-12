[English](README.md) · **Português (Brasil)**

# Plume — app de desenho para Android (v0.9.1)

O Plume é um app de desenho nativo para Android, escrito em Kotlin com Jetpack Compose. "Plume" é um nome provisório; para trocar, edite `settings.gradle.kts`, `app/build.gradle.kts` (`applicationId`) e `res/values/strings.xml`.

Requisitos: Android 10 (API 29) ou mais recente. Feito para tablets com caneta; também funciona em celulares.

## Baixar

Baixe o `plume-vX.Y.Z.apk` mais recente em [Releases](https://github.com/Battestin/Plume/releases/latest), na parte **Assets**, e abra o arquivo no tablet ou celular (permita a instalação de fontes desconhecidas quando o Android pedir). As versões novas são instaladas por cima da antiga e mantêm suas obras.

## Compilar e instalar

1. Instale o [Android Studio](https://developer.android.com/studio) (Ladybug 2024.2 ou mais recente).
2. Vá em **File › Open** e escolha esta pasta. Espere o Gradle sincronizar; ele baixa o Android SDK 35, o Gradle 8.11.1 e as bibliotecas.
3. No tablet, ative **Opções do desenvolvedor › Depuração USB**, conecte o cabo e clique em **Run**.
   Ou use **Build › Build App Bundle(s) / APK(s) › Build APK(s)** e copie `app/build/outputs/apk/debug/app-debug.apk` para o aparelho.

### Compilar no GitHub (sem Android Studio)

Envie esta pasta para um repositório no GitHub. O workflow em `.github/workflows/build.yml` gera o APK a cada push. Abra a aba **Actions** do repositório, escolha a execução mais recente e baixe **plume-debug-apk** em Artifacts. Descompacte e instale o `app-debug.apk` no tablet (permita a instalação de fontes desconhecidas quando o Android pedir). Também dá para iniciar uma compilação manualmente com **Run workflow**.

## Recursos

| Área | Recursos |
| --- | --- |
| Estúdio de pincéis | Crie, duplique, edite, renomeie, exclua e restaure pincéis; prévia do traço ao vivo e área de teste sensível à pressão; os pincéis ficam salvos para todas as obras |
| Pincéis | 14 pincéis originais (lápis, tintas, pintura, aerógrafo, texturas, pixel); pressão da caneta no tamanho e na opacidade; tamanho de 1 a 500 px; opacidade, fluxo, dureza, espaçamento e dispersão; estabilizador de 0 a 10; opção de bordas suaves; busca e categorias |
| Borracha | Usa qualquer ponta de pincel; a ponta de borracha da caneta apaga automaticamente |
| Camadas | Adicionar, duplicar, excluir, mesclar com a de baixo, limpar, renomear e reordenar; 17 modos de mesclagem; opacidade; mostrar/ocultar; travar; travar transparência; recorte na camada de baixo; pastas; arrastar para reordenar; máscaras (o pincel oculta, a borracha traz de volta); seleção de várias camadas para excluir, ocultar, mostrar ou mover de uma vez |
| Cor | Seletor quadrado ou anel de matiz com triângulo (troque no painel Cor ou em Configurações), quadrado de saturação e brilho, controles de matiz, saturação e brilho, código hex, cor primária e secundária com troca rápida, cores recentes, paleta, conta-gotas |
| Balde de tinta | Preenchimento com tolerância, na camada atual ou usando todas as camadas, cobrindo as bordas; preencher ou apagar uma seleção |
| Assinatura | Sua assinatura, desenhada no app em uma área transparente ou escolhida como PNG (em uma foto de papel, o fundo fica transparente), posicionada livremente nas imagens salvas e compartilhadas |
| Gradiente | Linear, do tipo Esmaecer (da cor até transparente) ou Duas cores, criado ao arrastar; respeita a seleção |
| Seleção | Laço (contorno exato com prévia ao vivo), varinha mágica (tolerância, usar todas as camadas), nova/adicionar/subtrair, selecionar tudo, inverter, desmarcar |
| Transformar | Livre (mover, redimensionar, girar), Perspectiva (arraste cada canto) e Malha (dobre com uma grade de 5×5 pontos); espelhar na horizontal/vertical, girar 90°, aplicar ou cancelar; funciona na seleção ou na camada inteira |
| Ajudas | Simetria (esquerda-direita, cima-baixo, quatro lados, radial de 2 a 16); régua de linha reta com encaixe a cada 15°; régua de linhas paralelas |
| Tela | Zoom com pinça, mover e girar (encaixa no nível perto de 0°); toque com dois dedos para desfazer e com três para refazer; ignora a palma da mão enquanto a caneta desenha; modo "Só S Pen"; espelhar visualização; encaixar na tela; cursor do pincel ao aproximar a caneta; nomes de botões e ferramentas ao aproximar a caneta ou passar o mouse |
| Ateliê | Duas telas iniciais ilustradas, escolhidas em Configurações (tarde de primavera de dia, noite de verão no modo escuro, ou a estação da sua região). Ateliê clássico (padrão): toque na parede de obras para abrir a galeria, no cavalete para uma nova tela, na janela para ver o jardim. Estúdio de vidro, visto da cadeira da mesa de trabalho: o papel começa uma nova tela, as tintas abrem a bancada de pincéis, o cavalete continua a obra mais recente, a caixa embaixo da mesa abre a galeria. Só os próprios objetos reagem ao toque; pequenas legendas dizem o que cada um faz |
| Bancada de pincéis | Um espaço próprio para testar, criar e ajustar pincéis e cores em uma folha de papel |
| Nova tela | Arraste os cantos para redimensionar; tamanho em px, mm, cm ou pol, de 72 a 600 DPI; tamanhos prontos e salvos; papel branco, creme, transparente, colorido ou kraft; texturas de papel (grão fino, aquarela prensada a frio, tela de linho, kraft), que também podem ficar sobre o desenho; papel pautado, quadriculado ou pontilhado; começar de uma foto; camadas iniciais; cor ampla Display P3; vídeo do processo por obra |
| Copiar de uma referência | Janela de referência (flutuante ou em tela dividida), mesa de luz para decalcar a referência sobre a tela, grade de cópia com as mesmas marcações na tela e na referência |
| Arquivos | Salvamento automático ao sair ou trocar de app e a cada 2 minutos; exportar PNG/JPG para Imagens/Plume; salvar como PSD em camadas (camadas, pastas, máscaras, modos de mesclagem, recorte, travas) para Photoshop, Krita, GIMP, Procreate e outros; compartilhar; importar uma imagem como camada; salvar e abrir projetos inteiros em arquivos .plume |
| Configurações | Idioma (padrão do sistema, English, Português (Brasil), Español, Français, Deutsch, Italiano, 日本語, 简体中文), Só S Pen, ignorar a palma da mão, estilo do seletor de cor, layout para canhotos, vibração ao tocar |
| Resposta do app | Cada ação mostra uma mensagem curta (por exemplo, "Recortada na camada de baixo"), os botões de ligar e desligar são animados e mostram seu estado, tocar fora de um painel o fecha, e o tamanho do pincel aparece na tela enquanto você move o controle |
| Desempenho | Camadas combinadas na GPU (OpenGL ES 3.0) com todos os modos de mesclagem, máscaras e grupos de recorte; só a área alterada é enviada e redesenhada; volta sozinho para a CPU se a GPU não estiver disponível ou ficar sem memória, e pode ser desligado em Configurações |
| Histórico | Desfazer/refazer para traços, preenchimentos, transformações, seleções e mudanças de camada (memória ajustada ao aparelho, 100 passos) |

## Princípios de design

- **Nada prende o usuário.** Todo painel tem um botão Fechar visível. Voltar fecha o painel de cima, depois cancela uma transformação, depois sai do modo foco e, por fim, volta à galeria. O modo foco sempre mostra o botão "Sair do foco".
- **O app respeita o Android.** Não força a orientação, o tema segue o modo claro/escuro do sistema e nenhuma configuração do sistema é alterada.
- **Acessível.** Áreas de toque de pelo menos 48 dp; botões de ícone com descrição para o TalkBack; os controles verticais aceitam ajustes pelo TalkBack; todo gesto tem um botão equivalente (desfazer/refazer, encaixar na tela).

## Mapa do código

```
app/src/main/java/app/plume/draw/
  MainActivity.kt          troca galeria <-> editor, salvamento automático ao sair
  AppViewModel.kt          criar/abrir/salvar/exportar/importar projetos
  engine/
    Document.kt Layer.kt   modelo da tela e das camadas, modos de mesclagem
    Compositor.kt          combina as camadas (só a área alterada, grupos de recorte)
    Brush.kt               pincéis originais e geração das pontas
    StrokeRenderer.kt      marcas do pincel, pressão, estabilizador, réguas, simetria
    FloodFill.kt           busca de região do balde de tinta e da varinha mágica
    Selection.kt           máscaras de seleção e modos de combinação
    Transform.kt           pixels flutuantes da ferramenta Transformar (livre, perspectiva, malha)
    PaperTextures.kt       texturas de papel que se repetem, geradas por código
    MemoryBudget.kt        memória do desfazer ajustada ao aparelho
    History.kt             registros de desfazer/refazer
    ProjectIO.kt           arquivos de projeto, exportação PNG, importação de imagens
    PsdWriter.kt           exportação em camadas para Photoshop (.psd)
    CanvasSpec.kt          opções de nova tela, papel, camadas iniciais, tamanhos salvos
  ui/editor/               tela de desenho, controlador, barra de ferramentas, painéis
  ui/editor/gpu/           composição na GPU: renderizador GL, controle de mudanças, superfície da tela
  ui/atelier/              as duas telas iniciais ilustradas (ateliê clássico, estúdio de vidro), o jardim, paletas e estações
  ui/bench/                a bancada de pincéis
  ui/hints/                nomes mostrados ao aproximar a caneta ou passar o mouse
  ui/gallery/              tela inicial do ateliê, parede da galeria, tela Nova tela
  ui/theme/                cores (claro e escuro)
  ui/SafeArea.kt           mantém os controles longe da barra de status, da barra de navegação e do recorte da câmera
```

O código, os comentários e as mensagens de commit são em inglês.

## Limites conhecidos e próximos passos

- As camadas são combinadas na GPU (OpenGL ES 3.0); os traços do pincel ainda são desenhados pela CPU, só na pequena área do traço. Próximo passo: levar também os traços para a GPU. Obras em cor ampla (Display P3) ainda são combinadas na CPU.
- Ainda não existem: importação de pincéis personalizados, animação e backup em uma pasta à sua escolha (Drive, OneDrive…) sem acesso à internet.

## Mais documentação

- [Segurança e privacidade](SECURITY.pt-BR.md)
- [Como publicar versões e notas de versão](RELEASING.pt-BR.md)

## Licença

Copyright (C) 2026 Bruno Battestin

O Plume é software livre: você pode redistribuí-lo e/ou modificá-lo sob os termos da Licença Pública Geral GNU (GNU General Public License), publicada pela Free Software Foundation, na versão 3 da licença ou (a seu critério) em qualquer versão posterior.

O Plume é distribuído na esperança de que seja útil, mas SEM NENHUMA GARANTIA; sem sequer a garantia implícita de COMERCIALIZAÇÃO ou de ADEQUAÇÃO A UM PROPÓSITO ESPECÍFICO. Veja o texto completo no arquivo [LICENSE](LICENSE).

Este resumo é uma tradução para facilitar a leitura. O texto que vale legalmente é o original em inglês, no arquivo `LICENSE`.
