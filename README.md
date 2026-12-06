# Caderno

App Android de anotações manuscritas em Kotlin, Gradle e Jetpack Compose com Material 3. Requer Android 8 (API 26) ou superior.

1. Toque em **Nova nota**, escolha **Sulfite**, **Com linhas** ou **Pontilhado** e dê um título. O ícone de papel no editor permite trocar o tipo e ajustar o espaçamento com prévia, e a biblioteca mostra quantas páginas contêm traços.
2. Escreva com uma caneta que o Android identifica como stylus. Escolha **Lápis**, **Caneta** ou **Marca-texto**. Abra o controle pelo ícone de espessura para ver a ponta e uma amostra do traço. A pressão depende dos dados fornecidos pela caneta e pelo aparelho.
3. Deslize o dedo sobre a folha para virar a página, ou use **Anterior** e **Próxima**. Toque no ícone da borracha e esfregue a caneta sobre a parte que quer apagar. O atrito deixa a tinta mais clara até ela desaparecer.
4. Use **Cor** para escolher uma tinta por ferramenta. Toque no ícone de paleta para trocar as cores do app entre cinco paletas claras e cinco escuras. Em **Aparência**, você pode silenciar o som de virar página. O efeito usa o volume de mídia do Android.
5. Na aba **Texto**, digite, edite, copie ou limpe o texto da nota. As notas são salvas no aparelho.

A folha tem fundo fosco, linhas suaves e um traço grafite com curvas suavizadas com espessura ajustável pelo controle deslizante. A biblioteca usa cartões e contornos inspirados no painel do [COLMI R12 Android](https://github.com/fractalxg/colmi-r12-android/blob/main/app/src/main/java/io/github/fractalxg/colmir12/RingPanel.kt).

## Fontes para anotar

Use **Adicionar fonte** em **Nova nota** ou pelo ícone de folha com um sinal de mais no editor. Imagens entram como uma página, PDFs e arquivos de texto são paginados, e sites HTTPS entram como uma captura do trecho visível. Você pode importar mais fontes e escrever por cima delas. As páginas importadas ficam salvas no aparelho.

## Formas rápidas

Para regularizar uma linha, elipse, triângulo, retângulo ou seta, desenhe a forma em um gesto contínuo e mantenha a ponta parada no fim por um instante. A prévia é confirmada ao levantar a caneta.

## Som de página

Os efeitos são três gravações de folhas virando, sob [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). Cada amostra foi recortada para manter uma virada, com redução de graves e ajuste de volume. As gravações alternam sem repetir consecutivamente.

- [Page turned — Beussa](https://freesound.org/people/Beussa/sounds/749880/).
- [Page Turn — sokworks](https://freesound.org/people/sokworks/sounds/860360/).
- [page turn - paper book — music_is_wiggly_air](https://freesound.org/people/music_is_wiggly_air/sounds/783672/).

A distinção entre o ruído contínuo de atrito e os transientes da flexão do papel foi baseada no estudo [Real-Time Sound Synthesis for Paper Material Based on Geometric Analysis](https://diglib.eg.org/items/e8a58682-eac7-4d77-a2df-157dc4e1f5a4).


## Som da borracha

O efeito acompanha o movimento da caneta e pode ser desligado em **Aparência**. As gravações são CC0.

- [Pencil Eraser.wav — esperri](https://freesound.org/people/esperri/sounds/119143/).
- [E8_eraser.mp3 — Iamgiorgio](https://freesound.org/people/Iamgiorgio/sounds/371374/).

## Compilação

Abra esta pasta no Android Studio com suporte ao Android Gradle Plugin 9.5.2, Android SDK 37 e JDK 17 ou superior. Use o Gradle Wrapper incluído.

- Windows — `gradlew.bat :app:assembleDebug`
- macOS e Linux — `sh gradlew :app:assembleDebug`

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Publicação

Para lançar uma versão, crie uma tag anotada no commit desejado e publique a tag:

```sh
git tag -a v1.0.0 -m "Caderno v1.0.0"
git push origin v1.0.0
```

O GitHub Actions compila o APK de produção, assina com a chave permanente do Caderno e só publica quando o certificado confere. Os segredos `CADERNO_KEYSTORE_B64` e `CADERNO_STORE_PASSWORD` ficam no GitHub Actions.

A assinatura permanente começa na v1.8.1 e permite instalar as versões seguintes sobre a anterior, preservando as notas. Se o Android rejeitar a atualização de um APK antigo de depuração, preserve suas notas antes de remover a instalação antiga. Desinstalar o app apaga os dados locais.

O certificado de produção tem SHA-256 `4d660dd13242a6774aa81d12c87e90a3defce9f9eb9c02d733e2ac95309a2092`.
