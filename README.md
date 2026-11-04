# Éditeur SQL intelligent (Client JDBC)

## Le concept
Une application de desktop qui permet d'écrire, exécuter et comprendre des requêtes de base de données, avec un assistant IA (Agentic Harness) intégré qui aide à les créer et à les manipuler sécurisément.

## Usage

```powershell
mvn compile exec:java
```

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
