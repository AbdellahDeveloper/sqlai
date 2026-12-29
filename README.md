# Éditeur SQL intelligent (Client JDBC)

## Le concept
Une application de desktop qui permet d'écrire, exécuter et comprendre des requêtes de base de données, avec un assistant IA (Agentic Harness) intégré qui aide à les créer et à les manipuler sécurisément.

## Usage

```powershell
mvn compile exec:java
```

## Version portable Windows x64

La compilation Windows se lance uniquement à la demande.

1. Dans **Actions → Windows ZIP → Run workflow**, choisissez la branche à distribuer, puis cliquez sur **Run workflow**.
2. Une fois la compilation terminée, ouvrez son résumé et téléchargez `SQLAI-windows-x64.zip` dans **Artifacts**.
3. Dans **Releases**, créez ou modifiez la release du même commit, joignez le ZIP tel quel et publiez la release.

Pour utiliser SQLAI, extrayez tout le dossier avant de lancer `SQLAI\SQLAI.exe`. Java est inclus.

Pour créer la même archive en local avec le JDK 26 et Maven, lancez `./package-windows.ps1` dans PowerShell. Le résultat se trouve dans `target/windows`. Pour une nouvelle compilation, choisissez un dossier vide avec `-Destination target/windows-2`.

## Ollama en local

1. Installez [Ollama](https://ollama.com/download) et lancez-le. Si le service est arrêté, utilisez `ollama serve`.
2. Téléchargez un modèle avec `ollama pull qwen3:4b` ou vérifiez vos modèles avec `ollama list`.
3. Dans **Agent settings → Models**, cliquez sur **Ollama**, puis sélectionnez le modèle importé dans la conversation.

Par défaut, SQLAI utilise `http://localhost:11434` sans clé. Pour un autre serveur, sélectionnez le fournisseur Ollama et renseignez son URL avant l’import. Les modèles téléchargés fonctionnent hors ligne. La recherche web et les contrôles Cloudflare configurés restent des services distincts qui peuvent contacter Internet.

## Essai de l’assistant IA

**DeepSeek V4.1 Flash - FreePI (Free)** est sélectionné au premier lancement, depuis les sources comme dans le ZIP Windows. Ce modèle intégré apparaît dans le sélecteur et dans **Agent settings → Models**. Un modèle personnel défini par défaut reste prioritaire. Le quota gratuit est partagé et peut être épuisé.

FreePI reçoit les messages et les résultats des outils transmis au modèle. Cloudflare Clef Flash reçoit les requêtes SQL pour évaluer leur risque après un masquage partiel des valeurs. Utilisez des données de test sans informations confidentielles.

Pour utiliser vos propres identifiants localement, configurez `FREEPI_API_KEY`, `CLOUDFLARE_ACCOUNT_ID` et `CLOUDFLARE_API_TOKEN` dans le fichier `.env` à la racine. Les identifiants Cloudflare personnels définis dans les paramètres restent prioritaires.

**Les identifiants de démonstration dans `src/main/resources/sqlai-demo.properties` sont lisibles dans les sources, le JAR et le ZIP Windows.** N’y placez aucune clé personnelle. Le profil facultatif `mvn -Pshared-demo clean package` remplace ces identifiants par ceux du fichier `.env` dans `target/demo/sqlai-shared-demo.jar`. Utilisez ce profil uniquement avec des clés destinées au partage.

## Methode de Travail
- Always pull before starting work
- Create branch for any feature
- Start working on the feature
- Commit & Push to the branch
- When finished, don't merge to the main branch! just create a pull request & i will review it and merge it

## Choix Technique

### UI
- **JavaFX**: UI Library
- **Ikonli (Font Awesome)**: Icon Library for JavaFX
- **MonacoFX**: Code Editor (support syntax highlighting and autocompletion)
- **TerminalFX**: Interactive terminal

### Logic
- **LangChain4j**: Création de l'Agentic Harness
- **HikariCP**: Création du Pool DB
- **JUnit**: Unit Testing

---

## Connection Wizard UI
- Select for DB Type (MySQL (Default), PostgreSQL)
- **(OR) Connections**:
  - Connection String Input
  - Connection Fields:
    - Hostname
    - Port
    - Username
    - Password (with no password option)
- Test Connection
- Submit / Cancel

---

## Main UI

### Topbar
- **File**
  - Open Script
  - Save Script / Save As
  - Exit
- **Edit**
  - Undo
  - Redo
  - Cut
  - Copy
  - Paste
  - Delete
  - Find
  - Preferences (if needed)
- **View**
  - Home UI Option
  - Panels (can be on/off)
- **Query**
  - Limit Rows
  - Reconnect to the server
  - Auto-Commit Transaction (True/False)
  - Commit Transaction
  - Rollback Transaction
  - Export Result
- **Database**
  - Server Status
  - Connect to DB
- **Help**
  - About

### Sidebar
- **Databases**
  - **Tables**
    - Columns
    - FKs
    - Indexes
    - Constraints
    - Triggers
  - **Views**
  - **SQL Scripts** (can be placed in Folders Tree)

### Code Editor UI (MonacoFX)
- Supports MySQL & PostgreSQL Syntax (Fully Extendable) with autocompletion
- Can Run a section of the script or the entire script

### Terminal (TerminalFX) & Log Tabs
- Everything in the log is printed in the logs with ability to filter on them:
  - From The Code Editor
  - From Database Connection Status
  - From Agent Harness

### Table UI with CRUD Operations
- Create, Read, Update & Delete operations
- Top Bar of Icons for creating new row / new column, etc.

### Full Agentic Harness Sidebar with LangChain4j
- Two Execution Modes: Plan, Act
- Create file: project.sqli in project folder
  - Conversations Table schema:
    - Created At, conversation_id, Title
  - Messages Table Schema:
    - id, Type(User, System, Assitant, Tool_Use), conversation_id(FK), Message, metadata:JSONB
  - Models Table Schema:
    - id, Model Name, model_id, api_url, api_key(encrypted)
**Harness:** Tools, Context Management, Guardrails, Agent Loop, Human in the loop
#### Tools
- Fetch Tables
- Fetch All SQL Files(names)
- Fetch SQL File Content
- Add SQL Code to Code Editor (Act)
- Run SQL Queries (Act)
- Run SQL File (Act)
  - Rating SQL Query(Normal, Dangerous) - Clef(Cloudflare)
- Write to File (Act)

#### Context Management 
- Compaction

#### Guardrails
- Number of consecutive tool calls

#### Agent Loop
Messages=[]
- while True
  - Request: Send Message to LLM
    - Response: Tool Call or text Response
      - If(token_consumed>10000) -> Summarize Conversation
---

## Test Database (Docker)

A ready-to-use MySQL database container is configured with sample tables (`departments`, `employees`, `customers`, `orders`, `order_items`), foreign keys, indexes, and seed data for testing the application.

### Connection Credentials

| Property | Value |
|---|---|
| **DB Type** | `MySQL` |
| **Hostname** | `localhost` |
| **Port** | `3306` |
| **Database** | `sqlai_db` |
| **Username** | `sqlai` *(or `root`)* |
| **Password** | `sqlai` *(or `rootpassword` for root)* |
| **Connection URL** | `mysql://localhost:3306/sqlai_db` |

### How to Run

- **Start the database** (in the background):
  ```bash
  docker compose up -d
  ```

- **Stop the database**:
  ```bash
  docker compose down
  ```

- **Reset database & re-seed data**:
  ```bash
  docker compose down -v
  docker compose up -d
  ```
