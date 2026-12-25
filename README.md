# Glyphe

<p align="center">
  <img src="docs/captures/accueil.png" width="200" alt="L'accueil : ouvrir une image, prendre une photo ou coller">
  <img src="docs/captures/selection.png" width="200" alt="Un paragraphe sélectionné du doigt sur la photo d'une page">
  <img src="docs/captures/traduction.png" width="200" alt="La sélection traduite en anglais par Bergamot, hors ligne">
  <img src="docs/captures/sur-image.png" width="200" alt="La traduction posée sur l'image, à la place du texte d'origine">
  <img src="docs/captures/ecran.png" width="200" alt="Une appli chinoise traduite en direct : la traduction prend la place de son texte">
</p>

[English](#english) · [Français](#français)

## English

**Read the text in an image, select it with your finger and translate it — offline, on Android.**

Glyphe recognizes the text in a photo or a screenshot and makes it selectable **right on the
image**, like Live Text on iPhone: long-press a word, drag the handles, copy. It also
**translates** it, in a sheet or **laid over the image in place of the original**, like Google
Lens. It adds **Translate** to the text selection menu of your other apps, and can translate **a
whole app live**, such as an app that only exists in Chinese. Everything happens on the phone: the version with Réserve **does not even have the Internet
permission**, and the standalone version only uses it to download its translation models.

> A personal app, not published on any store.

### Install and get updates

Glyphe comes in two versions; pick one once and for all:

| | **Standalone** | **With Réserve** |
|---|---|---|
| For whom | Glyphe on its own | Glyphe alongside Touche or Verbatim |
| Translation models (Bergamot, Gemma) | Downloaded by Glyphe on first use | Lent by [Réserve](https://github.com/Didyme33/reserve), shared between the apps |
| Network permission | Yes, for models only (Hugging Face) | None |
| File | `glyphe-standalone-X.Y.Z.apk` | `glyphe-X.Y.Z.apk` |

Text reading is the same in both: its models are inside the APK. You switch from one version to
the other by installing the other APK on top, without losing anything. The standalone version
also uses Réserve if it is installed.

1. Install [Obtainium](https://github.com/ImranR98/Obtainium/releases/latest) (`app-arm64-v8a-release.apk` on almost every recent phone). It follows GitHub releases and offers each new version.
2. On the phone, open one of these links, then tap *Import* and *Install*:
   - **[Glyphe standalone](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.didyme.glyphe%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252FDidyme33%252Fglyphe%2522%252C%2522author%2522%253A%2522Didyme33%2522%252C%2522name%2522%253A%2522Glyphe%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522standalone%257Cautonome%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%257D%2522%257D)**
   - **[Glyphe with Réserve](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.didyme.glyphe%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252FDidyme33%252Fglyphe%2522%252C%2522author%2522%253A%2522Didyme33%2522%252C%2522name%2522%253A%2522Glyphe%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522standalone%257Cautonome%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Atrue%257D%2522%257D)**, then [add Réserve as well](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Didyme33/reserve): it downloads and lends the models Glyphe needs for translation.

Without Obtainium: the APK from the [latest release](https://github.com/Didyme33/glyphe/releases/latest), installed by hand (again for every version).
The APK is built for arm64 processors: almost every Android phone since 2017.

SHA-256 fingerprint of the signing certificate, shown by Obtainium on the app's page:
`B7:40:FE:EE:D7:AD:22:89:50:0B:9E:36:4A:0F:8E:DF:F1:C4:1A:1C:B6:E6:61:DB:0C:7F:3B:91:9E:ED:E8:B5`.
Versions older than 20 December 2026 were signed with another key: uninstall such a version before installing the new one.

### What it does

| | |
|---|---|
| 📷 **Open** | A photo from the gallery, a new shot, or an image shared from any app (“Read the text”). |
| ✋ **Select on the image** | Long-press a word, drag the handles; the selection follows reading order, line by line, column by column. |
| 📋 **Copy** | The selection, or *Copy all*; broken lines and hyphenations are joined back (adjustable). |
| 🌐 **Translate the selection** | *Translate* in the selection menu: the translation is laid on the image at once. If Gemma is installed, it then takes over block by block; one tap goes back to Bergamot. *Translated text*, at the bottom, opens the sheet: the text to copy or share. |
| 🖼️ **Translate the image** | The *Translate* tile: each block written in another language is covered by its translation, in the paper and ink colors of the image; *Original* to compare. Blocks already in the target language, prices and names stay as they are. |
| 💬 **Translate in your other apps** | Select some text in a web page or a message, then *Translate* (sometimes behind *⋮*): the translation opens over the page. In a field you can edit, *Replace* puts it in place of your text. An app without this menu can share its text to Glyphe. |
| 📱 **Translate a screen, live** | Choose an app, or the whole screen: the text is replaced by its translation, right in place, and you keep using the phone as usual. *The whole screen* follows the current app, even when you switch or show two. A floating button shows the original, changes the languages or stops. Bergamot translates at once; if Gemma is installed, it refines the text when the screen is still (the same button turns this off). Requires Android 14. |
| ✍️ **Translate text** | From the home screen: type or paste, the translation follows as you type; one button swaps the languages. |
| 📄 **Extracted text** | The full text in a sheet, to copy or share. |
| 🕘 **Recent** | The last images read, reopened in one tap. |
| ⚙️ **Settings** | Interface language, *Gemma first* or *Bergamot only*, reading engine, timed measurements and a detailed report to copy; *Compare ×5* to pit the engines against each other on a real image; downloaded translation models (standalone version). |
| 🇬🇧🇫🇷 **English or French** | The interface is in French on a phone set to French, in English otherwise; either can be forced in the settings. The translation's target language follows the interface until you pick one. |

Two reading engines: **ML Kit v2** (default, fast) and **PaddleOCR** PP-OCRv5 (the most accurate).
Chinese is read by PaddleOCR, on its own.
Translation uses [Bergamot](https://browser.mt/) (the engine of Firefox Translations): 13
languages (FR EN ES DE IT PT NL PL CS SK UK RU ZH; on images, Ukrainian and Russian can only be
target languages), source language guessed. If **Gemma 4
E2B** is installed, it goes first (on the Tensor G6 of a Pixel 11, with a Gemma made for that chip, 3.5 GB, almost
twice as fast; otherwise on the processor), and Bergamot takes over if it fails. Bergamot keeps Czech, Slovak and
anything into Ukrainian, where it does better.

### Privacy

- **Nothing leaves the phone**: not the images, not their text, not the translations.
- Text selected in another app, typed or pasted is **never kept**: it is gone once the screen is closed.
- **Translating a screen** needs two authorizations from Android: sharing the image of the app or of
  the screen, asked every time, and displaying over other apps. With *The whole screen*, everything shown is
  read, notifications included. The images are read in memory, then forgotten: no
  recording, no file. Apps that block captures, such as banks, cannot be translated,
  nor can Android's own settings, which hide such windows.
- Version with Réserve: **no Internet permission**. It is removed from the merged manifest, and
  the *Settings* screen checks it at runtime.
- The reading models are **bundled in the APK**: nothing to download.
- Version with Réserve: the translation models are **borrowed from
  [Réserve](https://github.com/Didyme33/reserve)**, the only app of the family that downloads (the
  same models as Touche and Verbatim, never twice). Réserve lends the files read-only.
- Standalone version: Glyphe downloads its translation models itself, **from Hugging Face only**
  (any other host is refused, over HTTPS), at addresses pinned to a version, and checks every file
  against its SHA-256. Nothing else goes through the network.

The technical documentation below (engines, translation, architecture, build) is in French.

---

## Français

**Lire le texte d'une image, le sélectionner du doigt et le traduire — hors ligne, sur Android.**

Glyphe reconnaît le texte d'une photo ou d'une capture et le rend sélectionnable **directement sur l'image**, comme Live Text sur iPhone : un appui long sur un mot, on étire les poignées, on copie. Il le **traduit** aussi, dans une feuille ou **posé sur l'image à la place de l'original**, comme Google Lens. Il ajoute aussi **Traduire** au menu de sélection de vos autres applis, et peut traduire **toute une appli en direct**, par exemple une appli qui n'existe qu'en chinois. Tout se passe sur le téléphone : la version avec Réserve **n'a même pas la permission Internet**, et la version autonome ne s'en sert que pour télécharger ses modèles de traduction.

> Application personnelle, non publiée sur un store.

---

## Installer et recevoir les mises à jour

Glyphe existe en deux versions, à choisir une fois pour toutes :

| | **Autonome** | **Avec Réserve** |
|---|---|---|
| Pour qui | Glyphe seule | Glyphe avec Touche ou Verbatim |
| Modèles de traduction (Bergamot, Gemma) | Téléchargés par Glyphe au premier usage | Prêtés par [Réserve](https://github.com/Didyme33/reserve), partagés entre les applis |
| Permission Réseau | Oui, pour les modèles seulement (Hugging Face) | Aucune |
| Fichier | `glyphe-standalone-X.Y.Z.apk` | `glyphe-X.Y.Z.apk` |

La lecture du texte ne change pas : ses modèles sont dans l'APK, dans les deux versions. On passe
de l'une à l'autre en installant l'autre APK par-dessus, sans rien perdre. La version autonome se
sert aussi de Réserve si elle est installée.

1. Installer [Obtainium](https://github.com/ImranR98/Obtainium/releases/latest) (`app-arm64-v8a-release.apk` sur presque tous les téléphones récents). Il suit les releases GitHub et propose chaque nouvelle version.
2. Sur le téléphone, ouvrir l'un de ces liens, puis toucher *Importer* et *Installer* :
   - **[Glyphe autonome](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.didyme.glyphe%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252FDidyme33%252Fglyphe%2522%252C%2522author%2522%253A%2522Didyme33%2522%252C%2522name%2522%253A%2522Glyphe%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522standalone%257Cautonome%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%257D%2522%257D)**
   - **[Glyphe avec Réserve](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.didyme.glyphe%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252FDidyme33%252Fglyphe%2522%252C%2522author%2522%253A%2522Didyme33%2522%252C%2522name%2522%253A%2522Glyphe%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522standalone%257Cautonome%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Atrue%257D%2522%257D)**, puis [ajouter aussi Réserve](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Didyme33/reserve) : c'est elle qui télécharge et prête les modèles dont Glyphe a besoin pour la traduction.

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
| 🌐 **Traduire la sélection** | *Traduire* dans le menu de la sélection : la traduction se pose aussitôt sur l'image. Si Gemma est installé, il reprend ensuite bloc par bloc ; un appui revient à Bergamot. *Texte traduit*, en bas, ouvre la feuille : le texte à copier ou partager. Sur le Tensor G6 d'un Pixel 11, un Gemma fait pour cette puce (3,5 Go) répond presque deux fois plus vite. |
| 🖼️ **Traduire l'image** | La case *Traduire* : chaque bloc écrit dans une autre langue est recouvert de sa traduction, aux couleurs du papier et de l'encre de l'image ; *Original* pour comparer. Les blocs déjà dans la langue d'arrivée, les prix et les noms restent tels quels. |
| 💬 **Traduire dans vos autres applis** | Sélectionnez du texte dans une page web ou un message, puis *Traduire* (parfois derrière *⋮*) : la traduction s'ouvre par-dessus la page. Dans un champ modifiable, *Remplacer* la met à la place de votre texte. Une appli sans ce menu peut partager son texte vers Glyphe. |
| 📱 **Traduire un écran en direct** | Choisissez une appli, ou tout l'écran : la traduction prend la place du texte, et le téléphone s'utilise comme d'habitude. *Tout l'écran* suit l'appli du moment, même si vous en changez ou en affichez deux. Un bouton flottant montre l'original, change les langues ou arrête. Bergamot traduit tout de suite ; si Gemma est installé, il affine le texte quand l'écran s'arrête (le même bouton permet de le couper). À partir d'Android 14. |
| ✍️ **Traduire du texte** | Depuis l'accueil : écrire ou coller, la traduction suit la frappe ; un bouton inverse les langues. |
| 📄 **Texte extrait** | Le texte complet dans une feuille, à copier ou partager. |
| 🕘 **Récents** | Les dernières images lues, rouvertes en un geste. |
| ⚙️ **Réglages** | Langue de l'interface, *Gemma d'abord* ou *Bergamot seul*, choix du moteur de lecture, mesures chronométrées et rapport détaillé à copier ; *Comparer ×5* pour départager les moteurs sur une vraie image. |
| 🇫🇷🇬🇧 **Français ou anglais** | L'interface est en français sur un téléphone en français, en anglais sinon ; l'un ou l'autre peut être imposé dans les réglages. La langue d'arrivée de la traduction suit l'interface tant qu'on n'en a pas choisi une. |

Interface sombre, un seul accent : le jaune surligneur.

---

## Confidentialité

- **Rien ne sort du téléphone** : ni les images, ni leur texte, ni les traductions.
- Un texte sélectionné dans une autre appli, écrit ou collé **n'est jamais gardé** : il disparaît quand on ferme l'écran.
- **Traduire un écran** demande deux autorisations à Android : le partage de l'image de l'appli ou de l'écran, redemandé à chaque fois, et l'affichage par-dessus les autres applis. Avec *Tout l'écran*, tout ce qui s'affiche est lu, notifications comprises. Les images sont lues en mémoire puis oubliées : ni enregistrement, ni fichier. Les applis qui interdisent les captures, comme les banques, ne peuvent pas être traduites, ni les réglages d'Android, qui masquent ce genre de fenêtre.
- Version avec Réserve : **aucune permission Internet**. Elle est retirée du manifeste fusionné, et l'écran *Réglages* le vérifie à l'exécution.
- Les modèles de lecture sont **embarqués dans l'APK** : rien à télécharger, rien qui sorte du téléphone.
- Version avec Réserve : les modèles de traduction sont **empruntés à [Réserve](https://github.com/Didyme33/reserve)**, l'app de la famille qui seule télécharge (les mêmes que Touche et Verbatim, jamais en double). Réserve prête les fichiers en lecture seule ; Glyphe n'a pas la permission Internet.
- Version autonome : Glyphe télécharge elle-même ses modèles de traduction, **depuis Hugging Face seulement** (`models/Net.kt` refuse tout autre hôte, en HTTPS), à des adresses épinglées sur une version, et contrôle chaque fichier par SHA-256. Rien d'autre ne passe par le réseau : ni les images, ni leur texte.

---

## Moteurs de lecture

| Moteur | Technique | Points forts |
|---|---|---|
| **ML Kit v2** (par défaut) | Modèle latin embarqué de Google (`text-recognition` 16.0.1) | Rapide, rend des mots positionnés |
| **PaddleOCR** | PP-OCRv5 mobile : détection DBNet + reconnaissance latine (32 langues), en float32 sur [LiteRT](https://ai.google.dev/edge/litert) + XNNPack, 4 cœurs | Le plus précis : **99 mots sur 99**, 0,76 % d'erreur de caractères sur la page de test (ML Kit : 98 sur 99) |
| **PaddleOCR chinois** | Même détection, reconnaissance PP-OCRv5 mobile chinois et anglais (18 383 caractères), en float16 | 1 faute sur 334 caractères dans six écrans des Réglages d'Android en chinois (ML Kit chinois : 13) |

PaddleOCR ne rend que des lignes : Glyphe **déduit le cadre de chaque mot des pas de temps du décodage CTC**, pour que la sélection au doigt fonctionne aussi bien qu'avec ML Kit.

L'alphabet latin couvre le français, l'anglais, l'allemand, le tchèque, le polonais, etc. Quand un moteur latin ne rend aucun mot connu, l'image est relue en chinois ; choisir *Chinois* comme langue de départ la fait relire aussi. Le modèle chinois contient deux graphes aux mêmes poids, 640 et 192 px de large : une étiquette de quelques caractères se lit trois fois plus vite dans le second.

---

## Traduction

Même moteur et mêmes modèles que **Touche** : [Bergamot](https://browser.mt/) (le moteur de Firefox Translations), un modèle par sens X↔anglais, les autres paires passent par l'anglais. 13 langues (FR EN ES DE IT PT NL PL CS SK UK RU ZH) ; sur une image, l'ukrainien et le russe ne sont possibles qu'à l'arrivée, car la lecture est latine ou chinoise.

- **Langue de départ devinée bloc par bloc** (mots outils et lettres propres à chaque langue, plus l'indice de ML Kit quand il y en a un) ; on peut la fixer. La langue d'arrivée est retenue ; un texte déjà dans cette langue part vers l'anglais.
- **Texte d'une autre appli, écrit ou collé** : langue reconnue aux suites de lettres (`translate/TextLanguage.kt`, mêmes profils que Verbatim), 358 textes FLEURS sur 360, 293 sur 360 avec deux mots seulement. On lit dans sa langue ; ce qu'on écrit dans sa langue part vers l'anglais, ou vers la dernière langue choisie (`translate/Direction.kt`). Lignes, retraits et espaces sont rendus tels quels (`translate/TextParts.kt`).
- **Menu de sélection** : `TranslateActivity` répond à `PROCESS_TEXT`. Chromium 124 annonçait « modifiable » à l'envers, d'où un *Remplacer* mal placé dans un vieux navigateur ; c'est corrigé dans Chromium depuis.
- **Modèle manquant** : avec Réserve, un bouton ouvre sa feuille (« Glyphe demande un modèle ») ; en version autonome, *Télécharger* lance le téléchargement (progression, *Annuler*, reprise après une coupure, notification si on quitte l'appli). Dans les deux cas, la traduction repart seule dès que le modèle est là. Les modèles téléchargés se suppriment dans Réglages › Modèles de traduction.
- **Gemma d'abord** (v0.12, réglable) : celui du Tensor G6, sinon l'ordinaire, sinon Bergamot. Sur une image, Bergamot se pose tout de suite et Gemma reprend par paquets de blocs numérotés (`translateBlocks`) ; un bloc oublié repart seul, et ce qui échoue garde la traduction de Bergamot. Un texte trop long pour une demande part en quatre morceaux au plus.
- **Bergamot garde le tchèque, le slovaque et ce qui part vers l'ukrainien** (`GemmaTranslator.suits`), sauf si l'on touche *Gemma*. Mesuré sur PC avec le Gemma ordinaire, 12 phrases FLEURS par sens, chrF Gemma / Bergamot : cs→fr 50/62, fr→cs 42/55, cs→en 57/68, sk→en 56/64, en→sk 41/63, fr→uk 45/51. Dans les 16 autres sens mesurés (dont en→uk), l'écart va de −3,5 à +0,9.
- **Sur l'image** : on traduit bloc par bloc (une phrase ne traverse pas deux colonnes), puis la traduction est **habillée mot à mot dans les lignes d'origine**, à la plus grande taille commune qui tient (jusqu'à 10 % de resserrement). Le papier est la médiane des couleurs autour de la ligne, l'encre celle des pixels qui s'en écartent le plus. Les titres en capitales sont traduits en minuscules puis remis en capitales (Bergamot les traduit mal tels quels).
- **Un écran en direct** (`live/`) : `LiveService` reçoit l'image d'une seule appli, ou de tout l'écran (`MediaProjection`), `Motion` attend que ce qui a changé se calme, seules les lignes touchées sont relues, et `Layer` pose les traductions. Android ne laisse les touchers traverser un calque qu'à 80 % d'opacité au plus : le calque est calculé d'après l'image qu'il recouvre, `(voulu − 0,2 × dessous) / 0,8`, pour que l'original ne se voie pas au travers. C'est pourquoi un fond blanc devient gris clair sous une traduction. Partagé en entier, l'écran contient aussi la traduction : Glyphe, qui connaît chaque point de ses plaques, remet à leur place ce qu'il avait lu dessous, et annonce à `Motion` ce que chaque point va devenir. Rien ne clignote, et il ne se relit pas lui-même.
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
│                   Kotlin pur testé sur la JVM), Translator (Bergamot), GemmaTranslator,
│                   Ink (couleurs prises sur l'image, peinture de la traduction)
├── live/           Un écran en direct : LiveService (partage, lecture, traduction), Motion (ce qui
│                   bouge), Layer (calque compensé), LiveWindows (calque, bouton, panneau)
├── models/         Catalogue, modèles téléchargés (files/models/<id>/, témoin .ok) ou prêtés
│                   par Réserve, interface de la file de téléchargement
├── data/           Chargement d'image, récents, réglages
└── ui/             Jetpack Compose : accueil, lecteur (ImageTextView), feuille de texte,
                    traduction (TranslateUi), moteur
com/didyme/reserve/client/   Client de Réserve (copie de celui de Touche)

app/src/reserve/    Version avec Réserve : retire la permission Internet ; pas de file
app/src/autonome/   Version autonome : Net (Hugging Face seulement), ModelDownloads (reprise,
                    SHA-256, attente du réseau), DownloadService (notification de progression)
com/didyme/verbatim/engine/  Bergamot : nom imposé par libbergamot-jni.so (compilée pour Verbatim)
app/src/main/cpp/            reserve_fs.c : ouvre les fichiers prêtés pour la bibliothèque du moteur

models-src/         Chaîne de préparation des modèles (Python)
├── proto.py        Prototype de référence ; le port Kotlin est testé contre ses sorties
├── surgery2.py     Réécritures ONNX exactes (HardSigmoid → Max/Min, MatMul → conv 1×1,
│                   GlobalAveragePool → AveragePool) qui font passer le graphe sur XNNPack
├── prep_zh.py      Reconnaissance chinoise : formes fixes, à 640 ou 192 px de large
├── fusion.py       Réunit les deux largeurs dans un seul .tflite, poids partagés
├── paddle/         Modèle de détection d'origine
└── samples/        Page de test (Proust) et son texte attendu
```

Les sorties intermédiaires (`onnx/`, `tfl/`, `calib/`) se régénèrent et restent hors dépôt ; les modèles finaux sont dans `app/src/main/assets/paddle/`. `assets/catalog.json` = les entrées Bergamot et Gemma du catalogue de Réserve, copiées telles quelles avec leurs adresses épinglées (à resynchroniser si Réserve change de version de modèles ; ne pas les remplacer par `main`, la version autonome téléchargerait un autre fichier que celui que Réserve prête).

---

## Compiler

**Prérequis** : JDK 17, SDK Android (compileSdk 35, minSdk 28), NDK 29 et CMake (couche de prêt de Réserve).

```sh
# APK de test (arm64 + x86_64 pour l'émulateur), version avec Réserve ou autonome
./gradlew assembleReserveDebug assembleAutonomeDebug

# APK release pour le téléphone (arm64 seul, minifié), les deux versions
./gradlew -Ppixel assembleReserveRelease assembleAutonomeRelease

# Tests JVM (mise en page du texte, blocs, port PaddleOCR, langues, habillage de la traduction)
./gradlew testReserveDebugUnitTest
```

> L'APK release est signé avec la clé de publication de Didyme33 (hors du dépôt ; `didyme.signing=<chemin de signing.properties>` dans `~/.gradle/gradle.properties`, sans quoi la release ne se construit pas) — la même que Réserve : c'est ce qui autorise le prêt des modèles (permission `signature`).

---

## Pile technique

Kotlin 2.0 · Jetpack Compose (Material 3) · Coroutines · ML Kit Text Recognition v2 · LiteRT 1.4 + XNNPack · Bergamot · AGP 8.7

## Licence

Code de Glyphe : GNU GPL v3 (`LICENSE`).

## Licences des composants

PaddleOCR et LiteRT : Apache 2.0 · Bergamot : MPL 2.0, modèles Firefox Translations : MPL 2.0 / CC-BY-SA · ML Kit : conditions Google ML Kit · Polices Instrument Serif / Instrument Sans / JetBrains Mono : SIL OFL 1.1 (`OFL-instrumentserif.txt`, `OFL-instrumentsans.txt`, `OFL-jetbrainsmono.txt`).
