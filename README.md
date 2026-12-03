# Caderno

App Android de anotações manuscritas em Kotlin, Gradle e Jetpack Compose com Material 3. Requer Android 8 (API 26) ou superior.

1. Toque em **Nova nota**, dê um título e escreva na folha.
2. Escreva com uma caneta que o Android identifica como stylus. Escolha **Lápis**, **Caneta** ou **Marca-texto**. Abra o controle pelo ícone de espessura para ver a ponta e uma amostra do traço. A pressão depende dos dados fornecidos pela caneta e pelo aparelho.
3. Deslize o dedo sobre a folha para virar a página, ou use **Anterior** e **Próxima**. Toque no ícone da borracha e passe a caneta sobre a parte que quer apagar.
4. Toque em **Converter em texto**. A primeira conversão baixa o modelo de português do Brasil do ML Kit. Depois do download, a conversão roda no aparelho e pode ser usada offline.
5. Na aba **Texto**, revise, edite, copie ou limpe a transcrição com o ícone da borracha. A escrita fica na aba **Escrita**. As notas são salvas no próprio aparelho.

A folha tem fundo fosco, linhas suaves e um traço grafite com curvas suavizadas com espessura ajustável pelo controle deslizante. A biblioteca usa cartões e contornos inspirados no painel do [COLMI R12 Android](https://github.com/fractalxg/colmi-r12-android/blob/main/app/src/main/java/io/github/fractalxg/colmir12/RingPanel.kt).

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

O GitHub Actions compila o APK, valida sua assinatura e anexa o arquivo à release dessa tag. O APK usa a assinatura de depuração do runner. Para trocar uma instalação assinada com outra chave, exporte ou preserve suas anotações por conta própria antes de desinstalar: as notas ficam no armazenamento local do app.
