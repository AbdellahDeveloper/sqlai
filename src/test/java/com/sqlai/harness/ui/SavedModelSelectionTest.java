package com.sqlai.harness.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

class SavedModelSelectionTest {
    @Test
    void retainsCheckedIdsAcrossSearchAndReload() {
        var selection = new SavedModelSelection();
        var first = ModelConfig.builder().name("Primary").modelId("alpha").provider(ModelProviderType.OPENAI).build();
        var second = ModelConfig.builder().name("Backup").modelId("beta").provider(ModelProviderType.OLLAMA).build();
        var third = second.toBuilder().id("third").name("Other").modelId("gamma").build();
        selection.replace(List.of(first, second, third));
        selection.search("  PRIMARY ");
        selection.selectVisible();
        selection.search("beta");
        selection.selectVisible();
        selection.search("OLLAMA");
        assertEquals(List.of(second, third), selection.visible());
        assertEquals(List.of(first, second), selection.selected());
        selection.replace(List.of(first.toBuilder().build(), third));
        assertEquals(1, selection.checkedIds().size());
        assertTrue(selection.checkedProperty(first).get());
        selection.clear();
        assertTrue(selection.selected().isEmpty());
    }
}
