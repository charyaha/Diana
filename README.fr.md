# Diana — Streaming for AYN

🇬🇧 [English](README.md) · 🇫🇷 **Français**

**Transformez votre console AYN en vraie console, avec les jeux de votre PC.**

![Écran des PC](docs/captures/1-ecran-pc.png)

Diana est une application Android basée sur [Artemis](https://github.com/ClassicOldSong/moonlight-android)
et [Moonlight](https://github.com/moonlight-stream/moonlight-android) : le jeu tourne sur le PC, vous jouez sur la console.

> Version bêta, testée uniquement sur l'**AYN Odin 2 Portal**.

## Artemis ou Diana ?

**Artemis est un excellent client de streaming, pour tous les appareils : il vous donne les réglages.
Diana en part pour faire de la console AYN une console de jeu : elle fait les réglages à votre place.**

| | Artemis | Diana |
|---|---|---|
| **But** | Diffuser le PC sur un appareil Android | Jouer comme sur une console |
| **Appareils** | Tous les appareils Android | Pensée pour les AYN |
| **Réglages d'image** | Des profils à préparer et choisir | Maison ou dehors, choisi tout seul |
| **Autour du jeu** (VPN, manettes, lanceur) | À gérer vous-même | Géré par l'application |

Si vous voulez tout régler finement, ou si vous n'avez pas de console AYN, Artemis est un très bon choix.

## 🔧 Les soucis AYN corrigés

Ces corrections marchent **même quand Diana est fermée** (jeu Android, émulateur, lanceur).

| Le souci | Avec Diana |
|---|---|
| **DualSense Edge :** la console en crée une copie, et les gâchettes L2 / R2 peuvent mal répondre | Les commandes de la console sont coupées au branchement sur la télé (ou, en option, dès qu'une manette se connecte) |
| **Manettes Bluetooth** qui restent allumées quand la console dort | Elles s'éteignent après 10 minutes à 1 heure de veille, au choix |

## ⚡ Le reste est automatique

- **VPN :** allumé quand vous quittez la maison, coupé quand vous quittez Diana. WireGuard est intégré ; Tailscale est possible (pas encore éprouvé).
- **Lanceur :** un raccourci par jeu, créé et supprimé tout seul. Vos jeux PC sont rangés avec le reste, par exemple dans Beacon.
- **Image :** un réglage à la maison, un autre dehors, et un débit mesuré avant chaque lancement.

## 🎮 La recette

**Playnite** rassemble vos jeux → **Vibepollo** les diffuse → **Diana** les affiche et les lance.

1. **Sur le PC :** installer [Vibepollo](https://github.com/Nonary/Vibepollo) et [Playnite](https://playnite.link), puis activer l'intégration Playnite. Vibepollo choisit les jeux à envoyer selon vos réglages (récents, catégories, exclusions).
2. **Sur la console :** installer l'APK depuis la page **Releases**, ouvrir Diana et suivre l'assistant.
3. **Pour le lanceur :** dans **Réglages → Dossier des raccourcis (launcher)**, choisir un dossier, ouvrir **Mes jeux**, puis ajouter ce dossier dans le lanceur.

Diana marche aussi avec Sunshine ou Apollo, sans Playnite.

## Ce qui change par rapport à Moonlight

En plus de ce qui précède :

- un assistant pour ajouter un PC ;
- un accueil façon console, avec de grandes jaquettes et un bouton **Reprendre** ;
- un écran de lancement qui montre la progression et les joueurs ;
- le choix des manettes actives et de leur numéro de joueur ;
- et elle garde les apports d'Artemis, dont l'écran virtuel (avec Apollo ou Vibepollo).

## Les écrans

### Mes PC (capture en haut de page)

Le PC choisi en grand, avec son état : en ligne ou éteint, à la maison ou à distance. Si un jeu est resté ouvert, sa jaquette et le bouton **Reprendre** apparaissent. Le menu **⋯** donne le PC favori, le VPN, le fond d'écran et l'allumage d'un PC en veille.

### Ajouter un PC

L'assistant avance étape par étape : choisir l'ordinateur, saisir le code sur le PC, choisir l'accès à distance, puis la qualité d'image.

![Assistant](docs/captures/2-assistant.png)

### Mes jeux

Les jaquettes sur une rangée, le jeu en cours en premier. **A** lance, **X** ou **Y** ouvre les options, **L1 / R1** passe des jeux aux autres applications.

![Mes jeux](docs/captures/3-jeux.png)

### Lancement

La jaquette, l'avancement, le réseau, la qualité, le débit et les joueurs. La manette qui lance le jeu est le **joueur 1**.

![Lancement](docs/captures/4-lancement.png)

### VPN d'un PC

Chaque PC a le sien : aucun, un fichier WireGuard fourni par votre box, ou Tailscale (installé sur le PC et la console).

![Choix du VPN](docs/captures/5-vpn.png)

### Image et débit

Deux colonnes de réglages, maison et dehors : 720p à 4K, 60 ou 120 images par seconde, débit fixe ou **Auto**, option 10 bits.

![Image et débit](docs/captures/6-image.png)

### Manettes

Chaque manette s'active ou se désactive, avec son numéro de joueur. Le bouton **Réglages** contient le délai d'extinction et la coupure sur la télé.

![Manettes](docs/captures/7-manettes.png)

## En jeu

**L1 + R1 + Start + Select** ouvre le menu : déconnecter (le jeu reste ouvert), quitter la session (le jeu se ferme), options, annuler.

## Bon à savoir

- Android 7 ou plus récent. Les corrections AYN n'ont aucun effet sur les autres appareils et ne sont pas vérifiées sur les autres consoles AYN.
- Les nouvelles versions publiées ici sont proposées dans l'application.
- Français, anglais, espagnol, allemand, italien.
- Projet personnel, sans assistance ni garantie.

## Licence

GPL-3, comme Moonlight et Artemis. Compiler : `git submodule update --init --recursive`, puis `./gradlew assembleNonRoot_gameDebug`.

Les captures sont dessinées par l'application, avec des PC d'exemple. Les jaquettes et noms de jeux appartiennent à leurs éditeurs.
