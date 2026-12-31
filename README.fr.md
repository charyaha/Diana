# Diana — Streaming for AYN

🇬🇧 [English](README.md) · 🇫🇷 **Français**

**Transformez votre console AYN en vraie console de salon, avec toute votre bibliothèque de jeux PC.**

Vos jeux tournent sur votre PC, vous jouez sur votre console.
**Et tout se fait tout seul : le VPN, les manettes, la synchronisation des jeux avec votre lanceur.**

## 🔧 Diana corrige les gros problèmes des consoles AYN

### 🎮 DualSense Edge : des gâchettes fiables

**Le problème :** la console crée une copie de la manette. Les gâchettes **L2 / R2 peuvent mal
répondre**, et le jeu peut voir une manette de trop.

**Avec Diana :** les commandes de la console sont coupées au bon moment. Plus de copie,
**la DualSense Edge fonctionne normalement**, avec la vraie manette en joueur 1.
Cela se déclenche au branchement sur la télé (HDMI), ou, en option, dès qu'une manette est connectée.

### 🔋 Les manettes qui ne se mettent jamais en veille

**Le problème :** la console dort, mais les manettes Bluetooth **restent allumées** et se vident.

**Avec Diana :** elles **s'éteignent toutes seules** après le délai de votre choix
(10 minutes à 1 heure de veille).

### ✅ Même quand l'application est fermée

**Vous n'avez pas besoin d'ouvrir Diana.** Ces corrections restent actives pendant un jeu Android,
un émulateur ou sur votre lanceur, et reviennent toutes seules au redémarrage de la console.

*Vérifié sur AYN Odin 2 Portal.*

---

## ⚡ Tout est automatique

Réglez une fois. Ensuite, **vous n'avez plus rien à faire**.

| | Ce que vous faisiez | Avec Diana, **automatiquement** |
|---|---|---|
| 🌍 **VPN** | Ouvrir une application, l'allumer, penser à la couper | **Allumé dès que vous quittez la maison, coupé quand vous quittez Diana** |
| 🎮 **Manettes** | Éteindre la manette à la main, ou la retrouver vide | **Déconnectées toutes seules quand la console est en veille, même Diana fermée** |
| 📺 **Télé** | Désactiver les commandes de la console | **Coupées au branchement HDMI, rendues au débranchement** |
| 📚 **Jeux dans le lanceur** | Exporter chaque fichier `.art` un par un | **Synchronisés : les nouveaux arrivent, les désinstallés disparaissent** |
| 📶 **Image et débit** | Changer les réglages selon l'endroit | **Maison ou dehors détecté, débit mesuré avant de lancer** |

