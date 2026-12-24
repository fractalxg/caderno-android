# Caderno

Aplicativo Android de anotações manuscritas com caneta digital. As notas ficam no aparelho. Requer Android 8.0 (API 26) ou superior.

[Baixar o APK assinado no GitHub Releases](https://github.com/fractalxg/caderno-android/releases/latest)

## Uso

- **Nova nota.** Escolha papel sulfite, com linhas, pontilhado ou quadriculado. O tipo de papel e o espaçamento podem variar por folha. Na criação, escolha a cor da capa dura e veja o acabamento no modelo 3D.
- **Escrita.** Use a caneta digital para escrever com lápis, caneta ou marca-texto. Ajuste cor e espessura, além da intensidade do marca-texto. A pressão depende do aparelho e da caneta. A borracha clareia a tinta conforme a ponta passa sobre ela. O editor oferece a opção **Desfazer**.
- **Navegação.** Deslize o dedo horizontalmente de qualquer ponto da folha para virar a página. Deslize na vertical para rolar a tela. Use **Anterior** e **Próxima**, mantenha um botão pressionado para folhear ou toque no número da página para ir a outra folha. Em retrato aparece uma folha por vez. Em paisagem, o caderno abre duas folhas lado a lado. A animação da dobra pode ser desligada nas configurações.
- **Grifos.** Quando há trechos disponíveis, o editor mostra **Pesquisar trecho grifado**. O índice agrupa os recortes por data. Ao escolher um trecho, o app abre a folha e ilumina a tinta do marca-texto.
- **Biblioteca e lixeira.** Fixe notas no topo ou use o menu de três pontos para renomear, duplicar, exportar e excluir. Toque na miniatura da capa para abrir a prévia 3D e o carrossel. Na lixeira, consulte a data e o horário da exclusão, restaure notas ou folhas individuais, ou esvazie a lixeira.
- **Exportação.** PDF reúne todas as folhas. PNG e JPG geram uma imagem por folha e usam ZIP para notas com várias páginas. A exportação inclui a escrita, os trechos importados e as guias do papel.
- **Configurações.** O tema escuro usa verde-menta e azul. As capas e as cores de escrita continuam personalizáveis. Controle separadamente a animação de virada, o som da folha, o som da borracha e o som ambiente.

A biblioteca segue a identidade visual do [Fractal Music](https://github.com/fractalxg/fractal-music-android).

## Fontes para anotar

Use **Adicionar fonte** ao criar uma nota ou pelo ícone de folha com um sinal de mais no editor.

| Fonte | Como funciona |
|---|---|
| Imagem | Escolha um arquivo de imagem no seletor do Android. |
| Tirar uma foto | Use a câmera traseira e revise a foto antes de adicioná-la. |
| Escanear documento | O scanner do Google detecta o papel e corrige a perspectiva. Ao voltar ao Caderno, revise as páginas, adicione outra captura ou toque em **Avançar** para importar. O primeiro uso pode baixar o módulo via Google Play Services. |
| Arquivo PDF ou texto | Importe arquivos de texto paginados ou selecione páginas e intervalos de um PDF, como `1, 3–5, 8`. O PDF inteiro pode ser importado se tiver até 60 páginas e 80 MB. |
| Página web | Abra um site HTTPS, role ou dê zoom e toque em **Capturar** para cada trecho. Toque em **Confirmar** para posicioná-los juntos. O histórico local sugere endereços já visitados. |

Ao importar, insira o conteúdo em novas folhas ou posicione até 12 trechos na mesma folha. Em **Organizar trechos**, toque para selecionar, arraste para mover, puxe os cantos para redimensionar dentro das margens e use a alça redonda para girar. O editor mostra o ângulo e oferece encaixe a cada 90°. Os controles do trecho permitem alterar a ordem das camadas ou excluir apenas o item selecionado. Escreva e grife sobre os trechos normalmente.

## Formas rápidas

Para regularizar uma linha, elipse, triângulo, retângulo ou seta, desenhe a forma em um gesto contínuo e mantenha a ponta parada no fim por um instante. A prévia é confirmada ao levantar a caneta.

## Som de página

A virada manual e os botões **Anterior** e **Próxima** usam a mesma gravação. Ao deslizar, o áudio começa no início e mantém a velocidade dos botões. A reprodução pausa quando o gesto para e é limitada ao progresso da virada. [Quick Page Flipping — lexjharold, CC0 1.0](https://freesound.org/people/lexjharold/sounds/732601/)

## Som da borracha

O efeito acompanha o movimento da caneta e pode ser desligado em **Configurações**. As gravações são CC0.

- [Pencil Eraser.wav — esperri](https://freesound.org/people/esperri/sounds/119143/).
- [E8_eraser.mp3 — Iamgiorgio](https://freesound.org/people/Iamgiorgio/sounds/371374/).

## Tecnologias

| Tecnologia | Uso no Caderno |
|---|---|
| Kotlin e Kotlin Coroutines | Lógica das notas, persistência e operações de importação, exportação e download fora da thread principal. |
| Jetpack Compose e Material 3 | Interface, tema, controles de escrita e navegação entre folhas. |
| Android MotionEvent, Canvas, Path e Bitmap | Roteamento dos eventos da caneta, leitura da pressão quando disponível e renderização da tinta, do papel, dos trechos e da prévia 3D. |
| CameraX | Prévia e captura pela câmera traseira em **Tirar uma foto**. |
| Google ML Kit Document Scanner | Digitalização, correção de perspectiva e retorno das páginas digitalizadas em JPEG. |
| Android WebView e PixelCopy | Visualização de páginas HTTPS e captura do trecho renderizado. |
| Storage Access Framework, PdfRenderer e PdfDocument | Seleção de arquivos e destinos, leitura de páginas de PDF e geração de PDF. |
| SharedPreferences, JSON e arquivos privados | Notas, preferências e imagens de fontes salvas no aparelho. |
| Android MediaPlayer, SoundPool e AudioManager | Reprodução da virada, do atrito da borracha e do som ambiente, com controle de foco de áudio. |
| AndroidX Lifecycle e ViewModel | Preservação do player de som ambiente durante mudanças de orientação. |
| HTTPS, API do GitHub Releases e AndroidX FileProvider | Consulta à nova versão, download do APK e entrega ao instalador do Android. |
| Gradle Wrapper, Kotlin DSL e Android Gradle Plugin | Configuração e compilação do projeto. |
| JUnit, Git e GitHub Actions | Testes automatizados, controle de versões e publicação do APK assinado. |
| zipalign e apksigner | Alinhamento, assinatura e verificação do APK de produção. |

## Atualização pelo app

O Caderno consulta o último release estável do repositório público ao iniciar. Quando encontra uma versão mais recente, oferece o download no rodapé da tela inicial e pode exibir uma notificação. Também é possível verificar em **Configurações → Atualizações**.

Ao atualizar, o app baixa o APK, confere o tamanho publicado, o pacote, a versão e o certificado de assinatura e abre o instalador do Android. O Android pode solicitar autorização na primeira instalação pelo Caderno e pede confirmação para concluir. As versões assinadas com a chave permanente podem ser instaladas sobre a versão anterior e preservam as notas locais.

## Compilação

Use o Gradle Wrapper incluído, JDK 17, Android Gradle Plugin 9.5.2 e Android SDK 37. O projeto usa `minSdk 26` e `targetSdk 35`.

- Windows — `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
- macOS e Linux — `./gradlew :app:assembleDebug :app:testDebugUnitTest`

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Publicação

Crie uma tag anotada no commit desejado e envie a tag ao repositório.

```sh
git tag -a v1.0.0 -m "Caderno v1.0.0"
git push origin v1.0.0
```

O GitHub Actions compila, alinha e assina o APK de produção. A publicação só prossegue quando a impressão digital do certificado confere. Os segredos `CADERNO_KEYSTORE_B64` e `CADERNO_STORE_PASSWORD` ficam no GitHub Actions. [Workflow de publicação](.github/workflows/android.yml)

A assinatura permanente começou na v1.8.1. Caso o Android rejeite a atualização de uma instalação antiga assinada com chave de depuração, preserve as notas antes de remover a instalação. Desinstalar o app apaga os dados locais.

O certificado de produção tem SHA-256 `4d660dd13242a6774aa81d12c87e90a3defce9f9eb9c02d733e2ac95309a2092`.

### Sons ambientes

Em **Configurações → Som ambiente**, ative o som e selecione **Mar**, **Chuva** ou **Ventania**. A seleção é indicada pelo contorno e pelo marcador do cartão. O app guarda a escolha, preserva a posição da faixa ao girar o aparelho e pausa a reprodução quando sai do primeiro plano.

- **Mar** — [Oceanwavescrushing](https://commons.wikimedia.org/wiki/File:Oceanwavescrushing.ogg), gravação de campo de Luftrum no fiorde de Kalundborg, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Áudio original, reproduzido em loop com volume reduzido.
- **Chuva** — [Rain and Thunder](https://freesound.org/people/pmstrain/sounds/348805/), gravação de chuva com trovões distantes feita por pmstrain em Onalaska, Wisconsin. [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)
- **Ventania** — [Strong Wind Through Spruce With Birds](https://freesound.org/people/Sotiris_Laskaris/sounds/679753/), gravação de rajadas em uma floresta de abetos por Sotiris Laskaris. [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)
