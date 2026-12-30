<p align="center">
  <img src="src/main/resources/icons/sqlai-128.png" width="88" alt="Logo de SQLAI">
</p>

# SQLAI

SQLAI est un client de bureau pour **MySQL et PostgreSQL**. Vous pouvez explorer un schéma, écrire et exécuter du SQL, puis consulter ou exporter les résultats. L’assistant IA peut aussi expliquer une requête ou proposer des changements dans vos scripts.

[Installation](#installation) · [Première requête](#première-requête) · [Exploration des données](#exploration-des-données) · [Assistant IA](#assistant-ia) · [Développement](#développement)

![Espace de travail de SQLAI avec le schéma à gauche, les ajouts proposés dans user_accounts.sql au centre et la conversation à droite](docs/images/atelier.png)

*Dans cet exemple, l’assistant propose un fichier de création de comptes. L’éditeur affiche en vert les lignes à examiner.*

## Installation

### Version portable pour Windows x64

Si une archive `SQLAI-windows-x64.zip` est disponible dans les [versions publiées](https://github.com/AbdellahDeveloper/sqlai/releases), extrayez tout son contenu, puis lancez `SQLAI\SQLAI.exe`. L’archive inclut Java.

### Depuis les sources

Installez un **JDK 26** et **Maven**. Vérifiez avec `mvn -version` que Maven utilise bien Java 26, puis lancez les commandes suivantes dans un terminal.

```sh
git clone https://github.com/AbdellahDeveloper/sqlai.git
cd sqlai
mvn compile exec:java
```

Au premier démarrage, choisissez **Connect New Database**. Par la suite, vous pourrez rouvrir un projet depuis **Previous Projects**.

![Accueil de SQLAI avec deux exemples de projets locaux, Boutique et Catalogue](docs/images/projets.png)

## Première requête

Si vous avez déjà une base, utilisez vos paramètres de connexion. Pour reproduire l’exemple ci-dessous, démarrez le service MySQL fourni dans le dépôt. Docker Compose est nécessaire uniquement pour cette démonstration.

```sh
docker compose up -d mysql
docker compose ps
```

Attendez que le service MySQL indique `healthy`. À la première création du volume, [docker/init.sql](docker/init.sql) crée et remplit les tables de `sqlai_db`.

| Champ | MySQL de démonstration | PostgreSQL local |
| --- | --- | --- |
| Project Name | Boutique | Catalogue |
| DB Type | MySQL | PostgreSQL |
| Server Host | `localhost` | `localhost` |
| Port | `3306` | `5432` |
| Username | `sqlai` | `sqlai` |
| Password | `sqlai` | `sqlai` |

Le service PostgreSQL se lance séparément avec `docker compose up -d postgres`. Il crée la base `sqlai_db` sans les tables de démonstration MySQL. Les identifiants du [fichier Compose](docker-compose.yml) sont destinés aux essais locaux.

1. Dans **Connect New Database**, sélectionnez **Host** et renseignez les champs de la colonne MySQL.
2. Cliquez sur **Test Connection**, puis sur **Submit**.
3. Ouvrez **File → New SQL Script**, collez la requête suivante et appuyez sur **F5**.

<p align="center">
  <img src="docs/images/connexion.png" width="570" alt="Formulaire de connexion au serveur MySQL local sur le port 3306">
</p>

### Combien de personnes travaillent dans chaque service ?

```sql
SELECT d.name AS service,
       d.location AS ville,
       COUNT(*) AS effectif,
       SUM(e.salary) AS masse_salariale
FROM sqlai_db.departments AS d
JOIN sqlai_db.employees AS e ON e.department_id = d.id
GROUP BY d.id, d.name, d.location
ORDER BY masse_salariale DESC;
```

Avec les données initiales, vous obtenez **cinq lignes**. Le service Engineering arrive en tête avec deux salariés et une masse salariale de 177 000. La jointure interne exclut les services sans salarié.

![Résultat attendu de la requête avec les cinq services classés par masse salariale](docs/images/resultat.png)

Pour arrêter les services en conservant les données, exécutez `docker compose down` dans le dossier du dépôt.

## Exploration des données

<table>
<tr>
<td width="36%"><img src="docs/images/navigateur.png" alt="Colonnes de la table books et dossiers de scripts dans Navigator"></td>
<td valign="top">

### Parcourir le schéma

Dans **Navigator → Database**, développez une table pour consulter ses colonnes, ses clés étrangères, ses index et ses contraintes. Le filtre permet de retrouver une table ou une vue par son nom.

### Organiser les scripts

Dans **SQL Scripts**, regroupez les fichiers par dossier. Vous pouvez garder plusieurs scripts ouverts dans l’éditeur et exécuter uniquement la sélection avec **Ctrl + Entrée**.

Pour changer de base dans la session, choisissez **Database → Switch Database**.

</td>
</tr>
</table>

### Écrire et exécuter du SQL

L’éditeur suggère les noms des objets du schéma pendant la saisie. Après une modification de structure, utilisez **Database → Refresh Schema** pour actualiser les suggestions.

![Suggestions de noms de tables pendant la saisie d’une clause FROM](docs/images/completion.png)

| Action | Raccourci Windows et Linux |
| --- | --- |
| Créer un script | `Ctrl + N` |
| Enregistrer le script | `Ctrl + S` |
| Exécuter le script | `F5` |
| Exécuter la sélection | `Ctrl + Entrée` |
| Arrêter la requête | `Maj + F5` |
| Afficher le plan d’exécution | `Ctrl + Maj + E` |
| Consulter l’historique | `Ctrl + Alt + H` |

### Consulter et modifier une table

Ouvrez une table dans **Table View** pour filtrer les lignes, parcourir les pages ou modifier les cellules. Vérifiez les changements avant de cliquer sur **Save**. **Cancel** abandonne les modifications en attente. Les résultats affichés dans l’onglet **Result** de l’éditeur sont en lecture seule.

![Table produit ouverte dans la grille avec les commandes de filtrage, de pagination et d’export](docs/images/table.png)

<details>
<summary>Voir les modes Chart et Record avec les données de démonstration</summary>

Dans **Chart**, choisissez une catégorie pour l’axe horizontal et une colonne numérique pour l’axe vertical. Cet exemple compare les effectifs par service.

![Histogramme des effectifs des cinq services](docs/images/graphique.png)

Dans **Record**, parcourez les lignes une par une pour lire le nom, le type et la valeur de chaque colonne.

![Fiche du service Engineering avec ses quatre champs](docs/images/fiche.png)

</details>

### Exporter des résultats

Dans **Export data**, choisissez **CSV** pour un tableur, **JSON** pour une application ou **SQL INSERT** pour obtenir des instructions d’insertion. Vérifiez les lignes chargées et les filtres actifs avant l’export.

![Menu Export data ouvert sur les trois formats disponibles](docs/images/export.png)

## Assistant IA

Le menu **AI** permet de préparer une demande à partir de la sélection, d’une erreur SQL ou d’un plan d’exécution. Pour essayer l’assistant, sélectionnez la requête de démonstration, choisissez **AI → Explain Selected SQL** et complétez la demande.

> Comment inclure les services sans salarié et afficher zéro pour leur effectif et leur masse salariale ?

### Examiner les propositions

Pour un fichier, examinez les lignes ajoutées ou supprimées dans l’éditeur. **Accept** applique la proposition au script et **Reject** l’écarte. L’exécution du SQL constitue une opération distincte.

![Commandes pour accepter ou refuser la création de user_accounts.sql](docs/images/revision.png)

Lorsqu’une action nécessite votre accord, vérifiez la base ciblée et la clause `WHERE` avant de répondre. Dans cet exemple, l’utilisateur refuse une suppression et l’assistant confirme son annulation.

| Demande d’autorisation | Après le refus |
| --- | --- |
| ![Demande de validation d’une instruction DELETE avec les boutons Approve once et Reject](docs/images/approbation.png) | ![Conversation indiquant que la suppression a été refusée](docs/images/refus.png) |

### Choisir un modèle

Ouvrez **AI → Open AI Settings → Models**. Au premier lancement, SQLAI propose **DeepSeek V4.1 Flash via FreePI** avec un quota partagé. Si vous avez défini un modèle personnel par défaut, il reste prioritaire.

![Liste des modèles et bouton d’import Ollama dans les paramètres de l’assistant](docs/images/modeles.png)

Pour utiliser un modèle local, installez [Ollama](https://ollama.com/download), puis téléchargez un modèle.

```sh
ollama pull qwen3:4b
ollama list
```

Si le service est arrêté, lancez `ollama serve` dans un autre terminal. Dans **Models**, cliquez sur **Ollama**, puis sélectionnez le modèle importé dans la conversation. Par défaut, SQLAI contacte `http://localhost:11434`.

### Données transmises et identifiants

Avec le modèle intégré, FreePI reçoit les messages et les résultats des outils transmis au modèle. Pour évaluer les risques, Cloudflare Clef Flash peut recevoir les requêtes SQL après un masquage partiel des valeurs. Utilisez des données de test sans informations confidentielles. Même avec Ollama, les contrôles de risque et la recherche web peuvent contacter des services externes.

<details>
<summary>Afficher les paramètres de contrôle SQL et de recherche web</summary>

**SQL risk** permet de configurer le compte et le jeton Cloudflare.

![Paramètres Cloudflare de contrôle des risques SQL](docs/images/risque.png)

**Web search** permet de choisir le moteur de recherche. Relisez la demande avant de l’envoyer.

![Sélection du moteur de recherche web dans les paramètres](docs/images/recherche.png)

</details>

Pour utiliser vos propres identifiants depuis les sources, créez un fichier `.env` à la racine du dépôt. Les paramètres Cloudflare personnels enregistrés dans l’interface restent prioritaires.

```dotenv
FREEPI_API_KEY=
CLOUDFLARE_ACCOUNT_ID=
CLOUDFLARE_API_TOKEN=
```

**Ne placez aucune clé personnelle dans `src/main/resources/sqlai-demo.properties`.** Son contenu est lisible dans les sources, le JAR et l’archive Windows. Le profil `mvn -Pshared-demo clean package` intègre les valeurs du fichier `.env` dans `target/demo/sqlai-shared-demo.jar`. Réservez cette commande à des identifiants destinés au partage.

## Développement

L’interface utilise JavaFX, MonacoFX pour l’éditeur et TerminalFX pour le terminal. Les pilotes JDBC assurent les connexions à MySQL et PostgreSQL. SQLAI conserve les projets localement avec SQLite et utilise LangChain4j pour l’assistant.

| Répertoire | Contenu |
| --- | --- |
| [core/db](src/main/java/com/sqlai/core/db) | Connexions, métadonnées et transactions |
| [core/project](src/main/java/com/sqlai/core/project) | Stockage local et gestion des projets |
| [core/ui](src/main/java/com/sqlai/core/ui) | Contrôleurs, éditeur, explorateur et vues des données |
| [harness](src/main/java/com/sqlai/harness) | Modèles, outils et autorisations de l’assistant |
| [resources/fxml](src/main/resources/fxml) | Interfaces JavaFX |
| [test](src/test) | Tests JUnit |

### Lancer les tests

```sh
mvn clean test
```

Sous Linux sans écran, utilisez `xvfb-run -a mvn -B clean test` comme dans le [workflow CI](.github/workflows/ci.yml).
