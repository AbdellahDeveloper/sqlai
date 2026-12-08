// Bouton "Run" dans la marge (gutter) de l'éditeur, devant la première ligne de chaque instruction.
// Exécuté une seule fois par SqlRunGutter.java. Les numéros de lignes viennent de Java
// (SqlStatementSplitter) : ce script ne fait qu'afficher les boutons et signaler les clics.
(function () {
    if (window.__sqlRunGutterRegistered) return;
    window.__sqlRunGutterRegistered = true;
    window.sqlRunBridge = {
        run: function (line) { alert('sqlrun:run:' + line); },
        refresh: function () { alert('sqlrun:refresh'); }
    };

    // Lignes qui portent un bouton Run, ex. [2, 11, 16]
    window.sqlRunLines = [];
    var decorationIds = [];

    // 1. Style du bouton : un petit triangle vert (CSS pur, pas d'image)
    var style = document.createElement('style');
    style.textContent =
        '.sql-run-glyph { cursor: pointer; }' +
        '.sql-run-glyph::before { content: ""; display: block; margin: 5px 0 0 5px;' +
        '  border-style: solid; border-width: 5px 0 5px 9px;' +
        '  border-color: transparent transparent transparent #3fb950; }' +
        '.sql-run-glyph:hover::before { border-left-color: #7ee787; }';
    document.head.appendChild(style);

    // 2. Active la marge à gauche des numéros de ligne
    editorView.updateOptions({ glyphMargin: true });

    // 3. Java appelle cette fonction avec la liste des lignes de début d'instruction
    window.setRunLines = function (lines) {
        window.sqlRunLines = lines;
        var decorations = lines.map(function (line) {
            return {
                range: new monaco.Range(line, 1, line, 1),
                options: {
                    glyphMarginClassName: 'sql-run-glyph',
                    glyphMarginHoverMessage: { value: 'Run this statement' }
                }
            };
        });
        decorationIds = editorView.deltaDecorations(decorationIds, decorations);
    };

    // 4. Clic dans la marge -> on prévient Java (seulement si la ligne a un bouton)
    editorView.onMouseDown(function (e) {
        if (e.target.type === monaco.editor.MouseTargetType.GUTTER_GLYPH_MARGIN && e.target.position) {
            var line = e.target.position.lineNumber;
            if (window.sqlRunLines.indexOf(line) >= 0) {
                sqlRunBridge.run(line);
            }
        }
    });

    // 5. Quand le texte change, on demande à Java de recalculer les lignes (après 250 ms sans frappe)
    var timer = null;
    editorView.onDidChangeModelContent(function () {
        clearTimeout(timer);
        timer = setTimeout(function () { sqlRunBridge.refresh(); }, 250);
    });

    // Premier calcul
    sqlRunBridge.refresh();
})();
