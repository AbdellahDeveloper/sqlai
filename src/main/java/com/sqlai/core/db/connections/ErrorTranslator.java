package com.isoi.sqlstudio.db;

import java.sql.SQLException;

public final class ErrorTranslator {

    private ErrorTranslator() { }

    public static String expliquer(SQLException e) {

        String msg = "";
        switch (e.getErrorCode()) {
            case 1049:
                msg = "From ErrorTranslator - La base demandée n'existe pas!";
                break;
            case 1146:
                msg = "From ErrorTranslator - Table introuvable!";
                break;
            case 1142:
                msg = "From ErrorTranslator - Droit Refusé : Ce compte n'a pas le droit d'exécuter cette opération!";
                break;
        }

        if (!msg.isEmpty()) return msg;

        String sqlState = e.getSQLState();

        if (sqlState.length() < 2) return "From ErrorTranslator - Error SQL :" + e.getMessage();

        switch (e.getSQLState().substring(0, 2)) {
            case "08":
                msg = "From ErrorTranslator - Impossible de joindre le serveur. Vérifie qu'il est démarré, ainsi que l'adresse et le port.";
                break;
            case "28":
                msg = "From ErrorTranslator - Utilisateur ou mot de passe incorrect.";
                break;
            case "23":
                msg = "From ErrorTranslator - Une contrainte est violée (doublon ou référence manquante).";
                break;
            case "42":
                msg = "From ErrorTranslator - Erreur de syntaxe SQL ou droit insuffisant : " + e.getMessage();
                break;
            default:
                msg = "Cas magique: merci de signaler ce cas afin de pouvoir le résoudre";
                break;
        }

        return msg;
    }
}
