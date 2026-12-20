# Glyphe

**Lire le texte d'une image, le sélectionner du doigt et le traduire — hors ligne, sur Android.**

Glyphe reconnaît le texte d'une photo ou d'une capture et le rend sélectionnable **directement sur l'image**, comme Live Text sur iPhone : un appui long sur un mot, on étire les poignées, on copie. Il le **traduit** aussi, dans une feuille ou **posé sur l'image à la place de l'original**, comme Google Lens. Tout se passe sur le téléphone, et l'application **n'a même pas la permission Internet**.

> Application personnelle, non publiée sur un store.

<p align="center">
  <img src="docs/captures/accueil.png" width="200" alt="L'accueil : ouvrir une image, prendre une photo ou coller">
  <img src="docs/captures/selection.png" width="200" alt="Un paragraphe sélectionné du doigt sur la photo d'une page">
  <img src="docs/captures/traduction.png" width="200" alt="La sélection traduite en anglais par Bergamot, hors ligne">
  <img src="docs/captures/sur-image.png" width="200" alt="La traduction posée sur l'image, à la place du texte d'origine">
</p>

---

## Installer et recevoir les mises à jour

1. Installer [Obtainium](https://github.com/ImranR98/Obtainium/releases/latest) (`app-arm64-v8a-release.apk` sur presque tous les téléphones récents). Il suit les releases GitHub et propose chaque nouvelle version.
2. Sur le téléphone, ouvrir ce lien : **[ajouter Glyphe à Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Didyme33/glyphe)**, puis toucher ＋ et *Installer*.
3. Faire de même avec [Réserve](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Didyme33/reserve) : c'est elle qui télécharge et prête les modèles dont Glyphe a besoin pour la traduction.

Sans Obtainium : l'APK de la [dernière release](https://github.com/Didyme33/glyphe/releases/latest), à installer à la main (et à refaire à chaque version).
L'APK est compilé pour les processeurs arm64 : c'est le cas de presque tous les téléphones Android depuis 2017.

Empreinte SHA-256 du certificat de signature, affichée par Obtainium sur la fiche de l'appli :
`B7:40:FE:EE:D7:AD:22:89:50:0B:9E:36:4A:0F:8E:DF:F1:C4:1A:1C:B6:E6:61:DB:0C:7F:3B:91:9E:ED:E8:B5`.
Les versions antérieures au 20/12/2026 étaient signées avec une autre clé : désinstaller une telle version avant d'installer la nouvelle.

## Ce que fait l'application

| | |
|---|---|
| 📷 **Ouvrir** | Une photo de la galerie, une prise de vue, ou une image partagée depuis n'importe quelle app (« Lire le texte »). |
| ✋ **Sélectionner sur l'image** | Appui long sur un mot, poignées à faire glisser ; la sélection suit l'ordre de lecture, ligne par ligne, colonne par colonne. |
| 📋 **Copier** | La sélection, ou *Copier tout* ; les lignes coupées et les césures sont recollées (réglable). |
| 🌐 **Traduire la sélection** | *Traduire* dans le menu de la sélection : la traduction se pose aussitôt sur l'image. *Texte traduit*, en bas, ouvre la feuille : le texte à copier ou partager, et le choix entre Bergamot et Gemma. |
| 🖼️ **Traduire l'image** | La case *Traduire* : chaque bloc écrit dans une autre langue est recouvert de sa traduction, aux couleurs du papier et de l'encre de l'image ; *Original* pour comparer. Les blocs déjà dans la langue d'arrivée, les prix et les noms restent tels quels. |
| 📄 **Texte extrait** | Le texte complet dans une feuille, à copier ou partager. |
| 🕘 **Récents** | Les dernières images lues, rouvertes en un geste. |
| ⚙️ **Réglages** | Langue de l'interface, choix du moteur de lecture, mesures chronométrées et rapport détaillé à copier ; *Comparer ×5* pour départager les moteurs sur une vraie image. |
| 🇫🇷🇬🇧 **Français ou anglais** | L'interface est en français sur un téléphone en français, en anglais sinon ; l'un ou l'autre peut être imposé dans les réglages. La langue d'arrivée de la traduction suit l'interface tant qu'on n'en a pas choisi une. |

Interface sombre, un seul accent : le jaune surligneur.

---

## Confidentialité

- **Aucune permission Internet** : elle est retirée du manifeste fusionné, et l'écran *Moteur* le vérifie à l'exécution.
- Les modèles de lecture sont **embarqués dans l'APK** : rien à télécharger, rien qui sorte du téléphone.
- Les modèles de traduction sont **empruntés à [Réserve](https://github.com/Didyme33/reserve)**, l'app de la famille qui seule télécharge (les mêmes que Touche et Verbatim, jamais en double). Réserve prête les fichiers en lecture seule ; Glyphe reste sans Internet.

---

## Deux moteurs interchangeables

| Moteur | Technique | Points forts |
|---|---|---|
| **ML Kit v2** (par défaut) | Modèle latin embarqué de Google (`text-recognition` 16.0.1) | Rapide, rend des mots positionnés |
| **PaddleOCR** | PP-OCRv5 mobile : détection DBNet + reconnaissance latine (32 langues), en float32 sur [LiteRT](https://ai.google.dev/edge/litert) + XNNPack, 4 cœurs | Le plus précis : **99 mots sur 99**, 0,76 % d'erreur de caractères sur la page de test (ML Kit : 98 sur 99) |

PaddleOCR ne rend que des lignes : Glyphe **déduit le cadre de chaque mot des pas de temps du décodage CTC**, pour que la sélection au doigt fonctionne aussi bien qu'avec ML Kit.

L'alphabet latin couvre le français, l'anglais, l'allemand, le tchèque, le polonais, etc.

---

## Traduction

Même moteur et mêmes modèles que **Touche** : [Bergamot](https://browser.mt/) (le moteur de Firefox Translations), un modèle par sens X↔anglais, les autres paires passent par l'anglais. 11 langues d'arrivée (FR EN ES DE IT PT NL PL CS UK RU) ; en départ, les 9 que la lecture latine sait lire.

- **Langue de départ devinée bloc par bloc** (mots outils et lettres propres à chaque langue, plus l'indice de ML Kit quand il y en a un) ; on peut la fixer. La langue d'arrivée est retenue ; un texte déjà dans cette langue part vers l'anglais.
- **Modèle manquant** : un bouton ouvre la feuille de Réserve (« Glyphe demande un modèle ») ; la traduction repart seule dès que le modèle est là.
- **Sur l'image** : on traduit bloc par bloc (une phrase ne traverse pas deux colonnes), puis la traduction est **habillée mot à mot dans les lignes d'origine**, à la plus grande taille commune qui tient (jusqu'à 10 % de resserrement). Le papier est la médiane des couleurs autour de la ligne, l'encre celle des pixels qui s'en écartent le plus. Les titres en capitales sont traduits en minuscules puis remis en capitales (Bergamot les traduit mal tels quels).
- Bergamot tourne dans le processus de Glyphe, sur un seul fil ; la couche native `reserve_fs.c` (reprise de Touche) lui présente les fichiers prêtés sous `/reserve/<modèle>/…`.

---

## Architecture

```
app/src/main/java/com/didyme/glyphe/
├── ocr/            Interface OcrEngine, moteur ML Kit
│   └── paddle/     PaddleOCR : DbPostprocess (DBNet sans OpenCV, recollage des fragments
│                   d'une ligne), Ctc (décodage + cadres de mots), PaddleEngine
├── text/           Kotlin pur, testé sur la JVM :
│                   TextLayout   sélection par plage de mots, texte copié (lignes, césures)
│                   reflow       remet dans l'ordre les fragments que ML Kit rend en désordre
│                   Blocks       regroupe les lignes en paragraphes et en colonnes
│                   Geometry     quadrilatères, distance de lecture (une poignée reste sur sa ligne)
├── translate/      Traduction : Languages, LanguageGuess et Overlay (passages, habillage,
│                   Kotlin pur testé sur la JVM), Translator (Bergamot + prêt de Réserve),
│                   Ink (couleurs prises sur l'image, peinture de la traduction)
├── data/           Chargement d'image, récents, réglages
└── ui/             Jetpack Compose : accueil, lecteur (ImageTextView), feuille de texte,
                    traduction (TranslateUi), moteur
com/didyme/reserve/client/   Client de Réserve (copie de celui de Touche)
com/didyme/verbatim/engine/  Bergamot : nom imposé par libbergamot-jni.so (compilée pour Verbatim)
app/src/main/cpp/            reserve_fs.c : ouvre les fichiers prêtés pour la bibliothèque du moteur

models-src/         Chaîne de préparation des modèles (Python)
├── proto.py        Prototype de référence ; le port Kotlin est testé contre ses sorties
├── surgery2.py     Réécritures ONNX exactes (HardSigmoid → Max/Min, MatMul → conv 1×1,
│                   GlobalAveragePool → AveragePool) qui font passer le graphe sur XNNPack
├── paddle/         Modèle de détection d'origine
└── samples/        Page de test (Proust) et son texte attendu
```

Les sorties intermédiaires (`onnx/`, `tfl/`, `calib/`) se régénèrent et restent hors dépôt ; les modèles finaux sont dans `app/src/main/assets/paddle/`. `assets/catalog.json` = les entrées Bergamot du catalogue commun de Réserve (à resynchroniser si Réserve change de version de modèles).

---

## Compiler

**Prérequis** : JDK 17, SDK Android (compileSdk 35, minSdk 28), NDK 29 et CMake (couche de prêt de Réserve).

```sh
# APK de test (arm64 + x86_64 pour l'émulateur)
./gradlew assembleDebug

# APK release pour le téléphone (arm64 seul, minifié)
./gradlew -Ppixel assembleRelease

# Tests JVM (mise en page du texte, blocs, port PaddleOCR, langues, habillage de la traduction)
./gradlew testDebugUnitTest
```

> L'APK release est signé avec la clé de publication de Didyme33 (hors du dépôt ; `didyme.signing=<chemin de signing.properties>` dans `~/.gradle/gradle.properties`, sans quoi la release ne se construit pas) — la même que Réserve : c'est ce qui autorise le prêt des modèles (permission `signature`).

---

## Pile technique

Kotlin 2.0 · Jetpack Compose (Material 3) · Coroutines · ML Kit Text Recognition v2 · LiteRT 1.4 + XNNPack · Bergamot · AGP 8.7

## Licence

Code de Glyphe : GNU GPL v3 (`LICENSE`).

## Licences des composants

PaddleOCR et LiteRT : Apache 2.0 · Bergamot : MPL 2.0, modèles Firefox Translations : MPL 2.0 / CC-BY-SA · ML Kit : conditions Google ML Kit · Polices Instrument Serif / Instrument Sans / JetBrains Mono : SIL OFL 1.1 (`OFL-instrumentserif.txt`, `OFL-instrumentsans.txt`, `OFL-jetbrainsmono.txt`).
