# Glyphe

**Lire le texte d'une image et le sélectionner du doigt — hors ligne, sur Android.**

Glyphe reconnaît le texte d'une photo ou d'une capture et le rend sélectionnable **directement sur l'image**, comme Live Text sur iPhone : un appui long sur un mot, on étire les poignées, on copie. Tout se passe sur le téléphone, et l'application **n'a même pas la permission Internet**.

> Application personnelle, non publiée sur un store.

---

## Ce que fait l'application

| | |
|---|---|
| 📷 **Ouvrir** | Une photo de la galerie, une prise de vue, ou une image partagée depuis n'importe quelle app (« Lire le texte »). |
| ✋ **Sélectionner sur l'image** | Appui long sur un mot, poignées à faire glisser ; la sélection suit l'ordre de lecture, ligne par ligne, colonne par colonne. |
| 📋 **Copier** | La sélection, ou *Copier tout* ; les lignes coupées et les césures sont recollées (réglable). |
| 📄 **Texte extrait** | Le texte complet dans une feuille, à copier ou partager. |
| 🕘 **Récents** | Les dernières images lues, rouvertes en un geste. |
| ⚙️ **Moteur** | Choix du moteur de lecture, mesures chronométrées et rapport détaillé à copier ; *Comparer ×5* pour départager les moteurs sur une vraie image. |

Interface sombre, un seul accent : le jaune surligneur.

---

## Confidentialité

- **Aucune permission Internet** : elle est retirée du manifeste fusionné, et l'écran *Moteur* le vérifie à l'exécution.
- Les modèles sont **embarqués dans l'APK** : rien à télécharger, rien qui sorte du téléphone.

---

## Deux moteurs interchangeables

| Moteur | Technique | Points forts |
|---|---|---|
| **ML Kit v2** (par défaut) | Modèle latin embarqué de Google (`text-recognition` 16.0.1) | Rapide, rend des mots positionnés |
| **PaddleOCR** | PP-OCRv5 mobile : détection DBNet + reconnaissance latine (32 langues), en float32 sur [LiteRT](https://ai.google.dev/edge/litert) + XNNPack, 4 cœurs | Le plus précis : **99 mots sur 99**, 0,76 % d'erreur de caractères sur la page de test (ML Kit : 98 sur 99) |

PaddleOCR ne rend que des lignes : Glyphe **déduit le cadre de chaque mot des pas de temps du décodage CTC**, pour que la sélection au doigt fonctionne aussi bien qu'avec ML Kit.

L'alphabet latin couvre le français, l'anglais, l'allemand, le tchèque, le polonais, etc.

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
├── data/           Chargement d'image, récents, réglages
└── ui/             Jetpack Compose : accueil, lecteur (ImageTextView), feuille de texte, moteur

models-src/         Chaîne de préparation des modèles (Python)
├── proto.py        Prototype de référence ; le port Kotlin est testé contre ses sorties
├── surgery2.py     Réécritures ONNX exactes (HardSigmoid → Max/Min, MatMul → conv 1×1,
│                   GlobalAveragePool → AveragePool) qui font passer le graphe sur XNNPack
├── paddle/         Modèle de détection d'origine
└── samples/        Page de test (Proust) et son texte attendu
```

Les sorties intermédiaires (`onnx/`, `tfl/`, `calib/`) se régénèrent et restent hors dépôt ; les modèles finaux sont dans `app/src/main/assets/paddle/`.

---

## Compiler

**Prérequis** : JDK 17, SDK Android (compileSdk 35, minSdk 28).

```sh
# APK de test (arm64 + x86_64 pour l'émulateur)
./gradlew assembleDebug

# APK release pour le téléphone (arm64 seul, minifié)
./gradlew -Ppixel assembleRelease

# Tests JVM (mise en page du texte, blocs, port PaddleOCR contre des fixtures réelles)
./gradlew testDebugUnitTest
```

> L'APK release est signé avec la clé de debug (usage personnel).

---

## Pile technique

Kotlin 2.0 · Jetpack Compose (Material 3) · Coroutines · ML Kit Text Recognition v2 · LiteRT 1.4 + XNNPack · AGP 8.7

## Licences des composants

PaddleOCR et LiteRT : Apache 2.0 · ML Kit : conditions Google ML Kit · Polices Instrument Serif / Instrument Sans / JetBrains Mono : SIL OFL 1.1.
