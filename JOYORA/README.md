# JOYORA

Game launcher voor Android (Kotlin) met je eigen bibliotheek van webgames en geüploade games.

## APK bouwen met GitHub Actions
1. Maak een nieuwe repository op github.com.
2. Zet de **inhoud** van deze map in de hoofdmap van de repository. Let op dat de verborgen map `.github` meekomt.
   Met git:

       git init && git add . && git commit -m "JOYORA"
       git branch -M main
       git remote add origin https://github.com/JOUWNAAM/joyora.git
       git push -u origin main

   Lukt uploaden van `.github` via de website niet, kies dan *Add file → Create new file*, typ als naam
   `.github/workflows/build.yml` en plak de inhoud erin.
3. Open het tabblad **Actions** en wacht op "Build JOYORA APK" (start vanzelf, of via *Run workflow*).
4. Download onderaan de run het artifact **JOYORA-apk**, pak het uit en installeer `JOYORA.apk`
   (sta "onbekende apps installeren" toe). Vereist Android 8 of nieuwer.

## Gebruik
- **＋** links: plak een link naar een webgame; naam, icoon, OG-afbeelding en beschrijving worden opgehaald.
- **Upload**-knop: kies een `.html`-bestand of een `.zip` met een `index.html`.
- Grote tegel: gamepagina. Het ▶-knopje: direct spelen.
- Kleine tegel: eerst selecteren, nog een tik speelt. Lang indrukken: opties (favoriet, mappen).
- Mappenkaart lang indrukken: hernoemen of verwijderen.
- In een game: knop linksboven of *terug* opent het spelmenu. Controller: Select + Start.

## Goed om te weten
- Webgames hebben internet nodig; geüploade games werken offline (tenzij ze zelf iets online laden).
- APK's en ROM's kunnen niet worden toegevoegd, alleen HTML5-games.
- Sommige sites blokkeren inloggen (bijv. via Google) of spelen in een ingebouwde browser (WebView).
- `signing/joyora.jks` is een openbare sleutel voor eigen gebruik, zodat updates over de oude app heen
  installeren. Maak voor de Play Store een eigen, geheime sleutel.
