[English](SECURITY.md) · **Português (Brasil)**

# Segurança e privacidade

O Plume é feito para que a obra fique com o artista.

## O que o app pode e não pode fazer

- **Sem internet.** O app não tem permissão de rede; o manifesto a remove mesmo que uma biblioteca tente adicioná-la.
- **Nenhuma permissão.** As imagens entram pelo seletor de fotos do sistema (só a imagem escolhida), e as exportações vão para Imagens/Plume e Filmes/Plume pelo MediaStore.
- **Arquivos de projeto (.plume) são tratados como não confiáveis.** Só são lidos nomes de arquivo conhecidos, sem pastas (assim nada é gravado fora do novo projeto); o número real de bytes é limitado contra bombas zip; o manifesto é verificado antes de o projeto aparecer; e cada imagem de camada é verificada de novo ao abrir. Salvar e abrir usam o seletor de arquivos do sistema, sem permissão de armazenamento.
- **Sem localização.** "Seguir minha região", em Estações do ateliê, lê apenas a data e o fuso horário do aparelho.
- **Sem rastreamento.** Nada de análise de uso, anúncios, relatórios de falhas ou contas.
- **Sem metadados escondidos.** Das imagens importadas ficam só os pixels, então os dados de localização e da câmera (EXIF) são descartados. Arquivos exportados e compartilhados não levam metadados.
- **Armazenamento privado.** As obras ficam na pasta privada do app, que o Android criptografa com o aparelho (criptografia baseada em arquivos) e que outros apps não conseguem ler.
- **Compartilhamento temporário e somente leitura.** Os arquivos compartilhados são gravados em uma pasta de cache privada, entregues por um FileProvider com permissão de leitura única e removidos na próxima vez que o app abrir.
- **Capturas de tela (opcional).** Configurações › Privacidade pode bloquear capturas, gravação de tela e a prévia nos apps recentes.

## Proteções adicionais

- Só a tela de abertura do app é exportada; o provedor de compartilhamento e o serviço de idioma não são.
- `taskAffinity=""` na activity, contra ataques de sequestro de tarefas (task hijacking).
- O tráfego sem criptografia (cleartext) está desativado.
- Os arquivos são verificados antes de carregar: tamanho da tela, número de camadas e nomes dos arquivos de camada, tipo e dimensões das imagens. Assim, arquivos danificados ou maliciosos não conseguem derrubar o app nem esgotar a memória.
- Backups: o backup na nuvem (criptografado de ponta a ponta, só quando o aparelho tem bloqueio de tela) guarda configurações, pincéis, paletas e tamanhos de tela salvos; a transferência de um aparelho para outro também leva as obras. Caches e quadros do vídeo do processo nunca entram no backup.
- As versões de release são reduzidas e ofuscadas, não são depuráveis e descartam todas as chamadas de log.

## Processo de compilação

- O GitHub Actions roda com permissão somente leitura; só a tarefa de release pode gravar, e apenas para anexar o APK.
- O Gradle wrapper é verificado em toda compilação.
- O Dependabot propõe atualizações das bibliotecas e das Actions toda semana.

## Antes de publicar no Google Play

Configure uma versão de release assinada (com uma chave de assinatura privada guardada no GitHub Secrets) em vez do APK de depuração.

## Relatar um problema

Abra um aviso de segurança privado na aba **Security** do repositório.
