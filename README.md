# DashX360 - Android APK Port (Xbox 360 Blades Dashboard)

Port autêntico do projeto [DashX360 (ZivvoZ/dashx360)](https://github.com/ZivvoZ/dashx360) para **Android (APK)**, trazendo de volta a experiência clássica da dashboard **Xbox 360 Blades** como um launcher completo para celulares, tablets, Android TV e consoles portáteis (Retroid Pocket, Ayn Odin, Logitech G Cloud, Anbernic).

---

## 🎮 Funcionalidades Principais

* **Interface 100% Autêntica das Blades (2005 - 2008):**
  * Abas chanfradas e curvadas com cores originais:
    * 🟡 **Marketplace** (Amarelo / Laranja queimado)
    * 🟠 **Xbox Live** (Laranja vibrante)
    * 🟢 **Games** (Verde clássico Xbox neon)
    * 🔵 **Media** (Azul elétrico / Ciano)
    * 🟣 **System** (Cinza e Roxo escuro)
* **Background 3D Animado (Ribbons):**
  * Fitas de luz verdes translúcidas que fluem dinamicamente na tela a 60 FPS com renderização acelerada por hardware.
* **Efeitos Sonoros Originais Integrados:**
  * `blade_slide.wav` (som metálico ao trocar de aba)
  * `nav_click.wav` (som suave ao navegar pelos itens)
  * `select_chime.wav` (som ao abrir um jogo com o botão A)
  * `back_whoosh.wav` (som ao retornar com o botão B)
  * `guide_open.wav` e `guide_close.wav` (abertura e fechamento do Xbox Guide)
  * `achievement_unlocked.wav` (notificação clássica de conquista)
* **Xbox Guide Overlay (Menu Rápido):**
  * Ao pressionar o botão central Xbox (ou tecla Y), abre o menu translúcido fosco do Xbox Guide com perfil, amigos, multimídia e configurações.
* **Launcher Real de Jogos e Apps:**
  * Escaneia e lista automaticamente seus jogos e emuladores do Android (RetroArch, PPSSPP, AetherSX2, NetherSX2, Dolphin, Citra, Yuzu, jogos nativos).
* **Suporte Completo a Controles de Jogo (Gamepad):**
  * `LB` / `RB`: Alternar entre as Blades.
  * `D-Pad` e `Analógico Esquerdo`: Navegar pelas opções.
  * `(A)`: Selecionar e iniciar o jogo.
  * `(B)`: Voltar.
  * `(X)`: Detalhes do aplicativo.
  * `(Y)` ou `Botão Xbox/Home`: Abrir o Xbox Guide.
* **Pronto para Android TV & Portáteis:**
  * Inclui suporte a `android.intent.category.HOME` e `android.intent.category.LEANBACK_LAUNCHER`.

---

## 🛠️ Como Compilar o APK

### Opção 1: Compilação Automática no GitHub (Recomendado - 1 Clique)
1. Suba este repositório para o seu GitHub.
2. A action já configurada em `.github/workflows/build_apk.yml` iniciará automaticamente a compilação do APK.
3. Ao término, vá na aba **Actions** > selecione a execução e baixe o arquivo `DashX360-debug-apk.zip` contendo o `.apk` pronto para instalar!

### Opção 2: Compilar com o Android Studio
1. Abra o **Android Studio**.
2. Clique em **File > Open** e selecione a pasta deste projeto (`dashx360-android`).
3. Aguarde a sincronização do Gradle e clique em **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. O APK gerado estará em `app/build/outputs/apk/debug/app-debug.apk`.

### Opção 3: Compilar via Linha de Comando (Gradle)
```bash
./gradlew assembleDebug
```
