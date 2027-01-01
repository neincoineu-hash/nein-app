package eu.neincoin.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public final class LanguageStoreTest {
    @Test public void everyLabelHasOneCompleteTranslationRow() throws Exception {
        Field tableField = LanguageStore.class.getDeclaredField("TEXT");
        tableField.setAccessible(true);
        String[][] table = (String[][]) tableField.get(null);
        Set<Integer> labels = new HashSet<>();

        for (Field field : LanguageStore.class.getDeclaredFields()) {
            if (field.getType() != int.class || !Modifier.isStatic(field.getModifiers())
                    || !Modifier.isFinal(field.getModifiers())) continue;
            int label = field.getInt(null);
            assertTrue(field.getName() + " points outside TEXT", label >= 0 && label < table.length);
            assertTrue(field.getName() + " reuses another label", labels.add(label));
        }

        assertEquals(table.length, labels.size());
        for (int label = 0; label < table.length; label++) {
            assertEquals("Translation count at " + label, 4, table[label].length);
            for (String translation : table[label]) {
                assertFalse("Empty translation at " + label, translation.trim().isEmpty());
            }
        }
    }
}
