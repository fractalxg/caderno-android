# Caderno

Aplicativo Android de anotações manuscritas com caneta digital. As notas ficam no aparelho. Requer Android 8.0 (API 26) ou superior.

[Baixar o APK assinado no GitHub Releases](https://github.com/fractalxg/caderno-android/releases/latest)

## Uso

- **Nova nota** — escolha sulfite, papel com linhas ou pontilhado. O ícone de papel no editor muda o tipo e o espaçamento da página aberta, com prévia.
- **Escrita** — escolha lápis, caneta ou marca-texto. A espessura e a cor podem ser ajustadas por ferramenta, e o marca-texto tem controle de intensidade. A variação com pressão depende do aparelho e da caneta. A borracha clareia a tinta conforme a ponta passa na área.
- **Páginas** — deslize o dedo sobre a folha ou use **Anterior** e **Próxima**. Toque na contagem para ir direto a uma folha. Em retrato, o editor mostra uma página. Em paisagem, abre duas folhas lado a lado e vira o par. A dobra acompanha o dedo e pode ser desligada em **Configurações**. Pelo editor, é possível selecionar uma ou várias folhas para excluir.
- **Grifos** — use **Pesquisar trecho grifado** para ver recortes agrupados por data. Linhas próximas podem formar um único recorte. Ao tocar em um trecho, o app abre a página e realça a região.
- **Biblioteca** — fixe notas com o marcador ao lado do título. O menu de três pontos permite editar o título, fazer uma cópia, exportar ou mover a nota para a lixeira. O ícone da lixeira aparece quando há notas a restaurar ou excluir permanentemente.
- **Exportação** — o PDF reúne todas as páginas. PNG e JPG geram uma imagem por página, reunidas em ZIP quando a nota tem várias folhas. A exportação inclui a escrita, as fontes importadas e as guias do papel.
- **Configurações** — a engrenagem abre o seletor de paletas com 10 temas claros e 10 escuros. Também permite ajustar os sons de página e borracha.

O painel do COLMI R12 Android serviu de referência visual para a biblioteca. [Interface do COLMI R12 Android](https://github.com/fractalxg/colmi-r12-android)

## Fontes para anotar

Use **Adicionar fonte** ao criar uma nota ou pelo ícone de folha com um sinal de mais no editor.

| Fonte | Como funciona |
|---|---|
| Imagem | Escolha um arquivo de imagem no seletor do Android. |
| Tirar uma foto | Use a câmera traseira e revise a foto antes de adicioná-la. |
| Escanear documento | O scanner do Google detecta o papel e corrige a perspectiva. Ao voltar ao Caderno, revise as páginas, adicione outra captura ou toque em **Avançar** para importar. O primeiro uso pode baixar o módulo via Google Play Services. |
| Arquivo PDF ou texto | Importe arquivos de texto paginados ou selecione páginas e intervalos de um PDF, como `1, 3–5, 8`. O PDF inteiro pode ser importado se tiver até 60 páginas e 80 MB. |
| Página web | Abra um site HTTPS, role ou dê zoom para enquadrar e insira o trecho visível. O histórico local sugere endereços já visitados. |

Cada fonte entra como uma ou mais páginas e recebe um título na barra de ferramentas. Você pode escrever e grifar sobre a página importada.

## Formas rápidas

Para regularizar uma linha, elipse, triângulo, retângulo ou seta, desenhe a forma em um gesto contínuo e mantenha a ponta parada no fim por um instante. A prévia é confirmada ao levantar a caneta.

## Som de página

Os efeitos são três gravações de folhas virando, sob [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). Cada amostra foi recortada para manter uma virada, com redução de graves e ajuste de volume. As gravações alternam sem repetir consecutivamente.

- [Page turned — Beussa](https://freesound.org/people/Beussa/sounds/749880/).
- [Page Turn — sokworks](https://freesound.org/people/sokworks/sounds/860360/).
- [page turn - paper book — music_is_wiggly_air](https://freesound.org/people/music_is_wiggly_air/sounds/783672/).

A virada de duas folhas em paisagem usa um recorte de [Quick Page Flipping — lexjharold](https://freesound.org/people/lexjharold/sounds/732601/), sob CC0 1.0.

A distinção entre o ruído contínuo de atrito e os transientes da flexão do papel foi baseada no estudo [Real-Time Sound Synthesis for Paper Material Based on Geometric Analysis](https://diglib.eg.org/items/e8a58682-eac7-4d77-a2df-157dc4e1f5a4).

## Som da borracha

O efeito acompanha o movimento da caneta e pode ser desligado em **Configurações**. As gravações são CC0.

- [Pencil Eraser.wav — esperri](https://freesound.org/people/esperri/sounds/119143/).
- [E8_eraser.mp3 — Iamgiorgio](https://freesound.org/people/Iamgiorgio/sounds/371374/).

## Tecnologias

| Tecnologia | Uso no Caderno |
|---|---|
| Kotlin e corrotinas | Lógica das notas, persistência e operações de importação, exportação e download fora da thread principal. |
| Jetpack Compose e Material 3 | Interface, temas, controles de escrita e navegação entre folhas. |
| Android MotionEvent, Canvas, Path e Bitmap | Captura da caneta, leitura da pressão quando disponível e renderização dos traços, do papel e das imagens. |
| CameraX | Prévia e captura pela câmera traseira em **Tirar uma foto**. |
| Google ML Kit Document Scanner | Digitalização, correção de perspectiva e retorno das páginas digitalizadas em JPEG. |
| Android WebView e PixelCopy | Visualização de páginas HTTPS e captura do trecho renderizado. |
| Storage Access Framework, PdfRenderer e PdfDocument | Seleção de arquivos e destinos, leitura de páginas de PDF e geração de PDF. |
| SharedPreferences, JSON e arquivos privados | Notas, preferências e imagens de fontes salvas no aparelho. |
| MediaPlayer e SoundPool | Reprodução dos efeitos de página e atrito da borracha. |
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

Em **Configurações → Som ambiente**, ative o som e selecione **Mar**, **Chuva** ou **Ventania**. A seleção é indicada pelo contorno e pelo marcador do cartão. O app guarda a escolha, independentemente da paleta, e pausa a reprodução quando sai do primeiro plano.

- **Mar** — [Oceanwavescrushing](https://commons.wikimedia.org/wiki/File:Oceanwavescrushing.ogg), gravação de campo de Luftrum no fiorde de Kalundborg, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Áudio original, reproduzido em loop com volume reduzido.
- **Chuva** — [Garden rainfall](https://commons.wikimedia.org/wiki/File:Garden_rainfall.ogg), gravação de chuva em um jardim por Lionel Allorge, na edição publicada por Sampayu. [Licença Arte Livre](https://artlibre.org/licence/lal/en/)
- **Ventania** — [Strong Wind Through Spruce With Birds](https://freesound.org/people/Sotiris_Laskaris/sounds/679753/), gravação de rajadas em uma floresta de abetos por Sotiris Laskaris. [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)