Diana est une application Android dérivée d'[Artemis](https://github.com/ClassicOldSong/moonlight-android),
lui-même dérivé de [Moonlight](https://github.com/moonlight-stream/moonlight-android).

> Projet personnel, sans assistance. Testé sur une seule console : l'**AYN Odin 2 Portal**.

![Écran des PC](docs/captures/1-ecran-pc.png)

## Sommaire

0. [Les gros problèmes AYN corrigés](#-diana-corrige-les-gros-problèmes-des-consoles-ayn)
0. [Tout est automatique](#-tout-est-automatique)
1. [L'idée : PC + Vibepollo + Playnite + Diana](#lidée)
2. [Ce que Diana apporte par rapport à Moonlight](#ce-que-diana-apporte-par-rapport-à-moonlight)
3. [Les avantages sur une console AYN](#les-avantages-sur-une-console-ayn)
4. [Avec un lanceur : les raccourcis automatiques](#avec-un-lanceur--les-raccourcis-automatiques)
5. [Installation](#installation)
6. [Les écrans](#les-écrans)
7. [Jouer hors de chez soi](#jouer-hors-de-chez-soi)
8. [Image et débit](#image-et-débit)
9. [En jeu](#en-jeu)
10. [Limites](#limites)

---

## L'idée

Diana est pensée d'abord pour fonctionner avec
[**Vibepollo**](https://github.com/Nonary/Vibepollo) et son intégration
[**Playnite**](https://playnite.link).

| Brique | Son rôle |
|---|---|
| **Playnite** (PC) | Rassemble vos jeux : Steam, Epic, GOG, Ubisoft, émulateurs… |
| **Vibepollo** (PC) | Reprend les jeux de Playnite et les diffuse vers la console |
| **Diana** (console) | Affiche vos jeux avec leurs jaquettes et les lance |
| **Un lanceur**, par exemple Beacon (console) | Range ces jeux à côté du reste de la console |

**Résultat :** vous installez un jeu sur le PC, il arrive sur la console. Vous l'allumez,
vous choisissez un jeu, vous jouez.

Vibepollo synchronise les jeux de Playnite selon vos réglages (jeux récents, catégories,
exclusions). Choisissez-y ce que vous voulez voir sur la console.

Diana fonctionne aussi avec **Sunshine** et **Apollo**.

---

## Ce que Diana apporte par rapport à Moonlight

| | Moonlight | Diana |
|---|---|---|
| Première installation | Ajouter et appairer le PC | **Assistant pas à pas** : PC, code, accès distant, image |
| Accueil | Grille de PC | **Écran façon console**, fond en mosaïque de vos jaquettes |
| Liste des jeux | Grille | **Grandes jaquettes**, onglets Jeux / Autres |
| Reprendre une partie | Depuis la liste des jeux | **Bouton « Reprendre » dès l'accueil** |
| Lancement | Message d'attente | **Écran de lancement** : jaquette, progression, joueurs |
| Jouer dehors | VPN à installer et allumer soi-même | **VPN allumé et coupé tout seul**, PC par PC |
| Réglages d'image | Un réglage à changer à la main | **Deux réglages** (maison / dehors), choisis automatiquement |
| Débit | À régler à la main | **Mesuré avant chaque lancement** |
| Plusieurs manettes | Numéros attribués automatiquement | **Activation et numéro de joueur au choix** |
| Lanceurs de jeux | Pas de fichiers de raccourci | **Raccourcis créés et synchronisés tout seuls** |

Diana conserve aussi les apports d'**Artemis** (avec Apollo ou Vibepollo), notamment
l'écran virtuel à la taille de la console, l'appairage OTP, les commandes du serveur et la
synchronisation du presse-papiers.

**Rien de plus à installer sur le PC** que Vibepollo, Apollo ou Sunshine.

---

## Les avantages sur une console AYN

### Sur la télé, comme une console de salon

- **Branchez la console en HDMI : ses commandes intégrées se coupent.** La manette Bluetooth
  prend la main, sans manette « fantôme » qui prend la place de joueur 1.
- **DualSense et DualSense Edge :** évite la copie créée par la console, qui perturbait
  les gâchettes L2 / R2.
- Vous débranchez : la console retrouve ses commandes, en mode Xbox.
- En option : les couper aussi dès qu'une manette est connectée, même sans télé.

### Manettes déconnectées toutes seules

- **Vous mettez la console en veille : les manettes Bluetooth s'éteignent** après le délai
  choisi (10, 20, 30, 40 minutes ou 1 heure). Fini la manette vide le lendemain.
- **Diana n'a pas besoin d'être lancée** : un petit service surveille les manettes en arrière-plan.

### Une interface pensée pour la manette

- Tout se fait avec les boutons, sans toucher l'écran.
- Plein écran, avec Wi-Fi (ou câble) et batterie affichés.
- Raccourci vers les réglages Bluetooth.

![Menu des manettes](docs/captures/7-manettes.png)

---

## Avec un lanceur : les raccourcis automatiques

**Vos jeux PC se synchronisent tout seuls avec votre lanceur.** Aucun export, aucune liste à entretenir.

Un lanceur comme **Beacon** présente tous vos jeux au même endroit. Pour y ajouter vos jeux PC,
il lui faut un fichier `.art` par jeu.

| À la main | Avec Diana |
|---|---|
| Exporter chaque jeu, un par un | **Tous les fichiers sont créés d'un coup** |
| Recommencer à chaque nouveau jeu | **Le nouveau jeu apparaît tout seul** |
| Les jeux désinstallés restent affichés | **Leur raccourci est supprimé** |

**Ce que vous y gagnez :**

- Vos jeux PC, vos jeux Android et vos émulateurs **dans le même menu**.
- **Un seul geste** depuis le lanceur : Diana s'ouvre, gère le réseau et lance le jeu.
- La console ne ressemble plus à une application de streaming : elle ressemble à **une console**.

**Mise en place :**

1. Dans Diana : **Réglages → Dossier des raccourcis (launcher)**, choisir un dossier.
2. Ouvrir **Mes jeux** : les fichiers `.art` sont créés.
3. Dans le lanceur : ajouter ce dossier et choisir Diana pour ouvrir ces fichiers.

La synchronisation a lieu quand Diana actualise la liste des jeux. Le bureau, Steam Big Picture
et les autres entrées qui ne sont pas des jeux sont écartés. Les fichiers d'un autre PC et les
autres fichiers du dossier ne sont pas touchés.

---

## Installation

**Côté PC**

1. Installer [Vibepollo](https://github.com/Nonary/Vibepollo) (ou Apollo, ou Sunshine).
2. Pour toute votre bibliothèque : installer [Playnite](https://playnite.link) et activer
   son intégration dans Vibepollo.

**Côté console** (Android 7 ou plus récent)

1. Télécharger l'APK dans la page **Releases**.
2. L'ouvrir et autoriser l'installation.
3. Ouvrir **Diana** : l'assistant démarre.

Diana s'installe à côté de Moonlight et d'Artemis, sans les remplacer.

**C'est une bêta.** Quand une nouvelle version est publiée ici, un bouton de mise à jour apparaît dans l'application.

![Assistant](docs/captures/2-assistant.png)

---

## Les écrans

### Mes PC

- État du PC : en ligne, éteint, à la maison ou à distance.
- **Reprendre** un jeu resté ouvert.
- **Allumer** un PC en veille (Wake-on-LAN, si le PC l'accepte).
- **PC favori** : ses jeux s'ouvrent directement.
- Menu **⋯** : favori, VPN, fond d'écran, détails, suppression.

### Mes jeux

- **A** lance, **X** ou **Y** ouvre les options, **L1 / R1** change d'onglet.
- Le jeu en cours est placé en premier.

![Mes jeux](docs/captures/3-jeux.png)

### Lancement

La manette qui lance le jeu est le **joueur 1**.

![Lancement d'un jeu](docs/captures/4-lancement.png)

---

## Jouer hors de chez soi

**Vous n'avez jamais à toucher au VPN.** Choisissez-le une fois **pour chaque PC** : Diana
l'allume toute seule quand vous n'êtes plus chez vous, et le coupe toute seule quand vous
quittez l'application.

| VPN | Ce qu'il faut |
|---|---|
| **WireGuard**, intégré à Diana | Un fichier `.conf` créé par votre box ou routeur |
| **Tailscale** (ajout récent, pas encore éprouvé) | L'application Tailscale sur le PC et la console, même compte |

![Choix du VPN](docs/captures/5-vpn.png)

---

## Image et débit

- Un réglage **à la maison**, un autre **à distance**.
- 720p à 2160p (4K), 60 ou 120 images par seconde.
- Débit fixe jusqu'à 300 Mbit/s, ou **automatique**, avec une marge de sécurité réglable.
- Option **10 bits**, indépendante du HDR.

![Image et débit](docs/captures/6-image.png)

---

## En jeu

**L1 + R1 + Start + Select** (ou le geste retour) ouvre le menu :

| Choix | Effet |
|---|---|
| Déconnecter | Le jeu reste ouvert sur le PC |
| Quitter la session | Le jeu est fermé |
| Options | Réglages rapides |
| Annuler | Retour au jeu |

---

## Limites

- Testé uniquement sur **AYN Odin 2 Portal**.
- Les fonctions de manettes dépendent du service AYN : sans effet sur les autres appareils,
  et non vérifiées sur les autres consoles AYN.
- Langues : français, anglais, espagnol, allemand, italien.
- Aucune garantie, aucune assistance.

## Compiler

    git submodule update --init --recursive
    ./gradlew assembleNonRoot_gameDebug

## Licence et crédits

GPL-3, comme [Moonlight](https://github.com/moonlight-stream/moonlight-android)
et [Artemis](https://github.com/ClassicOldSong/moonlight-android), dont Diana reprend le code.

Captures dessinées par l'application elle-même, avec des PC d'exemple.
Les jaquettes et les noms de jeux appartiennent à leurs éditeurs.
