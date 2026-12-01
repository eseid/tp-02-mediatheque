# AI_NOTES

Nom : Romain Guyenot
Outil(s) d'IA utilisé(s) : Gemini

Pour chaque ticket, notez les prompts importants, ce que vous avez gardé, ce que vous
avez rejeté ou modifié, et pourquoi. Quelques lignes suffisent : on cherche vos
décisions, pas un roman.

## MED-201 - La pénalité de Mme Lefèvre

**Étape 1 (tests à partir du code)**
- Prompt : « Écris des tests unitaires JUnit 5 pour cette classe Java » + contenu de `CalculateurPenalites.java` uniquement (sans la spécification).
- Résultat des tests : Tous les tests générés sont passés au **vert**, y compris un test vérifiant qu'un retard de 3 jours (`plusDays(3)`) génère `0.20 €` de pénalité. Tests rejetés car ils validaient le comportement buggé.

**Étape 2 (tests à partir de la spécification)**
- Prompt : « Écris des tests unitaires JUnit 5 pour `CalculateurPenalites(GrilleTarifaire)` et `calculer(Emprunt, LocalDate)` à partir des règles métier suivantes » + section « Pénalités de retard » de `PROJET.md` uniquement.
- Résultat des tests : **Rouge** avant correction sur la borne de tolérance (`J+3` : attendu `0.00 €`, obtenu `0.20 €`) et sur l'exemple de 5 jours de retard (`J+5` : attendu `0.40 €`, obtenu `0.60 €`). Tests conservés et complétés par le cas exact de Mme Martine Lefèvre (`A-1187`, *Le Petit Prince*, retour prévu le 13/10/2026, rendu le 16/10/2026 → `0.00 €`). Passed au **vert** après suppression du `+ 1` dans `joursDeRetard()`.

**Pourquoi les tests de l'étape 1 étaient verts :**
Sans accès à la spécification métier, l'IA utilise le code source existant comme oracle de vérité. Elle a considéré le `+ 1` de `joursDeRetard()` (et le commentaire *« jour du retour inclus »*) comme une règle attendue et a écrit des assertions qui confirmaient l'implémentation buggée au lieu de détecter l'anomalie.

## MED-202 - Mesurer la force des tests

| | Avant | Après |
|---|---|---|
| Couverture de lignes | 74 % (90/122) — `emprunt` : 93 %, `penalite` : 93 % | 74 % (90/122) — `emprunt` : 93 %, `penalite` : 93 % |
| Score de mutation | 71 % (35/49) — `emprunt` : 93 % (14/15), `penalite` : 95 % (18/19) | 73 % (36/49) — `emprunt` : 100 % (15/15), `penalite` : 95 % (18/19) |

**Mutants survivants**

| Classe, ligne | Mutant | Tué par quel test, ou pourquoi il ne peut pas l'être |
|---|---|---|
| `EmpruntRepositoryEnMemoire.java`, ligne 29 | `replaced boolean return with true for lambda$nombreEmpruntsEnCours$0` (`emprunt.adherent().numero().equals(numeroAdherent)`) | **Tué** par `EmpruntRepositoryEnMemoireTest#nombreEmpruntsEnCours_ne_compte_que_les_emprunts_de_l_adherent_demande` en enregistrant des emprunts pour deux adhérents distincts (`A-0042` et `A-0051`) et en vérifiant que seul celui de l'adhérent ciblé est compté. |
| `CalculateurPenalites.java`, ligne 28 | `changed conditional boundary` (`<=` remplacé par `<` dans `if (joursFacturables <= 0)`) | **Impossible à tuer (mutant équivalent)** : lorsque `joursFacturables == 0` (cas limite à 3 jours de retard), la branche mutée calcule `tarif * 0`, ce qui retourne `0.00 €`, exactement comme le `return AUCUNE_PENALITE` de la branche originale. |

**Test proposé par l'IA, modifié ou rejeté :**
- **Rejeté :** un test proposé par l'IA pour tuer le mutant de `CalculateurPenalites` ligne 28 en testant un retour à `RETOUR_PREVU.plusDays(3)`. Ce test était redondant avec `cas_mme_lefevre_3_jours_de_retard_dans_la_tolerance_aucune_penalite` (qui teste déjà exactement 3 jours de retard) et incapable de tuer un mutant équivalent.
- **Modifié / complété :** pour `EmpruntRepositoryEnMemoire`, un premier test ne vérifiant que `estEmprunte` sur un dépôt vide puis avec un seul emprunt n'avait pas tué le mutant de la ligne 29 ; il a fallu ajouter un test avec plusieurs adhérents distincts dans le dépôt pour discriminer le prédicat `filter(...)`.

**Mutants survivants**

