package main.java.com.sqlai.core.db.connections;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public final class ErrorTranslator {
    private ErrorTranslator() { }

    private static final Map<String, String> DB_ERRORS = new HashMap<>(Map.of(
            "1049", "La base demandée n'existe pas",
            "1146", "Table introuvable",
            "1142", "Droit Refusé : Ce compte n'a pas le droit d'exécuter cette opération",
            "08", "Impossible de joindre le serveur. Vérifie qu'il est démarré, ainsi que l'adresse et le port",
            "28", "Utilisateur ou mot de passe incorrect.",
            "23", "Une contrainte est violée (doublon ou référence manquante).",
            "42", "Erreur de syntaxe SQL ou droit insuffisant : "
    ));

    private static String processSQLState(String SQLState) {
        if (SQLState == null) return "";
        return SQLState.substring(0, 2);
    }

    public static String expliquer(SQLException e) {
        String errorCode = Integer.toString(e.getErrorCode());
        String sqlState = processSQLState(e.getSQLState());
        String msg = e.getMessage();

        if (DB_ERRORS.containsKey(errorCode)) {
            return DB_ERRORS.get(errorCode);
        } else if (!sqlState.equals("42") && DB_ERRORS.containsKey(sqlState)) {
            return DB_ERRORS.get(sqlState);
        } else {
            return DB_ERRORS.get("42") + msg;
        }
    }
}
