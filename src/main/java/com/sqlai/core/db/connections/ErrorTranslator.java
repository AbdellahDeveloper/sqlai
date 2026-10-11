package main.java.com.sqlai.core.db.connections

import java.sql.SQLException;
import java.util.Map;

public final class ErrorTranslator {

    private static final Map<Integer, String> MYSQL_CODES = Map.of(
            1049, "La base demandée n'existe pas.",
            1146, "Table introuvable.",
            1142, "Droit refusé : ce compte n'a pas la permission d'exécuter cette opération."
    );
    
    private static final Map<String, String> SQLSTATE_CLASSES = Map.of(
            "08", "Impossible de joindre le serveur. Vérifie qu'il est démarré, ainsi que l'adresse et le port.",
            "28", "Utilisateur ou mot de passe incorrect.",
            "23", "Une contrainte est violée (doublon ou référence manquante).",
            "42", "Erreur de syntaxe SQL ou droit insuffisant :"
    );

    private ErrorTranslator() { }

    public static String explain(SQLException e) {
        String perCode = MYSQL_CODES.get(e.getErrorCode());
        if (perCode != null) return perCode;

        String classSql = classSqlState(e.getSQLState());
        String perClass = SQLSTATE_CLASSES.get(classSql);
        if (perClass != null) {
            return classSql.equals("42") ? perClass + " " + e.getMessage() : perClass;
        }

        return "Erreur SQL : " + e.getMessage();
    }

    private static String classSqlState(String sqlState) {
        return (sqlState == null || sqlState.length() < 2) ? "" : sqlState.substring(0, 2);
    }
}