| Classe, ligne | Mutant | Tué par quel test, ou pourquoi il ne peut pas l'être |
|---|---|---|
| | | |

**Test proposé par l'IA, modifié ou rejeté :**

## MED-203 - Les réservations

**Cas listés sans IA**

| Règle | Cas | Type (nominal, limite, erreur) |
|---|---|---|
| R1 | Réserver un document déjà emprunté | Nominal |
| R1 | Réserver un document disponible en rayon (`ReservationRefuseeException`) | Erreur |
| R2 | Réserver deux fois le même document alors qu'une réservation est en cours | Erreur |
| R2 | Réserver à nouveau un document après expiration de sa réservation précédente | Limite |
| R3 | Plafond de 3 réservations en cours pour un adulte ou un étudiant | Limite / Erreur |
| R3 | Plafond de 1 réservation en cours pour un enfant | Limite / Erreur |
| R3 | Une réservation `EXPIREE` ne compte plus dans le quota actif | Limite |
| R4 | Une réservation acceptée est `EN_ATTENTE` avec `dateLimiteRetrait == null` | Nominal |
| R5 | Au retour du document, seule la plus ancienne réservation en attente passe `DISPONIBLE` | Nominal |
| R6 | `dateLimiteRetrait = retour + 3 jours` sur un jour ouvré | Nominal |
| R6 | `dateLimiteRetrait` tombant un dimanche ou un lundi est reportée au mardi | Limite |
| R7 | Retour d'un document sans réservation en attente retourne `Optional.empty()` | Nominal |
| R8 | Réservation encore valable le jour de sa `dateLimiteRetrait` incluse, expirée le lendemain | Limite / Nominal |
| R9 | À l'expiration, la réservation suivante passe `DISPONIBLE` (`dateExpiration + 3 jours` + report mardi) | Nominal / Limite |
| R1–R9 | Scénario complet de la spécification (*Les Misérables* : Dupont, Petit, Leroy) | Nominal |

**Comparaison avec les tests générés par l'IA**
- Trouvés par l'IA, pas par moi : test distinct de la mise à disposition d'une deuxième réservation uniquement à l'expiration de la première (`R9` isolé en plus du scénario complet) et vérification explicite de l'absence de passage au 2e réservataire si aucune réservation suivante n'existe après expiration.
- Trouvés par moi, pas par l'IA : réutilisation du quota et possibilité de re-réserver le même document après le passage au statut `EXPIREE` (`R2` et `R3` aux limites).
- Règles supposées par l'IA, absentes de la spécification : l'IA a inventé une interdiction empêchant l'emprunteur actuel d'un document de le réserver lui-même, ainsi qu'un refus automatique si le document est en statut `DISPONIBLE` (hors périmètre v1). Ces règles non spécifiées ont été retirées.

**Décisions validées par Nadia**

| Question posée | Réponse de Nadia |
|---|---|
| Une réservation `EXPIREE` compte-t-elle encore comme « en cours » pour le doublon (R2) et le quota (R3) ? | Non : seules les réservations `EN_ATTENTE` et `DISPONIBLE` sont en cours ; une fois expirée, elle libère le quota et permet de re-réserver. |
| L'emprunteur actuel d'un document peut-il le réserver pour lui-même ? | Aucune restriction dans la v1 : R1 vérifie uniquement que le document est actuellement emprunté. |
| En cas de deux réservations créées le même jour (`LocalDate`), comment départager la plus ancienne (R4/R5) ? | Par ordre chronologique d'enregistrement dans le dépôt (tri stable sur `dateReservation`). |

## MED-204 - Quality gate de mutation

- Score mesuré : **97 %** (`73/75` mutants tués, `0` non couvert)
- Seuil choisi, et pourquoi : **85 %** (`<mutationThreshold>85</mutationThreshold>` dans `pom.xml`). Ni 0 % (qui n'empêcherait aucune régression), ni 100 % (impossible à tenir à cause des mutants équivalents comme `<=` → `<` dans `CalculateurPenalites`, et trop rigide lors de l'ajout de nouvelles fonctionnalités). 85 % laisse une marge saine de 12 points sous le score actuel tout en bloquant immédiatement toute PR qui supprime des assertions métier clés.
- Score de la Pull Request de preuve : *(à compléter avec le % affiché dans les logs du job `mutation` en échec après suppression des `assertEquals` de `ServiceReservationTest`)*

## MED-205 (bonus) - Revue par Copilot

- Sans instructions, Copilot a trouvé / manqué :
- Avec instructions, Copilot a trouvé / manqué :
- Deux revues de la même Pull Request donnent-elles les mêmes remarques ?
- Une approbation de Copilot doit-elle compter pour merger ? Ma position :