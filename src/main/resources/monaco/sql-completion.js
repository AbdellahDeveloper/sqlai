// Autocomplétion SQL pour Monaco.
// Ce script est exécuté UNE fois dans la WebView par SqlCompletionProvider.java.
(function () {
    if (window.__sqlCompletionRegistered) return;
    window.__sqlCompletionRegistered = true;

    // Schéma : { "employees": ["id", "name", ...], "departments": [...] }
    // Rempli côté Java (SqlCompletionProvider.setSchema). Vide au départ.
    window.sqlSchema = window.sqlSchema || {};

    // Bases de données : { "shop": ["products", "orders"], "hr": ["employees"] }
    // Rempli côté Java (ex. window.sqlDatabases = {...}). Vide au départ.
    window.sqlDatabases = window.sqlDatabases || {};

    // Mots-clés communs à PostgreSQL et MySQL (8.0+)
    var KEYWORDS = [
        // Requêtes
        'SELECT', 'FROM', 'WHERE', 'DISTINCT', 'AS', 'GROUP BY', 'HAVING', 'ORDER BY',
        'ASC', 'DESC', 'LIMIT', 'OFFSET',

        // Jointures
        'JOIN', 'INNER JOIN', 'LEFT JOIN', 'RIGHT JOIN', 'LEFT OUTER JOIN', 'RIGHT OUTER JOIN',
        'CROSS JOIN', 'NATURAL JOIN', 'ON', 'USING',

        // Opérateurs et conditions
        'AND', 'OR', 'NOT', 'NULL', 'IS NULL', 'IS NOT NULL', 'LIKE', 'IN', 'NOT IN',
        'BETWEEN', 'EXISTS', 'NOT EXISTS', 'ANY', 'ALL', 'SOME', 'TRUE', 'FALSE',

        // Ensembles
        'UNION', 'UNION ALL', 'INTERSECT', 'EXCEPT',

        // CASE
        'CASE', 'WHEN', 'THEN', 'ELSE', 'END',

        // Modification des données
        'INSERT INTO', 'VALUES', 'UPDATE', 'SET', 'DELETE FROM', 'TRUNCATE TABLE',

        // Définition du schéma
        'CREATE TABLE', 'DROP TABLE', 'ALTER TABLE', 'ADD COLUMN', 'DROP COLUMN',
        'RENAME TO', 'CREATE INDEX', 'DROP INDEX', 'CREATE VIEW', 'DROP VIEW',
        'IF EXISTS', 'IF NOT EXISTS',

        // Contraintes
        'PRIMARY KEY', 'FOREIGN KEY', 'REFERENCES', 'UNIQUE', 'CHECK', 'DEFAULT',
        'NOT NULL', 'CONSTRAINT', 'CASCADE', 'ON DELETE', 'ON UPDATE',

        // Types
        'INT', 'INTEGER', 'SMALLINT', 'BIGINT', 'DECIMAL', 'NUMERIC', 'FLOAT',
        'CHAR', 'VARCHAR', 'TEXT', 'DATE', 'TIME', 'TIMESTAMP', 'BOOLEAN',

        // CTE et fonctions de fenêtrage
        'WITH', 'RECURSIVE', 'OVER', 'PARTITION BY', 'ROW_NUMBER', 'RANK', 'DENSE_RANK',
        'LAG', 'LEAD',

        // Fonctions d'agrégation
        'COUNT', 'SUM', 'AVG', 'MIN', 'MAX',

        // Fonctions courantes
        'COALESCE', 'NULLIF', 'CAST', 'UPPER', 'LOWER', 'LENGTH', 'TRIM', 'SUBSTRING',
        'CONCAT', 'REPLACE', 'ROUND', 'ABS', 'CEIL', 'FLOOR', 'POWER', 'MOD',
        'NOW', 'CURRENT_DATE', 'CURRENT_TIMESTAMP', 'EXTRACT',

        // Transactions
        'BEGIN', 'COMMIT', 'ROLLBACK', 'SAVEPOINT'
    ];

    // Retrouve les tables citées dans la requête : alias -> nom de table
    // ex. "FROM employees e LEFT JOIN departments d" => { e: "employees", d: "departments" }
    function findAliases(text) {
        var map = {};
        var re = /\b(?:FROM|JOIN)\s+([A-Za-z_][\w]*)(?:\s+(?:AS\s+)?([A-Za-z_][\w]*))?/gi;
        var m;
        while ((m = re.exec(text)) !== null) {
            var table = m[1];
            map[table.toLowerCase()] = table;
            if (m[2] && !/^(WHERE|ON|JOIN|INNER|LEFT|RIGHT|GROUP|ORDER|LIMIT|SET|HAVING|UNION)$/i.test(m[2])) {
                map[m[2].toLowerCase()] = table;
            }
        }
        return map;
    }

    // Colonnes d'une table (insensible à la casse)
    function columnsOf(tableName) {
        for (var t in window.sqlSchema) {
            if (t.toLowerCase() === tableName.toLowerCase()) return window.sqlSchema[t];
        }
        return [];
    }

    // Nom exact d'une base de données (insensible à la casse), ou null
    function findDatabase(name) {
        for (var d in window.sqlDatabases) {
            if (d.toLowerCase() === name.toLowerCase()) return d;
        }
        return null;
    }

    monaco.languages.registerCompletionItemProvider('sql', {
        triggerCharacters: ['.'],

        provideCompletionItems: function (model, position) {
            var word = model.getWordUntilPosition(position);
            var range = {
                startLineNumber: position.lineNumber, endLineNumber: position.lineNumber,
                startColumn: word.startColumn, endColumn: word.endColumn
            };
            var K = monaco.languages.CompletionItemKind;
            var suggestions = [];

            // Texte de la ligne avant le curseur
            var before = model.getValueInRange({
                startLineNumber: position.lineNumber, startColumn: 1,
                endLineNumber: position.lineNumber, endColumn: word.startColumn
            });

            // Cas 1 : "xxx." -> tables d'une base OU colonnes d'une table/alias
            var dot = /([A-Za-z_][\w]*)\.$/.exec(before);
            if (dot) {
                // 1a : "base." -> tables de cette base
                var db = findDatabase(dot[1]);
                if (db) {
                    window.sqlDatabases[db].forEach(function (t) {
                        suggestions.push({
                            label: t, kind: K.Class, insertText: t, range: range,
                            detail: 'table (' + db + ')'
                        });
                    });
                    return { suggestions: suggestions };
                }

                // 1b : "alias." ou "table." -> colonnes de cette table
                var aliases = findAliases(model.getValue());
                var table = aliases[dot[1].toLowerCase()] || dot[1];
                columnsOf(table).forEach(function (c) {
                    suggestions.push({ label: c, kind: K.Field, insertText: c, range: range, detail: table });
                });
                return { suggestions: suggestions };
            }

            // Cas 2 : sinon, bases + tables + colonnes + mots-clés

            // Bases de données (en tête de liste)
            Object.keys(window.sqlDatabases).forEach(function (d) {
                suggestions.push({
                    label: d, kind: K.Module, insertText: d, range: range,
                    detail: 'base de données', sortText: '0' + d
                });
            });

            // Tables de la base courante
            Object.keys(window.sqlSchema).forEach(function (t) {
                suggestions.push({
                    label: t, kind: K.Class, insertText: t, range: range,
                    detail: 'table', sortText: '1' + t
                });
            });

            // Colonnes (sans doublons)
            var seen = {};
            Object.keys(window.sqlSchema).forEach(function (t) {
                window.sqlSchema[t].forEach(function (c) {
                    if (seen[c]) return;
                    seen[c] = true;
                    suggestions.push({
                        label: c, kind: K.Field, insertText: c, range: range,
                        detail: 'colonne', sortText: '2' + c
                    });
                });
            });

            // Mots-clés SQL
            KEYWORDS.forEach(function (k) {
                suggestions.push({
                    label: k, kind: K.Keyword, insertText: k, range: range,
                    sortText: '3' + k
                });
            });

            return { suggestions: suggestions };
        }
    });
})();