# Harmonia · Guide d'utilisation

**Éditeur et librarian pour le KORG Wavestation SR.** Tous les sons du SR à l'écran, et chaque réglage envoyé en temps réel pendant que vous jouez.

> [!NOTE]
> Ce guide suit le développement. Les chapitres marqués 🚧 décrivent des fonctions **à venir**. L'interface est en français ; le guide aussi, pour l'instant.

| | Chapitre | État |
|---|---|---|
| 1 | [Prise en main en 5 minutes](#1-prise-en-main-en-5-minutes) | ✅ |
| 2 | [L'écran en un coup d'œil](#2-lécran-en-un-coup-dœil) | ✅ |
| 3 | [Connexion au SR](#3-connexion-au-sr) | ✅ |
| 4 | [La mémoire du SR dans Harmonia](#4-la-mémoire-du-sr-dans-harmonia) | ✅ |
| 5 | [Librarian](#5-librarian) | ✅ |
| 6 | [Performances](#6-performances) | ✅ |
| 7 | [Effets](#7-effets) | ✅ |
| 8 | [Patchs](#8-patchs) | 🔨 en partie |
| 9 | [Wave sequences](#9-wave-sequences) | 🚧 |
| 10 | [Multisets](#10-multisets) | 🚧 |
| 11 | [MIDI et réglages globaux](#11-midi-et-réglages-globaux) | 🚧 |
| 12 | [Jouer : clavier maître et clavier à l'écran](#12-jouer--clavier-maître-et-clavier-à-lécran) | ✅ |
| 13 | [Écrire dans le SR](#13-écrire-dans-le-sr) | ✅ |
| 14 | [Petits écrans](#14-petits-écrans) | ✅ |
| 15 | [Raccourcis](#15-raccourcis) | ✅ |
| 16 | [Dépannage](#16-dépannage) | ✅ |
| A | [Annexe : tester Harmonia avec votre SR](#annexe--tester-harmonia-avec-votre-sr) | ✅ |

---

## 1. Prise en main en 5 minutes

```mermaid
flowchart TD
    A["🔌 Brancher<br/>MIDI IN + OUT"] --> B["⚙️ Sur le SR<br/>MIDI › Param = RECV&TRANS"]
    B --> C["🎛️ Harmonia<br/>MIDI… › Détecter › Connecter"]
    C --> D["⏳ 1re fois : lecture<br/>de la mémoire (~4 min)"]
    D --> E["🎹 Choisir une performance<br/>et jouer"]
    E --> F["🎚️ Tourner les boutons :<br/>le SR suit en direct"]
```

1. **Câbles** : MIDI OUT du SR → entrée MIDI de l'ordinateur, sortie MIDI de l'ordinateur → MIDI IN du SR.
2. **Sur le SR** : *MIDI/GLOBAL › page MIDI › Param* sur **RECV&TRANS** (ou RECEIVE). Sur DISABLE ou TRANSMIT, le SR ignore toute l'édition : Harmonia le détecte et propose de corriger d'un clic (voir [§3](#3-connexion-au-sr)).
3. **Dans Harmonia** : bouton **MIDI…**, choisissez les ports, **Détecter le SR**, puis **Connecter**. C'est retenu pour la suite.
4. **Première connexion** : Harmonia lit toute la mémoire du SR en arrière-plan. Vous pouvez déjà travailler.
5. **Jouez** : choisissez une performance dans le Librarian, jouez sur votre clavier maître, tournez les boutons.

> [!TIP]
> Sans SR branché, Harmonia démarre en **mode démonstration** : tout fonctionne à l'écran, et le moniteur MIDI montre les messages qui *seraient* envoyés.

---

## 2. L'écran en un coup d'œil

![L'écran principal de Harmonia](images/guide/overview-annotated.png)

| | Zone | À quoi ça sert |
|---|---|---|
| ① | **Façade du SR** | L'écran LCD et les boutons du SR, fonctionnels : PERF, EDIT, PAGE±, +1/−1, BANK, WRITE… |
| ② | **Sections** | Librarian, Performance, Patch, Wave Seq, Effects, Multiset, MIDI / Global |
| ③ | **Actions** | MIDI… (connexion), Get, Send, A/B, **Write**, **Live edit** (envoi en temps réel : allumé = actif) |
| ④ | **Fil d'Ariane et pages** | Où vous êtes (performance › part › patch › onde) et les pages du SR, comme sur l'appareil |
| ⑤ | **Librarian** | Toutes les banques, performances, patchs et wave sequences, avec recherche |
| ⑥ | **Éditeur** | La section choisie : ici l'éditeur de patch |
| ⑦ | **Inspecteur** | Le paramètre touché : nom officiel, numéro, valeur, plage, page du SR |
| ⑧ | **Moniteur MIDI** | Tout ce qui passe entre Harmonia et le SR, décodé en clair |
| ⑨ | **Clavier** | Clavier à l'écran ; les notes du clavier maître s'y allument |
| ⑩ | **Barre d'état** | Connexion, échanges en cours (texte animé « … »), avertissements, boutons Façade / Clavier |

---

## 3. Connexion au SR

![La fenêtre de connexion](images/guide/connection.png)

| Réglage | Choix |
|---|---|
| **Entrée MIDI** | Le port relié au **MIDI OUT** du SR |
| **Sortie MIDI** | Le port relié au **MIDI IN** du SR |
| **Clavier maître** | Votre clavier : ses notes sont transmises au SR sur son canal (MIDI thru) |
| **Canal de base** | Le canal du SR ; **Détecter le SR** le trouve tout seul |

- **Détecter le SR** interroge l'appareil (Device Inquiry) : canal et version système.
- À la connexion, Harmonia **vérifie MIDI › Param**. S'il est sur DISABLE ou TRANSMIT, une fenêtre propose **Passer sur RECV&TRANS** : Harmonia renvoie au SR ses réglages système avec ce seul réglage changé, puis vérifie. Sinon, un avertissement reste dans la barre d'état ; un clic dessus relit les réglages et repropose la correction.

![Barre d'état : lecture en cours et avertissement](images/guide/statusbar.png)

---

## 4. La mémoire du SR dans Harmonia

Harmonia garde **une copie de toute la mémoire du SR** : naviguer ne demande plus rien à l'appareil, c'est instantané.

| Quand | Ce qui se passe |
|---|---|
| **1re connexion** | Lecture de toutes les banques en arrière-plan : RAM d'abord, puis carte et ROM (~4 min). Chaque banque est enregistrée dès qu'elle est lue. |
| **Démarrages suivants** | La copie est rechargée immédiatement, même sans SR branché. |
| **Write** | La banque écrite est relue : la copie reste identique au SR. |
| **Changement de performance sur le SR** | Le SR envoie la performance ; Harmonia met sa copie à jour. |
| **Relire** / **Tout relire** | Relit la banque affichée, ou tout le SR, s'il a été modifié sans Harmonia. |

> [!TIP]
> La copie est faite de fichiers `.syx` standard, un par banque, dans `~/.harmonia/library/` (Windows : `C:\Users\<vous>\.harmonia\library\`). Ce sont aussi des **sauvegardes** de votre SR.

---

## 5. Librarian

![Le Librarian](images/guide/librarian.png)

- **Banques** : RAM1–3 et CARD (modifiables), ROM4–11 (usine).
- **Perf / Patch / WaveSeq** : le type de sons listés.
- **Recherche** : tapez quelques lettres du nom.
- **Choisir une performance** la fait jouer au SR (Bank Select + Program Change).
- **Choisir un patch** l'ouvre dans l'éditeur de patch.
- **BANK** et **+1/−1** de la façade parcourent la liste comme sur l'appareil.

---

## 6. Performances

Une performance = jusqu'à **8 parts**, chacune joue un patch sur une zone du clavier, plus **2 effets**.

![L'éditeur de performance](images/guide/performance-editor.png)

**Les 8 parts** (table) : patch joué, niveau, zones de clavier et de vélocité, transposition, désaccord, mode. **Double-clic** sur une part : ouvre son patch, comme EDIT sur le SR.

**La carte des zones** montre les *splits* et *layers* d'un coup d'œil :

![La carte des zones](images/guide/zone-map.png)

- Une barre par part, sur les 128 notes. Barre pâle et « vél 1–90 » : zone de vélocité réduite.
- **Tirez une extrémité** de barre (curseur ↔) pour changer la note basse ou haute.
- Les notes jouées (clavier maître ou clavier à l'écran) s'allument sur la bande du haut.

**Réglages de la part sélectionnée**, envoyés en direct au SR :

| Réglage | Valeurs |
|---|---|
| **Patch** | Banque, puis patch (noms tirés de la copie du SR) |
| Niveau · FX bus | 0–99 · A, A/B en %, B, C, C+D, D, All, Patch |
| Transpo · Désacc. · Retard | ±24 demi-tons · ±49 cents · 0–9999 ms |
| Note min / max · Vél. min / max | Zones de clavier et de vélocité |
| **Mode de voix** | Poly, Uni retrig, Uni legato |
| Priorité | Basse, Haute, Dernière (en unison seulement) |
| Jeu | Local, MIDI, Local+MIDI |

🚧 *À venir : ajouter ou supprimer une part, écrire la performance dans le SR.*

---

## 7. Effets

![L'éditeur d'effets](images/guide/effects-editor.png)

- **Série** (FX1 → FX2) ou **Parallèle** (FX1 ‖ FX2).
- **Mix 3 / Mix 4** : dosages (Dry…Wet en série, Left…Right en parallèle), avec leur **source** et leur **quantité** de modulation (molette, aftertouch, joystick AC/BD…).
- **Effet 1 / Effet 2** : les **55 effets** du SR (réverbes, délais, chorus, flangers, distorsions, EQ, rotary, pitch shifter, compresseur, vocodeurs…) et **tous leurs réglages**.

> [!IMPORTANT]
> Changer d'effet remet ses réglages à leurs **valeurs d'usine**, comme sur le SR.

🚧 *À venir : schéma du routage des bus A–D vers les effets.*

---

## 8. Patchs

L'éditeur de patch reprend les pages du SR (fil d'Ariane, pages ④, ondes A–D).

| Bloc | Ce qu'on y règle |
|---|---|
| **Ondes A–D** | Accord grossier et fin, niveau de chaque onde |
| **Vector Mix** | Les 5 points de l'enveloppe de mixage : tirez-les dans le losange A-B-C-D (double-clic = centre), temps entre les points ; les % de chaque onde s'affichent dessous |
| **Amp Env / Env 1** | Enveloppes : tirez les points (verticalement = niveau, horizontalement = temps), ou tournez les boutons |
| **Filtre** | Cutoff, suivi de clavier, exciter, modulation |
| **LFO 1** | Vitesse, amplitude, retard, fade in |

**Les boutons rotatifs** : glisser vers le haut / bas (Maj = fin), molette, **double-clic = valeur d'origine**, flèches et PgUp/PgDn au clavier. L'inspecteur ⑦ donne le nom officiel et la plage.

Les réglages s'appliquent à la **part dont le patch est ouvert**, et sont gardés dans le patch affiché : **Write** l'enregistre ([§13](#13-écrire-dans-le-sr)). Avec le sélecteur d'onde sur **All**, un réglage d'onde s'applique aux quatre ondes.

🚧 *À venir (phase 6) : toutes les pages (macros, Amp Mod, LFO 2, pan, pitch, Env 1 Mod, Mix Mod, bus), Undo/Redo, comparaison A/B.*

---

## 9. Wave sequences

🚧 *À venir (phase 8) : éditeur en frise chronologique, un bloc par pas (durée, fondu, niveau), boucle visuelle, pas utilisés sur les 500 de la banque.*

---

## 10. Multisets

🚧 *À venir (phase 7) : les 32 multisets, 16 canaux avec performance, niveau et pan, et leurs effets.*

---

## 11. MIDI et réglages globaux

🚧 *À venir (phase 9) : canal de base, filtres MIDI, remap, pédales, gammes micro-tonales, Performance Map.*

---

## 12. Jouer : clavier maître et clavier à l'écran

- **Clavier maître** (choisi dans MIDI…) : ses notes partent vers le SR, sur le canal du SR, et s'allument sur le clavier à l'écran et sur la carte des zones.
- **Clavier à l'écran** : cliquez ou glissez ; **− / +** changent l'octave affichée.

---

## 13. Écrire dans le SR

**Write** (bouton, WRITE/CMP de la façade ou Ctrl+Maj+W) enregistre le son tel que vous l'avez modifié : la **performance** (parts et effets) depuis les pages Performance et Effects, le **patch** depuis la page Patch.

1. Choisissez l'emplacement : celui de la performance, ou un autre (RAM1–3, CARD). Harmonia affiche le nom de la performance qui sera remplacée.
2. Harmonia **relit la banque**, y place votre son, **renvoie toute la banque**, puis relit l'emplacement pour vérifier (20 à 30 s). Le moniteur affiche « Écrit et vérifié ».
3. Si le SR refuse (*Memory Protect* actif, écran « Writ Prot Err »), Harmonia l'explique et propose de **désactiver la protection et réessayer**.

> [!NOTE]
> Pourquoi toute la banque ? Le SR ignore la commande d'écriture d'un son seul (testé). Il enregistre en revanche une banque entière. En la relisant juste avant, Harmonia ne change rien d'autre.

> [!WARNING]
> **Write remplace le son en mémoire.** Les banques ROM ne s'écrivent pas. *Memory Protect* doit être sur OFF sur le SR.

| Action | Effet |
|---|---|
| **Get** | Relit le patch courant depuis le SR |
| **Send** | Renvoie le dernier patch lu dans le tampon d'édition du SR |

🚧 *À venir : comparaison A/B avec l'original.*

---

## 14. Petits écrans

Sur un portable (ou avec une mise à l'échelle Windows élevée), Harmonia s'adapte :

![Harmonia sur un écran de portable](images/guide/small-screen.png)

- **L'éditeur défile** quand la hauteur manque : aucun contrôle n'est hors d'atteinte.
- **Colonnes** : tirez les séparateurs, ou repliez une colonne avec ses petites flèches ‹ ›.
- **Façade** et **Clavier** (barre d'état, Ctrl+Maj+F / Ctrl+Maj+K) : masquez-les pour gagner de la place.
- Ces choix sont **retenus** d'une session à l'autre.

---

## 15. Raccourcis

| Action | Façade | Clavier |
|---|---|---|
| Changer de section | PERF, MULTI, MIDI/GLB | Ctrl+1 … Ctrl+7 |
| Page suivante / précédente | PAGE+ / PAGE− | Ctrl+PgDn / Ctrl+PgUp |
| Descendre d'un niveau (perf → patch) | EDIT | Ctrl+E |
| Valeur ou son suivant / précédent | +1/YES, −1/NO | Flèches sur le bouton sélectionné |
| Banque suivante | BANK | Ctrl+B |
| Write | WRITE/CMP | Ctrl+Maj+W |
| Masquer la façade / le clavier | — | Ctrl+Maj+F / Ctrl+Maj+K |
| Valeur d'origine d'un bouton | — | Double-clic |
| Vector Mix : choisir / déplacer un point | — | 0–4, puis flèches |

---

## 16. Dépannage

| Symptôme | Cause et solution |
|---|---|
| **Les sons se choisissent, mais tourner un bouton ne change rien** | *MIDI › Param* est sur DISABLE ou TRANSMIT : cliquez sur l'avertissement de la barre d'état, puis **Passer sur RECV&TRANS**. |
| Rien ne passe, le moniteur ne montre aucun IN | Ports inversés ou mauvais canal : **MIDI… › Détecter le SR**. |
| « Lecture du SR… » dure plusieurs minutes | Normal à la première connexion : toute la mémoire passe par MIDI. Ensuite, c'est instantané. |
| Write échoue, le SR affiche « Writ Prot Err » | *Memory Protect* est actif : acceptez la proposition de Harmonia, ou passez-le sur OFF dans MIDI/GLOBAL › GLOBAL. |
| Les noms ne correspondent plus au SR | Le SR a été modifié sans Harmonia : **Tout relire**. |
| Des contrôles sont coupés en bas | Voir [Petits écrans](#14-petits-écrans). |
| Pas de logo Korg sur la façade | Harmonia ne le fournit pas : mettez votre propre image dans `~/.harmonia/logo.png`. |

---

## Annexe : tester Harmonia avec votre SR

`harmonia-devicetest` est un outil en console qui vérifie Harmonia avec un vrai SR. Il vous guide pas à pas, vous répondez **o / n / ?**, et il produit un rapport Markdown, avec les dumps reçus et vos photos de l'écran du SR, dans `device-tests/<date>/`.

```
mvn -q install -DskipTests
mvn -q -pl harmonia-devicetest exec:java "-Dexec.args=--only T11,T12"
```

La liste des tests (T01 à T12) est dans le [README](../README.md#testing-with-the-device).

---

*Harmonia n'est pas affilié à KORG Inc. « KORG » et « Wavestation » sont des marques de leurs propriétaires respectifs.*
