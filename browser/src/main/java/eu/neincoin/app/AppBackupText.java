package eu.neincoin.app;

import android.content.Context;

import java.util.HashMap;
import java.util.Map;

final class AppBackupText {
    static final String TITLE = "title";
    static final String WARNING = "warning";
    static final String EXPORT = "export";
    static final String RESTORE = "restore";
    static final String VALIDATE = "validate";
    static final String SHARE = "share";
    static final String PASSWORD = "password";
    static final String CONFIRM_PASSWORD = "confirmPassword";
    static final String CANCEL = "cancel";
    static final String LAST_NEVER = "lastNever";
    static final String LAST_FORMAT = "lastFormat";
    static final String CREATED = "created";
    static final String RESTORED = "restored";
    static final String VALID = "valid";
    static final String INVALID = "invalid";
    static final String FAILED = "failed";
    static final String WORKING = "working";
    static final String PASSWORD_SHORT = "passwordShort";
    static final String PASSWORD_MISMATCH = "passwordMismatch";
    static final String PASSWORD_REQUIRED = "passwordRequired";
    static final String CONFIRM_TITLE = "confirmTitle";
    static final String CONFIRM_MESSAGE = "confirmMessage";

    private static final Map<String, String[]> TEXT = new HashMap<>();

    static {
        add(TITLE, "Full app backup", "Záloha celej aplikácie", "Sicherung der gesamten App",
                "Резервная копия всего приложения");
        add(WARNING, "Settings, public watch-only wallet data, app state, invoices and attachments are included. Passwords, seeds, authentication tokens and secure keys are never exported.",
                "Záloha obsahuje nastavenia, verejné údaje peňaženky len na sledovanie, stav aplikácie, faktúry a prílohy. Heslá, seed, prihlasovacie tokeny ani bezpečné kľúče sa nikdy neexportujú.",
                "Enthalten sind Einstellungen, öffentliche Watch-only-Wallet-Daten, App-Status, Rechnungen und Anhänge. Passwörter, Seeds, Authentifizierungstoken und sichere Schlüssel werden niemals exportiert.",
                "Копия содержит настройки, публичные данные кошелька только для просмотра, состояние приложения, счета и вложения. Пароли, seed-фразы, токены и защищённые ключи никогда не экспортируются.");
        add(EXPORT, "Export full backup", "Exportovať úplnú zálohu", "Vollsicherung exportieren",
                "Экспортировать полную копию");
        add(RESTORE, "Restore backup", "Obnoviť zálohu", "Sicherung wiederherstellen", "Восстановить копию");
        add(VALIDATE, "Validate backup", "Overiť zálohu", "Sicherung prüfen", "Проверить копию");
        add(SHARE, "Share backup", "Zdieľať zálohu", "Sicherung teilen", "Поделиться копией");
        add(PASSWORD, "Backup password", "Heslo zálohy", "Passwort der Sicherung", "Пароль копии");
        add(CONFIRM_PASSWORD, "Confirm password", "Potvrdiť heslo", "Passwort bestätigen", "Подтвердите пароль");
        add(CANCEL, "Cancel", "Zrušiť", "Abbrechen", "Отмена");
        add(LAST_NEVER, "Last full backup: never", "Posledná úplná záloha: nikdy",
                "Letzte Vollsicherung: nie", "Последняя полная копия: никогда");
        add(LAST_FORMAT, "Last full backup: %1$s", "Posledná úplná záloha: %1$s",
                "Letzte Vollsicherung: %1$s", "Последняя полная копия: %1$s");
        add(CREATED, "Encrypted full-app backup created.", "Šifrovaná záloha celej aplikácie bola vytvorená.",
                "Verschlüsselte Vollsicherung erstellt.", "Зашифрованная полная копия создана.");
        add(RESTORED, "Full-app backup restored.", "Záloha celej aplikácie bola obnovená.",
                "Vollsicherung wiederhergestellt.", "Полная копия восстановлена.");
        add(VALID, "Backup is valid.", "Záloha je platná.", "Die Sicherung ist gültig.", "Копия действительна.");
        add(INVALID, "Backup is invalid or the password is wrong.", "Záloha je neplatná alebo je heslo nesprávne.",
                "Die Sicherung ist ungültig oder das Passwort ist falsch.", "Копия повреждена или пароль неверен.");
        add(FAILED, "Backup operation failed. Previous data was retained or recovery is pending.",
                "Operácia so zálohou zlyhala. Pôvodné údaje zostali zachované alebo čaká obnovenie.",
                "Der Sicherungsvorgang ist fehlgeschlagen. Die vorherigen Daten wurden beibehalten oder die Wiederherstellung steht noch aus.",
                "Операция не выполнена. Прежние данные сохранены или ожидается восстановление.");
        add(WORKING, "Working…", "Prebieha spracovanie…", "Wird verarbeitet…", "Выполняется…");
        add(PASSWORD_SHORT, "Use at least 12 characters.", "Použite aspoň 12 znakov.",
                "Mindestens 12 Zeichen verwenden.", "Используйте не менее 12 символов.");
        add(PASSWORD_MISMATCH, "Passwords do not match.", "Heslá sa nezhodujú.",
                "Die Passwörter stimmen nicht überein.", "Пароли не совпадают.");
        add(PASSWORD_REQUIRED, "Backup password is required.", "Vyžaduje sa heslo zálohy.",
                "Das Passwort der Sicherung ist erforderlich.", "Требуется пароль копии.");
        add(CONFIRM_TITLE, "Replace current app data?", "Nahradiť aktuálne údaje aplikácie?",
                "Aktuelle App-Daten ersetzen?", "Заменить текущие данные приложения?");
        add(CONFIRM_MESSAGE, "Restoring replaces backed-up settings, app state, invoices and attachments. An atomic rollback protects the current data if restoration fails.",
                "Obnovenie nahradí nastavenia, stav aplikácie, faktúry a prílohy zo zálohy. Ak obnovenie zlyhá, atomické vrátenie ochráni aktuálne údaje.",
                "Beim Wiederherstellen werden gesicherte Einstellungen, App-Status, Rechnungen und Anhänge ersetzt. Eine atomare Rücksetzung schützt die aktuellen Daten bei einem Fehler.",
                "Восстановление заменит настройки, состояние приложения, счета и вложения из копии. При ошибке атомарный откат защитит текущие данные.");
    }

    private AppBackupText() {}

    static String text(Context context, String key) {
        String language = LanguageStore.get(context);
        int index = "sk".equals(language) ? 1 : "de".equals(language) ? 2 : "ru".equals(language) ? 3 : 0;
        String[] values = TEXT.get(key);
        if (values == null) return key;
        return values[index];
    }

    private static void add(String key, String en, String sk, String de, String ru) {
        TEXT.put(key, new String[]{en, sk, de, ru});
    }
}
