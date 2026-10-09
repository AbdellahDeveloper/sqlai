package main.java.com.sqlai.core.db.connections

import java.sql.SQLException;
import java.util.Map;

public final class ErrorTranslator {

    private static final Map<Integer, String> CODES_MYSQL = Map.of(
            1049, "La base demandée n'existe pas.",
            1146, "Table introuvable.",
            1142, "Droit refusé : ce compte n'a pas la permission d'exécuter cette opération."
    );
    
    private static final Map<String, String> CLASSES_SQLSTATE = Map.of(
            "08", "Impossible de joindre le serveur. Vérifie qu'il est démarré, ainsi que l'adresse et le port.",
            "28", "Utilisateur ou mot de passe incorrect.",
            "23", "Une contrainte est violée (doublon ou référence manquante).",
            "42", "Erreur de syntaxe SQL ou droit insuffisant :"
    );

    private ErrorTranslator() { }

    public static String expliquer(SQLException e) {
        String parCode = CODES_MYSQL.get(e.getErrorCode());
        if (parCode != null) return parCode;

        String classe = classeSqlState(e.getSQLState());
        String parClasse = CLASSES_SQLSTATE.get(classe);
        if (parClasse != null) {
            return classe.equals("42") ? parClasse + " " + e.getMessage() : parClasse;
        }

        return "Erreur SQL : " + e.getMessage();
    }

    private static String classeSqlState(String sqlState) {
        return (sqlState == null || sqlState.length() < 2) ? "" : sqlState.substring(0, 2);
    }
}
