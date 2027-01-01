# Diana — PC Game Streaming

🇬🇧 [English](README.md) · 🇫🇷 **Français**

**Les jeux de votre PC sur Android, comme sur une vraie console.**
**Et sur une console AYN, des fonctions en plus.**

![Écran des PC](docs/captures/1-ecran-pc.png)

Diana est une application Android basée sur [Artemis](https://github.com/ClassicOldSong/moonlight-android)
et [Moonlight](https://github.com/moonlight-stream/moonlight-android) : le jeu tourne sur le PC, vous jouez sur la console.

| | Tout Android (7 ou plus récent) | En plus sur AYN |
|---|---|---|
| **Fonctions** | Streaming, débit automatique, VPN, raccourcis pour lanceur, choix des manettes | Manettes Bluetooth éteintes en veille, correction DualSense Edge |

> **Version bêta, testeurs bienvenus.** Testée uniquement sur l'**AYN Odin 2 Portal**. Vos retours sont attendus dans l'onglet [Issues](../../issues) : ce qui marche, ce qui casse, sur quel appareil.

## 📶 Débit automatique : vous ne gérez plus rien

**Fini les profils à préparer et les réglages de qualité à jongler.**

Avant chaque jeu, Diana fait tout elle-même :

1. elle voit si vous êtes **à la maison ou dehors** ;
2. elle **allume le VPN** si nécessaire ;
3. elle **mesure votre connexion** ;
4. elle **règle le débit** et lance le jeu.

Wi-Fi du salon, hôtel ou partage de connexion : vous appuyez sur **A**, c'est tout.
Vous choisissez la résolution une fois pour la maison et une fois pour dehors, et vous n'y revenez plus.

Le débit **Auto** est déjà activé pour le jeu à distance. Pour la maison, mettez-le sur Auto une fois (il est fixé à 100 Mbit/s au départ).

## Moonlight ou Diana ?

| | Moonlight | Diana |
|---|---|---|
| **Débit** | À régler à la main | **Mesuré et réglé avant chaque jeu** |
| **Maison / dehors** | Vous changez les réglages | **Détecté tout seul** |
| **VPN** | Une autre application à allumer et couper | **Géré par Diana** |
| **Première installation** | Vous ajoutez et appairez le PC | **Un assistant vous guide** |
| **Accueil et jeux** | Des grilles | **Un écran façon console**, bouton Reprendre |
| **Manettes** | Numéros attribués automatiquement | **Au choix**, et les soucis AYN corrigés |
| **Lanceur** | Pas de raccourcis | **Créés et synchronisés tout seuls** |

Diana est construite à partir d'[Artemis](https://github.com/ClassicOldSong/moonlight-android), une version enrichie de Moonlight, et en garde les apports, dont l'écran virtuel (avec Apollo ou Vibepollo).

## 🔧 En plus sur AYN

### Pendant le streaming : la DualSense Edge

La console crée une copie de la manette, et les gâchettes **L2 / R2 peuvent mal répondre**. Pendant que vous jouez avec Diana, les commandes de la console sont coupées au branchement sur la télé (ou, en option, dès qu'une manette se connecte).

### Tout le temps : les manettes en veille

Les manettes Bluetooth restent allumées quand la console dort. Avec Diana, elles **s'éteignent après 10 minutes à 1 heure de veille**, au choix, **même quand Diana est fermée** (jeu Android, émulateur, lanceur).

## ⚡ Le reste est automatique

- **VPN :** allumé quand vous quittez la maison, coupé quand vous quittez Diana. WireGuard est intégré ; Tailscale est possible (pas encore éprouvé).
- **Fonds d'écran :** un mur avec les jaquettes de vos jeux, le paysage Diana, un fond sombre, ou une de vos images.
- **Lanceur :** un raccourci par jeu, créé et supprimé tout seul. Chaque PC peut avoir son dossier (**engrenage de ses jeux → Dossier des raccourcis**). Vos jeux PC sont rangés avec le reste, par exemple dans Beacon.

## 🎮 La recette

**Playnite** rassemble vos jeux → **Vibepollo** les diffuse → **Diana** les affiche et les lance.

1. **Sur le PC :** installer [Vibepollo](https://github.com/Nonary/Vibepollo) et [Playnite](https://playnite.link), puis activer l'intégration Playnite. Vibepollo choisit les jeux à envoyer selon vos réglages (récents, catégories, exclusions).
2. **Sur la console :** installer l'APK depuis la page **Releases**, ouvrir Diana et suivre l'assistant.
3. **Pour le lanceur :** dans **Réglages → Dossier des raccourcis (launcher)**, choisir un dossier, ouvrir **Mes jeux**, puis ajouter ce dossier dans le lanceur.

Diana marche aussi avec Sunshine ou Apollo, sans Playnite.

## Les écrans

### Mes PC (capture en haut de page)

Le PC choisi en grand, avec son état : en ligne ou éteint, à la maison ou à distance. Si un jeu est resté ouvert, sa jaquette et le bouton **Reprendre** apparaissent. Le menu **⋯** donne le PC favori, le **renommage**, le VPN, les détails, la suppression et l'allumage d'un PC en veille. L'engrenage de cet écran contient les réglages de l'application ; l'engrenage de l'écran des **jeux** ouvre tous les réglages de streaming, par onglets (image, son, manettes, en jeu, tactile et clavier, avancé). Le son, l'écran virtuel, le mode d'affichage, le codec, le VPN et le dossier des raccourcis sont propres à chaque PC.

### Ajouter un PC

L'assistant avance étape par étape : choisir l'ordinateur, saisir le code sur le PC, choisir l'accès à distance, puis la qualité d'image.

![Assistant](docs/captures/2-assistant.png)

### Mes jeux

Les jaquettes sur une rangée, le jeu en cours en premier. **A** lance, **X** ouvre les options, **LB / RB** (L1 / R1) passe des jeux aux autres applications. Les touches affichées suivent automatiquement la manette : Xbox, PlayStation ou Switch. Tout arrive dans les jeux : un appui long range une entrée dans « Autre » (sans raccourci pour le lanceur), ou la ramène.

![Mes jeux](docs/captures/3-jeux.png)

### Lancement

La jaquette, l'avancement, le réseau, la qualité, le débit et les joueurs. La manette qui lance le jeu est le **joueur 1**.

![Lancement](docs/captures/4-lancement.png)

### VPN d'un PC

Chaque PC a le sien. La liste ne montre que les VPN configurés ; **Ajouter un VPN** propose un fichier WireGuard fourni par votre box, ou Tailscale (installé sur le PC et la console) avec l'adresse Tailscale du PC.

![Choix du VPN](docs/captures/5-vpn.png)

### Image et débit

Deux colonnes de réglages, maison et dehors : 720p à 4K, 60 ou 120 images par seconde, débit fixe ou **Auto**, option 10 bits.

![Image et débit](docs/captures/6-image.png)

### Manettes

Le même groupe est en haut de toutes les pages : manettes, Bluetooth, réseau, batterie. Touchez la manette : chacune s'active ou se désactive, avec son numéro de joueur, et son **engrenage** change ses raccourcis. **Veille et coupure** (AYN) contient le délai d'extinction et la coupure sur la télé.

![Manettes](docs/captures/7-manettes.png)

## 🌍 Langues (22)

🇫🇷 Français · 🇬🇧 English · 🇪🇸 Español · 🇩🇪 Deutsch · 🇮🇹 Italiano · 🇵🇹 Português (Brasil) · 🇳🇱 Nederlands · 🇸🇪 Svenska · 🇳🇴 Norsk · 🇨🇿 Čeština · 🇭🇺 Magyar · 🇷🇴 Română · 🇬🇷 Ελληνικά · 🇷🇺 Русский · 🇺🇦 Українська · 🇮🇱 עברית · 🇯🇵 日本語 · 🇰🇷 한국어 · 🇨🇳 简体中文 · 🇹🇼 繁體中文 · 🇻🇳 Tiếng Việt · 🇮🇩 Bahasa Indonesia

La langue se choisit dans les réglages (ou suit celle de l'appareil). En dehors du français et de l'anglais, les traductions n'ont pas été relues par des natifs : les corrections sont bienvenues. Dans certaines langues, quelques réglages hérités d'Artemis restent en anglais.

## En jeu

**L1 + R1 + Start + Select** ouvre le menu : continuer à jouer, déconnecter (le jeu reste ouvert), fermer le jeu, options. Vous pouvez définir vos propres raccourcis pour chaque type de manette.

## En cas de plantage

Au démarrage suivant, Diana propose de partager un journal. **Rien ne part tout seul** : vous choisissez où l'envoyer, par exemple en pièce jointe d'une [Issue](../../issues). Les noms de PC, adresses et e-mails sont masqués avant.

## Bon à savoir

- Les fonctions AYN n'ont aucun effet sur les autres appareils.
- Les nouvelles versions publiées ici sont proposées dans l'application.
- Projet personnel, sans assistance ni garantie.

## Licence

GPL-3, comme Moonlight et Artemis. Compiler : `git submodule update --init --recursive`, puis `./gradlew assembleNonRoot_gameDebug`.

Les captures sont dessinées par l'application, avec des PC d'exemple. Les jaquettes et noms de jeux appartiennent à leurs éditeurs.
