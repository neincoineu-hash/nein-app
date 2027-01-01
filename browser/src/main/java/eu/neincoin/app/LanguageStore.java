package eu.neincoin.app;

import android.content.Context;
import android.content.SharedPreferences;

final class LanguageStore {
    static final int NEWS = 0;
    static final int COMICS = 1;
    static final int SETTINGS = 2;
    static final int CONTENT = 3;
    static final int APPLICATION = 4;
    static final int APPEARANCE = 5;
    static final int THEME = 6;
    static final int DARK = 7;
    static final int LIGHT = 8;
    static final int NEIN = 9;
    static final int LANGUAGE = 10;
    static final int LOADING = 11;
    static final int ERROR = 12;
    static final int RETRY = 13;
    static final int SOURCES = 14;
    static final int VIDEO = 15;
    static final int AUDIO = 16;
    static final int PLAY = 17;
    static final int PAUSE = 18;
    static final int WALLET = 19;
    static final int CONNECT = 20;
    static final int DISCONNECT = 21;
    static final int REFRESH = 22;
    static final int ADDRESS = 23;
    static final int WALLET_EMPTY = 24;
    static final int WALLET_NOT_FOUND = 25;
    static final int WALLET_FAILURE = 26;
    static final int WALLET_CONNECTED = 27;
    static final int PDF_TOOLS = 28;
    static final int OPEN_PDF = 29;
    static final int IMAGES_TO_PDF = 30;
    static final int ADD_PDF = 31;
    static final int SAVE_AS = 32;
    static final int COMPRESS = 33;
    static final int PDF_TO_IMAGES = 34;
    static final int NO_SELECTION = 35;
    static final int MERGE_PDF = 36;
    static final int SPLIT_PDF = 37;
    static final int ORGANIZE_PDF = 38;
    static final int SELECT_TOOL = 39;
    static final int DONE = 40;
    static final int OUTPUT_DONE = 41;
    static final int COMPRESSION_EXTREME = 42;
    static final int COMPRESSION_LESS = 43;
    static final int VERSION = 44;
    static final int CHECK_UPDATES = 45;
    static final int CHECKING_UPDATES = 46;
    static final int UPDATE_AVAILABLE = 47;
    static final int LATEST_VERSION = 48;
    static final int UPDATE_CHECK_FAILED = 49;
    static final int DOWNLOAD_UPDATE = 50;
    static final int DOWNLOADING_UPDATE = 51;
    static final int INSTALL_UPDATE = 52;
    static final int INSTALL_PERMISSION = 53;
    static final int UPDATE_DOWNLOAD_FAILED = 54;
    static final int BILLING = 55;
    static final int SHARPEN_PDF = 56;
    static final int SAVE_PDF = 57;
    static final int PDF_SEARCH = 58;
    static final int PDF_NEXT = 59;
    static final int PDF_PREVIOUS = 60;
    static final int PDF_PEN = 61;
    static final int PDF_UNDO = 62;
    static final int PDF_CLEAR_PAGE = 63;
    static final int PDF_EXPORT_PAGE = 64;
    static final int PDF_SAVE_FAILED = 65;
    static final int PDF_GO_TO_PAGE = 66;
    static final int PDF_SHARE = 67;
    static final int PDF_FIT_WIDTH = 68;
    static final int PDF_FIT_PAGE = 69;
    static final int PDF_NIGHT_MODE = 70;
    static final int PDF_NO_RESULTS = 71;
    static final int PDF_SEARCH_HINT = 72;
    static final int PDF_TOOLS_MENU = 73;
    static final int PDF_SHOW_TOOLS = 74;
    static final int PDF_PAGE = 75;
    static final int PDF_EXPORT_FAILED = 76;
    static final int PDF_SEARCH_FAILED = 77;
    static final int PDF_SHARE_FAILED = 78;
    static final int PDF_GO = 79;
    static final int PDF_PEN_SETTINGS = 80;
    static final int PDF_CLOSE = 81;
    static final int PDF_THIN = 82;
    static final int PDF_MEDIUM = 83;
    static final int PDF_THICK = 84;
    static final int PDF_OPACITY = 85;
    static final int PDF_COLOR_YELLOW = 86;
    static final int PDF_COLOR_RED = 87;
    static final int PDF_COLOR_GREEN = 88;
    static final int PDF_COLOR_BLUE = 89;
    static final int SECURITY = 90;
    static final int BIOMETRIC_LOCK = 91;
    static final int BIOMETRIC_LOCK_SUMMARY = 92;
    static final int UNLOCK = 93;
    static final int BIOMETRIC_ENABLE_TITLE = 94;
    static final int BIOMETRIC_DISABLE_TITLE = 95;
    static final int BIOMETRIC_UNLOCK_TITLE = 96;
    static final int BIOMETRIC_SUBTITLE = 97;
    static final int USE_SCREEN_LOCK = 98;
    static final int AUTH_CANCELLED = 99;
    static final int AUTH_FAILED = 100;
    static final int NO_SCREEN_LOCK = 101;
    static final int OPEN_SECURITY_SETTINGS = 102;
    static final int LOCKED_FEATURES = 103;
    static final int TOKEN = 104;
    static final int PUMP_ADDRESS = 105;
    static final int PUMP_ADDRESS_HINT = 106;
    static final int SAVE_ADDRESS = 107;
    static final int REMOVE_ADDRESS = 108;
    static final int INVALID_SOLANA_ADDRESS = 109;
    static final int PUMP_EMPTY = 110;
    static final int ADD_WALLET = 111;
    static final int EXTRA_WALLET = 112;
    static final int DUPLICATE_ADDRESS = 113;
    static final int SOLANA_ADDRESS_HINT = 114;
    static final int RECEIVE_PAYMENT = 115;
    static final int ASSET = 116;
    static final int AMOUNT_OPTIONAL = 117;
    static final int LABEL_OPTIONAL = 118;
    static final int MESSAGE_OPTIONAL = 119;
    static final int INVALID_AMOUNT = 120;
    static final int NO_WALLET_ADDRESSES = 121;
    static final int SHARE_PAYMENT = 122;
    static final int PAYMENT_SHARE_FAILED = 123;
    static final int EDIT_ADDRESS = 124;
    static final int CANCEL = 125;
    static final int REMOVE_ADDRESS_CONFIRMATION = 126;
    static final int SCAN_SOLANA_PAY = 127;
    static final int CAMERA_PERMISSION_REQUIRED = 128;
    static final int GRANT_CAMERA_PERMISSION = 129;
    static final int CAMERA_FAILED = 130;
    static final int INVALID_SOLANA_PAY_URI = 131;
    static final int CONFIRM_SOLANA_PAY = 132;
    static final int OPEN_IN_PHANTOM = 133;
    static final int PHANTOM_NOT_FOUND = 134;
    static final int AMOUNT = 135;
    static final int LABEL = 136;
    static final int MESSAGE = 137;
    static final int MEMO = 138;
    static final int PAYMENT_URI = 139;
    static final int SELECT_QR_FROM_GALLERY = 140;
    static final int QR_NOT_FOUND = 141;
    static final int QR_IMAGE_FAILED = 142;
    static final int NFT_GALLERY = 143;
    static final int NFT_GALLERY_COUNT = 144;
    static final int NFT_EMPTY = 145;
    static final int NFT_ERROR = 146;
    static final int NFT_DETAILS = 147;
    static final int NFT_COLLECTION = 148;
    static final int NFT_ASSET_ID = 149;
    static final int NFT_ATTRIBUTES = 150;
    static final int NFT_PLAY_VIDEO = 151;
    static final int NFT_LOAD_MORE = 152;
    static final int NFT_GENESIS = 153;
    static final int NFT_COMPRESSED = 154;
    static final int NFT_UNNAMED = 155;
    static final int NFT_NO_COLLECTION = 156;
    static final int NFT_ALL_WALLETS = 157;
    static final int NFT_WALLET = 158;
    static final int NFT_PARTIAL_ERROR = 159;
    static final int NFT_OFFLINE = 160;
    static final int MARKETPLACE = 161;
    static final int MARKETPLACE_POPULAR = 162;
    static final int MARKETPLACE_SEARCH_HINT = 163;
    static final int MARKETPLACE_SEARCH = 164;
    static final int MARKETPLACE_COLLECTION = 165;
    static final int MARKETPLACE_FLOOR = 166;
    static final int MARKETPLACE_LISTED_COUNT = 167;
    static final int MARKETPLACE_BUY = 168;
    static final int MARKETPLACE_VIEW = 169;
    static final int MARKETPLACE_OFFLINE = 170;
    static final int MARKETPLACE_ERROR = 171;
    static final int MARKETPLACE_EMPTY = 172;
    static final int MARKETPLACE_SEARCH_EMPTY = 173;
    static final int MARKETPLACE_PRICE_SOL = 174;
    static final int MARKETPLACE_ATTRIBUTION = 175;
    static final int MARKETPLACE_EXACT_SYMBOL = 176;
    static final int MARKETPLACE_NO_LISTINGS = 177;
    static final int MARKETPLACE_SOURCE = 178;
    static final int MARKETPLACE_MAGIC_EDEN = 179;
    static final int MARKETPLACE_MAGIC_EDEN_DESCRIPTION = 180;
    static final int MARKETPLACE_TENSOR = 181;
    static final int MARKETPLACE_TENSOR_DESCRIPTION = 182;
    static final int MARKETPLACE_NATIVE = 183;
    static final int MARKETPLACE_CHOOSE = 184;
    static final int MARKETPLACE_WEB_NOTE = 185;
    static final int MARKETPLACE_HERO = 186;
    static final int MARKETPLACE_HERO_SUBTITLE = 187;
    static final int NFT_SEARCH_HINT = 188;
    static final int NFT_FILTER_ALL = 189;
    static final int NFT_FILTER_FAVORITES = 190;
    static final int NFT_FILTER_COLLECTIONS = 191;
    static final int NFT_FILTER_CORE = 192;
    static final int NFT_FILTER_CNFT = 193;
    static final int NFT_FILTER_HIDDEN = 194;
    static final int NFT_FILTER_EMPTY = 195;
    static final int NFT_FAVORITE_ADD = 196;
    static final int NFT_FAVORITE_REMOVE = 197;
    static final int NFT_HIDE = 198;
    static final int NFT_UNHIDE = 199;
    static final int NFT_SHARE = 200;
    static final int NFT_COPY_WALLET = 201;
    static final int NFT_COPIED = 202;
    static final int NFT_WARNING = 203;
    static final int NFT_WARNING_SHORT = 204;
    static final int CACHE = 205;
    static final int CACHE_SIZE = 206;
    static final int CACHE_WIFI_ONLY = 207;
    static final int CACHE_CLEAR_NFT = 208;
    static final int CACHE_CLEAR_MARKETPLACE = 209;
    static final int CACHE_CLEARED = 210;
    static final int CACHE_LAST_REFRESH = 211;
    static final int CACHE_NEVER = 212;
    static final int CACHE_BYTES = 213;
    static final int CACHE_WIFI_ONLY_SUMMARY = 214;
    static final int NFT_FILTER_NOT_SUSPICIOUS = 215;
    static final int NFT_FILTER_TRUSTED_COLLECTIONS = 216;
    static final int NFT_HIDE_SUSPICIOUS = 217;
    static final int NFT_SHOW_ALL = 218;
    static final int NFT_ACTIVITY = 219;
    static final int NFT_HISTORY_ERROR = 220;
    static final int NFT_NO_ACTIVITY = 221;
    static final int NFT_WATCH = 222;
    static final int NFT_UNWATCH = 223;
    static final int NFT_WATCHED = 224;
    static final int NFT_FLOOR_CHANGE = 225;
    static final int NFT_TRUSTED_COLLECTION = 226;
    static final int NFT_UNTRUSTED_COLLECTION = 227;
    static final int RENAME_WALLET = 228;
    static final int SAVE_NAME = 229;
    static final int WALLET_NAME_HINT = 230;
    static final int WALLET_NAME_EMPTY = 231;
    static final int WALLET_HISTORY = 232;
    static final int SEND_PAYMENT = 233;
    static final int SEND_CONFIRM = 234;
    static final int SEND_RECIPIENT = 235;
    static final int SEND_SOURCE = 236;
    static final int CONTINUE_PHANTOM = 237;
    static final int HISTORY_EMPTY = 238;
    static final int HISTORY_ERROR = 239;
    static final int HISTORY_PARTIAL = 240;
    static final int OUTGOING = 241;
    static final int INCOMING = 242;
    static final int STATUS_FINALIZED = 243;
    static final int VIEW_SOLSCAN = 244;
    static final int LOAD_MORE = 245;
    static final int SETTINGS_BACKUP = 246;
    static final int SELECT_NFT = 247;
    static final int SELECT_ALL = 248;
    static final int CLEAR_SELECTION = 249;
    static final int HIDE_SELECTED = 250;
    static final int UNHIDE_SELECTED = 251;
    static final int SHARE_SELECTED = 252;
    static final int SELECTED_COUNT = 253;
    static final int SORT_NAME = 254;
    static final int SORT_COLLECTION = 255;
    static final int SORT_FIRST_SEEN = 256;
    static final int LOCAL_PRICE_HISTORY = 257;
    static final int LOAD_OLDER_ACTIVITY = 258;
    static final int DISPLAY_CURRENCY = 259;
    static final int RATE_STALE = 260;
    static final int RATE_RETRY = 261;
    static final int RATE_ERROR = 262;
    static final int RATE_LOADING = 263;
    static final int PAYMENT_HANDED_OFF = 264;
    static final int PAYMENT_CHECKING = 265;
    static final int PAYMENT_NOT_FOUND = 266;
    static final int PAYMENT_RPC_ERROR = 267;
    static final int PAYMENT_FINALIZED = 268;
    static final int PAYMENT_TRACKING_UNAVAILABLE = 269;
    static final int SETTINGS_LAST_BACKUP = 270;
    static final int NFT_GROUP = 271;
    static final int LAST_BACKUP_NEVER = 272;
    static final int HIDE_BALANCES = 273;
    static final int SHOW_BALANCES = 274;
    static final int CONTINUE_READING = 275;
    static final int DOWNLOAD_OFFLINE = 276;
    static final int OFFLINE_DOWNLOADING = 277;
    static final int OFFLINE_DOWNLOADED = 278;
    static final int OFFLINE_DOWNLOAD_FAILED = 279;
    static final int CACHE_CLEAR_COMICS = 280;
    static final int OFFLINE_PANELS_PROGRESS = 281;
    static final int SOURCES_TITLE = 282;
    static final int SOURCES_META = 283;
    static final int SOURCES_FICTION_TITLE = 284;
    static final int SOURCES_FICTION_META = 285;
    static final int SOURCES_INTRO = 286;
    static final int SOURCES_FICTION_INTRO = 287;
    static final int SOURCES_OPEN_DOCUMENT = 288;
    static final int SOURCES_OPEN_ARTICLE = 289;
    static final int SOURCES_PANELS = 290;
    static final int SOURCES_RULES = 291;
    static final int SOURCES_NOTES = 292;
    static final int SOURCES_LOADING = 293;
    static final int SOURCES_ERROR = 294;
    static final int SOURCES_OFFLINE = 295;
    static final int COPY_PAYMENT_LINK = 296;
    static final int PAYMENT_LINK_COPIED = 297;
    static final int CACHE_CLEAR_NEWS = 298;
    static final int SHARE = 299;
    static final int READ_ARTICLE = 300;
    static final int CLOSE_ARTICLE = 301;
    static final int BROWSER_EXTERNAL_TITLE = 302;
    static final int BROWSER_EXTERNAL_MESSAGE = 303;
    static final int BROWSER_OPEN_EXTERNAL = 304;
    static final int BROWSER_HTTP_BLOCKED = 305;

    private static final String PREFS = "nein-language";
    private static final String KEY = "language";
    private static final String[] LANGUAGES = {"sk", "en", "de", "ru"};
    private static final String[][] TEXT = {
            {"Novinky", "News", "Neuigkeiten", "Новости"},
            {"Komiksy", "Comics", "Comics", "Комиксы"},
            {"Nastavenia", "Settings", "Einstellungen", "Настройки"},
            {"Obsah", "Content", "Inhalt", "Содержание"},
            {"Aplikácia", "Application", "Anwendung", "Приложение"},
            {"Vzhľad", "Appearance", "Darstellung", "Оформление"},
            {"Téma aplikácie", "App theme", "App-Design", "Тема приложения"},
            {"Tmavá", "Dark", "Dunkel", "Тёмная"},
            {"Svetlá", "Light", "Hell", "Светлая"},
            {"N€IN štýl", "N€IN style", "N€IN-Stil", "Стиль N€IN"},
            {"Jazyk", "Language", "Sprache", "Язык"},
            {"Načítava sa…", "Loading…", "Wird geladen…", "Загрузка…"},
            {"Obsah sa nepodarilo načítať. Skontrolujte pripojenie.", "Content could not be loaded. Check your connection.", "Inhalt konnte nicht geladen werden. Prüfe deine Verbindung.", "Не удалось загрузить содержимое. Проверьте подключение."},
            {"Skúsiť znova", "Retry", "Erneut versuchen", "Повторить"},
            {"Zdroje", "Sources", "Quellen", "Источники"},
            {"Video", "Video", "Video", "Видео"},
            {"Hudba", "Music", "Musik", "Музыка"},
            {"Prehrať", "Play", "Abspielen", "Воспроизвести"},
            {"Pozastaviť", "Pause", "Pause", "Пауза"},
            {"Peňaženka", "Wallet", "Wallet", "Кошелёк"},
            {"Pripojiť Phantom", "Connect Phantom", "Phantom verbinden", "Подключить Phantom"},
            {"Odpojiť", "Disconnect", "Trennen", "Отключить"},
            {"Obnoviť", "Refresh", "Aktualisieren", "Обновить"},
            {"Adresa", "Address", "Adresse", "Адрес"},
            {"Peňaženka nie je pripojená.", "No wallet is connected.", "Keine Wallet verbunden.", "Кошелёк не подключён."},
            {"Nenašla sa kompatibilná peňaženka. Nainštalujte Phantom.", "No compatible wallet was found. Install Phantom.", "Keine kompatible Wallet gefunden. Installiere Phantom.", "Совместимый кошелёк не найден. Установите Phantom."},
            {"Pripojenie zlyhalo alebo bolo zrušené.", "Connection failed or was cancelled.", "Verbindung fehlgeschlagen oder abgebrochen.", "Подключение не удалось или было отменено."},
            {"Peňaženka je pripojená.", "Wallet connected.", "Wallet verbunden.", "Кошелёк подключён."},
            {"PDF nástroje", "PDF tools", "PDF-Werkzeuge", "PDF инструменты"},
            {"Otvoriť PDF", "Open PDF", "PDF öffnen", "Открыть PDF"},
            {"Obrázky → PDF", "Images → PDF", "Bilder → PDF", "Изображения → PDF"},
            {"Pridať PDF", "Add PDF", "PDF hinzufügen", "Добавить PDF"},
            {"Uložiť ako", "Save as", "Speichern als", "Сохранить как"},
            {"Komprimovať", "Compress", "Komprimieren", "Сжать"},
            {"PDF → obrázky", "PDF → images", "PDF → Bilder", "PDF → изображения"},
            {"Najprv vyberte aspoň jednu stranu.", "Select at least one page first.", "Wähle zuerst mindestens eine Seite aus.", "Сначала выберите хотя бы одну страницу."},
            {"Spojiť PDF", "Merge PDF", "PDF zusammenführen", "Объединить PDF"},
            {"Rozdeliť PDF", "Split PDF", "PDF teilen", "Разделить PDF"},
            {"Upraviť stránky", "Organize pages", "Seiten organisieren", "Упорядочить страницы"},
            {"Vyberte nástroj", "Choose a tool", "Werkzeug wählen", "Выберите инструмент"},
            {"Dokončiť", "Done", "Fertig", "Готово"},
            {"Súbor je uložený.", "File saved.", "Datei gespeichert.", "Файл сохранён."},
            {"Silnejšia kompresia", "Extreme compression", "Extreme Komprimierung", "Экстремальное сжатие"},
            {"Menšia kompresia", "Less compression", "Weniger Komprimierung", "Меньшее сжатие"},
            {"Verzia", "Version", "Version", "Версия"},
            {"Skontrolovať aktualizácie", "Check for updates", "Nach Updates suchen", "Проверить обновления"},
            {"Kontrolujem aktualizácie…", "Checking for updates…", "Updates werden gesucht…", "Проверка обновлений…"},
            {"Je dostupná verzia", "Version available", "Version verfügbar", "Доступна версия"},
            {"Máte najnovšiu verziu.", "You're up to date.", "Du hast die neueste Version.", "У вас последняя версия."},
            {"Aktualizáciu sa nepodarilo skontrolovať.", "Could not check for updates.", "Updates konnten nicht geprüft werden.", "Не удалось проверить обновления."},
            {"Stiahnuť aktualizáciu", "Download update", "Update herunterladen", "Скачать обновление"},
            {"Sťahuje sa aktualizácia…", "Downloading update…", "Update wird heruntergeladen…", "Загрузка обновления…"},
            {"Potvrďte inštaláciu v systémovom okne.", "Confirm installation in the system dialog.", "Bestätige die Installation im Systemdialog.", "Подтвердите установку в системном окне."},
            {"Povoľte inštaláciu z N€IN a vráťte sa späť.", "Allow installs from N€IN and return.", "Erlaube Installationen aus N€IN und kehre zurück.", "Разрешите установку из N€IN и вернитесь."},
            {"Aktualizáciu sa nepodarilo stiahnuť.", "Could not download the update.", "Update konnte nicht heruntergeladen werden.", "Не удалось скачать обновление."},
            {"Faktúry", "Invoices", "Rechnungen", "Счета"},
            {"Zostriť obraz (2×)", "Sharpen image (2×)", "Bild schärfen (2×)", "Увеличить резкость (2×)"},
            {"Uložiť PDF", "Save PDF", "PDF speichern", "Сохранить PDF"},
            {"Hľadať", "Search", "Suchen", "Поиск"},
            {"Ďalej", "Next", "Weiter", "Далее"},
            {"Späť", "Previous", "Zurück", "Назад"},
            {"Pero", "Pen", "Stift", "Ручка"},
            {"Zrušiť ťah", "Undo", "Rückgängig", "Отменить"},
            {"Vymazať ťahy", "Clear page", "Striche löschen", "Очистить страницу"},
            {"Exportovať stranu", "Export page", "Seite exportieren", "Экспорт страницы"},
            {"Uloženie zlyhalo", "Save failed", "Speichern fehlgeschlagen", "Ошибка сохранения"},
            {"Prejsť na stranu", "Go to page", "Zu Seite wechseln", "Перейти к странице"},
            {"Zdieľať", "Share", "Teilen", "Поделиться"},
            {"Prispôsobiť šírke", "Fit width", "An Breite anpassen", "По ширине"},
            {"Prispôsobiť stranu", "Fit page", "Ganze Seite", "По странице"},
            {"Nočný režim", "Night mode", "Nachtmodus", "Ночной режим"},
            {"Nenašli sa žiadne výsledky", "No results found", "Keine Ergebnisse", "Ничего не найдено"},
            {"Hľadať v dokumente", "Search document", "Dokument durchsuchen", "Поиск в документе"},
            {"Nástroje PDF", "PDF tools", "PDF-Werkzeuge", "Инструменты PDF"},
            {"Zobraziť nástroje", "Show tools", "Werkzeuge anzeigen", "Показать инструменты"},
            {"Strana", "Page", "Seite", "Страница"},
            {"Export zlyhal", "Export failed", "Export fehlgeschlagen", "Ошибка экспорта"},
            {"Vyhľadávanie zlyhalo", "Search failed", "Suche fehlgeschlagen", "Ошибка поиска"},
            {"Zdieľanie zlyhalo", "Sharing failed", "Teilen fehlgeschlagen", "Ошибка отправки"},
            {"Prejsť", "Go", "Öffnen", "Перейти"},
            {"Nastavenie pera", "Pen settings", "Stifteinstellungen", "Настройки ручки"},
            {"Zavrieť", "Close", "Schließen", "Закрыть"},
            {"Tenká", "Thin", "Dünn", "Тонкая"},
            {"Stredná", "Medium", "Mittel", "Средняя"},
            {"Hrubá", "Thick", "Dick", "Толстая"},
            {"Priehľadnosť", "Opacity", "Deckkraft", "Непрозрачность"},
            {"Žltá", "Yellow", "Gelb", "Жёлтый"},
            {"Červená", "Red", "Rot", "Красный"},
            {"Zelená", "Green", "Grün", "Зелёный"},
            {"Modrá", "Blue", "Blau", "Синий"},
            {"Zabezpečenie", "Security", "Sicherheit", "Безопасность"},
            {"Celá aplikácia", "Entire app", "Gesamte App", "Всё приложение"},
            {"Odomykanie odtlačkom prsta, tvárou alebo zámkom obrazovky.", "Unlock with a fingerprint, face or screen lock.", "Per Fingerabdruck, Gesicht oder Bildschirmsperre entsperren.", "Разблокировка по отпечатку пальца, лицу или блокировке экрана."},
            {"Odomknúť", "Unlock", "Entsperren", "Разблокировать"},
            {"Zapnúť biometrické uzamknutie", "Enable biometric lock", "Biometrische Sperre aktivieren", "Включить биометрическую блокировку"},
            {"Vypnúť biometrické uzamknutie", "Disable biometric lock", "Biometrische Sperre deaktivieren", "Отключить биометрическую блокировку"},
            {"Odomknúť N€IN", "Unlock N€IN", "N€IN entsperren", "Разблокировать N€IN"},
            {"Overte svoju totožnosť.", "Confirm your identity.", "Bestätige deine Identität.", "Подтвердите свою личность."},
            {"Použiť zámok obrazovky", "Use screen lock", "Bildschirmsperre verwenden", "Использовать блокировку экрана"},
            {"Overenie bolo zrušené.", "Authentication was cancelled.", "Authentifizierung abgebrochen.", "Аутентификация отменена."},
            {"Overenie zlyhalo. Skúste to znova.", "Authentication failed. Try again.", "Authentifizierung fehlgeschlagen. Erneut versuchen.", "Ошибка аутентификации. Повторите попытку."},
            {"Najprv v nastaveniach telefónu nastavte PIN, heslo alebo vzor.", "First set a PIN, password or pattern in your phone settings.", "Richte zuerst in den Telefoneinstellungen eine PIN, ein Passwort oder ein Muster ein.", "Сначала установите PIN-код, пароль или графический ключ в настройках телефона."},
            {"Otvoriť nastavenia zabezpečenia", "Open security settings", "Sicherheitseinstellungen öffnen", "Открыть настройки безопасности"},
            {"Samostatné zámky funkcií", "Individual feature locks", "Einzelne Funktionssperren", "Отдельные блокировки функций"},
            {"N€IN token", "N€IN token", "N€IN-Token", "Токен N€IN"},
            {"Pump.fun adresa", "Pump.fun address", "Pump.fun-Adresse", "Адрес Pump.fun"},
            {"Verejná Solana adresa z Pump.fun", "Public Solana address from Pump.fun", "Öffentliche Solana-Adresse von Pump.fun", "Публичный адрес Solana из Pump.fun"},
            {"Uložiť adresu", "Save address", "Adresse speichern", "Сохранить адрес"},
            {"Odstrániť adresu", "Remove address", "Adresse entfernen", "Удалить адрес"},
            {"Zadajte platnú verejnú Solana adresu.", "Enter a valid public Solana address.", "Gib eine gültige öffentliche Solana-Adresse ein.", "Введите действительный публичный адрес Solana."},
            {"Zadajte verejnú adresu Pump peňaženky.", "Enter the public address of your Pump wallet.", "Gib die öffentliche Adresse deiner Pump-Wallet ein.", "Введите публичный адрес кошелька Pump."},
            {"Pridať peňaženku", "Add wallet", "Wallet hinzufügen", "Добавить кошелёк"},
            {"Ďalšia peňaženka", "Additional wallet", "Weitere Wallet", "Дополнительный кошелёк"},
            {"Táto adresa už je pridaná.", "This address has already been added.", "Diese Adresse wurde bereits hinzugefügt.", "Этот адрес уже добавлен."},
            {"Verejná Solana adresa", "Public Solana address", "Öffentliche Solana-Adresse", "Публичный адрес Solana"},
            {"Prijať platbu", "Receive payment", "Zahlung empfangen", "Получить платёж"},
            {"Mena", "Asset", "Währung", "Актив"},
            {"Suma (voliteľná)", "Amount (optional)", "Betrag (optional)", "Сумма (необязательно)"},
            {"Názov (voliteľný)", "Label (optional)", "Bezeichnung (optional)", "Название (необязательно)"},
            {"Správa (voliteľná)", "Message (optional)", "Nachricht (optional)", "Сообщение (необязательно)"},
            {"Zadajte kladnú sumu s povoleným počtom desatinných miest.", "Enter a positive amount with the allowed number of decimal places.", "Gib einen positiven Betrag mit der zulässigen Anzahl von Dezimalstellen ein.", "Введите положительную сумму с допустимым числом знаков после запятой."},
            {"Najprv pripojte alebo pridajte peňaženku.", "Connect or add a wallet first.", "Verbinde oder füge zuerst eine Wallet hinzu.", "Сначала подключите или добавьте кошелёк."},
            {"Zdieľať QR a URI", "Share QR and URI", "QR und URI teilen", "Поделиться QR и URI"},
            {"Zdieľanie platobného QR zlyhalo.", "Could not share the payment QR.", "Zahlungs-QR konnte nicht geteilt werden.", "Не удалось поделиться QR-кодом платежа."},
            {"Upraviť", "Edit", "Bearbeiten", "Изменить"},
            {"Zrušiť", "Cancel", "Abbrechen", "Отмена"},
            {"Odstrániť adresu %1$s? Odstráni sa iba lokálny záznam a cache, nie prostriedky na blockchaine.", "Remove address %1$s? Only the local record and cache will be removed, not funds on the blockchain.", "Adresse %1$s entfernen? Nur der lokale Eintrag und der Cache werden entfernt, keine Guthaben auf der Blockchain.", "Удалить адрес %1$s? Будут удалены только локальная запись и кеш, а не средства в блокчейне."},
            {"Naskenovať Solana Pay", "Scan Solana Pay", "Solana Pay scannen", "Сканировать Solana Pay"},
            {"Na skenovanie QR je potrebné povolenie kamery.", "Camera permission is required to scan a QR code.", "Zum Scannen eines QR-Codes wird die Kameraberechtigung benötigt.", "Для сканирования QR-кода требуется разрешение камеры."},
            {"Povoliť kameru", "Allow camera", "Kamera erlauben", "Разрешить камеру"},
            {"Kameru sa nepodarilo spustiť.", "Could not start the camera.", "Kamera konnte nicht gestartet werden.", "Не удалось запустить камеру."},
            {"Neplatný alebo nepodporovaný Solana Pay QR kód.", "Invalid or unsupported Solana Pay QR code.", "Ungültiger oder nicht unterstützter Solana-Pay-QR-Code.", "Недействительный или неподдерживаемый QR-код Solana Pay."},
            {"Skontrolujte Solana Pay platbu", "Review Solana Pay payment", "Solana-Pay-Zahlung prüfen", "Проверьте платёж Solana Pay"},
            {"Otvoriť v Phantome", "Open in Phantom", "In Phantom öffnen", "Открыть в Phantom"},
            {"Phantom nie je nainštalovaný alebo nepodporuje tento odkaz.", "Phantom is not installed or does not support this link.", "Phantom ist nicht installiert oder unterstützt diesen Link nicht.", "Phantom не установлен или не поддерживает эту ссылку."},
            {"Suma", "Amount", "Betrag", "Сумма"},
            {"Názov", "Label", "Bezeichnung", "Название"},
            {"Správa", "Message", "Nachricht", "Сообщение"},
            {"Poznámka", "Memo", "Memo", "Памятка"},
            {"Platobné URI", "Payment URI", "Zahlungs-URI", "URI платежа"},
            {"Vybrať QR z galérie", "Choose QR from gallery", "QR aus Galerie wählen", "Выбрать QR из галереи"},
            {"Na obrázku sa nenašiel QR kód.", "No QR code was found in the image.", "Im Bild wurde kein QR-Code gefunden.", "На изображении не найден QR-код."},
            {"Obrázok sa nepodarilo prečítať.", "Could not read the image.", "Bild konnte nicht gelesen werden.", "Не удалось прочитать изображение."},
            {"NFT galéria", "NFT gallery", "NFT-Galerie", "NFT галерея"},
            {"NFT galéria (%1$d)", "NFT gallery (%1$d)", "NFT-Galerie (%1$d)", "NFT галерея (%1$d)"},
            {"V tejto peňaženke sa nenašli žiadne NFT.", "No NFTs were found in this wallet.", "In dieser Wallet wurden keine NFTs gefunden.", "В этом кошельке NFT не найдены."},
            {"NFT sa nepodarilo načítať. Skúste to znova.", "Could not load NFTs. Try again.", "NFTs konnten nicht geladen werden. Versuche es erneut.", "Не удалось загрузить NFT. Попробуйте снова."},
            {"Detail NFT", "NFT details", "NFT-Details", "Детали NFT"},
            {"Kolekcia", "Collection", "Sammlung", "Коллекция"},
            {"Asset ID", "Asset ID", "Asset-ID", "ID актива"},
            {"Atribúty", "Attributes", "Attribute", "Атрибуты"},
            {"Prehrať video", "Play video", "Video abspielen", "Воспроизвести видео"},
            {"Načítať ďalšie NFT", "Load more NFTs", "Weitere NFTs laden", "Загрузить ещё NFT"},
            {"N€IN Genesis", "N€IN Genesis", "N€IN Genesis", "N€IN Genesis"},
            {"cNFT", "cNFT", "cNFT", "cNFT"},
            {"NFT bez názvu", "Unnamed NFT", "NFT ohne Namen", "NFT без названия"},
            {"Samostatné NFT", "Standalone NFT", "Eigenständiges NFT", "Отдельный NFT"},
            {"NFT galéria", "NFT gallery", "NFT-Galerie", "NFT галерея"},
            {"Peňaženka", "Wallet", "Wallet", "Кошелёк"},
            {"Niektoré NFT sa nepodarilo načítať.", "Some NFTs could not be loaded.", "Einige NFTs konnten nicht geladen werden.", "Некоторые NFT не удалось загрузить."},
            {"Zobrazuje sa uložená offline kópia. Aktualizácia prebieha na pozadí.", "Showing the saved offline copy. Refreshing in the background.", "Gespeicherte Offline-Kopie. Aktualisierung im Hintergrund.", "Показана сохранённая офлайн-копия. Обновление в фоне."},
            {"NFT trhovisko", "NFT marketplace", "NFT-Marktplatz", "NFT маркетплейс"},
            {"Populárne kolekcie", "Popular collections", "Beliebte Sammlungen", "Популярные коллекции"},
            {"Hľadať v načítaných kolekciách", "Search loaded collections", "Geladene Sammlungen suchen", "Поиск в загруженных коллекциях"},
            {"Hľadať", "Search", "Suchen", "Найти"},
            {"Kolekcia", "Collection", "Sammlung", "Коллекция"},
            {"Minimálna cena", "Floor price", "Mindestpreis", "Минимальная цена"},
            {"Ponuky", "Listed", "Angebote", "Предложения"},
            {"Kúpiť na Magic Eden", "Buy on Magic Eden", "Auf Magic Eden kaufen", "Купить на Magic Eden"},
            {"Zobraziť na Magic Eden", "View on Magic Eden", "Auf Magic Eden ansehen", "Открыть в Magic Eden"},
            {"Uložená offline kópia trhoviska. Obnovujem na pozadí.", "Saved marketplace copy. Refreshing in the background.", "Gespeicherte Marktplatz-Kopie. Aktualisierung im Hintergrund.", "Сохранённая копия маркетплейса. Обновление в фоне."},
            {"Údaje trhoviska sa nepodarilo načítať.", "Could not load marketplace data.", "Marktplatzdaten konnten nicht geladen werden.", "Не удалось загрузить данные маркетплейса."},
            {"Nie sú dostupné žiadne kolekcie.", "No collections available.", "Keine Sammlungen verfügbar.", "Нет доступных коллекций."},
            {"V načítaných kolekciách sa nič nenašlo.", "Nothing found in loaded collections.", "In geladenen Sammlungen nichts gefunden.", "В загруженных коллекциях ничего не найдено."},
            {"%1$s SOL", "%1$s SOL", "%1$s SOL", "%1$s SOL"},
            {"Údaje a nákup: Magic Eden", "Data and purchase: Magic Eden", "Daten und Kauf: Magic Eden", "Данные и покупка: Magic Eden"},
            {"Presný symbol kolekcie", "Exact collection symbol", "Exaktes Sammlungssymbol", "Точный символ коллекции"},
            {"Táto kolekcia nemá aktívne ponuky.", "This collection has no active listings.", "Diese Sammlung hat keine aktiven Angebote.", "У этой коллекции нет активных предложений."},
            {"Zdroj", "Source", "Quelle", "Источник"},
            {"Magic Eden", "Magic Eden", "Magic Eden", "Magic Eden"},
            {"Oficiálne trhovisko so všetkými dostupnými kolekciami.", "The official marketplace with all available collections.", "Der offizielle Marktplatz mit allen verfügbaren Sammlungen.", "Официальный маркетплейс со всеми доступными коллекциями."},
            {"Tensor", "Tensor", "Tensor", "Tensor"},
            {"Prehľad a nákup NFT na trhovisku Tensor.", "Browse and buy NFTs on Tensor.", "NFTs auf Tensor ansehen und kaufen.", "Просмотр и покупка NFT на Tensor."},
            {"Prehľad vybraných kolekcií", "Browse selected collections", "Ausgewählte Sammlungen ansehen", "Просмотр выбранных коллекций"},
            {"Vyber trhovisko. Prehľadávaš priamo na oficiálnej stránke.", "Choose a marketplace. You browse directly on its official site.", "Wähle einen Marktplatz. Du durchsuchst direkt die offizielle Seite.", "Выберите маркетплейс. Просмотр на официальном сайте."},
            {"Nákup a pripojenie peňaženky prebieha na stránke trhoviska.", "Purchase and wallet connection happen on the marketplace site.", "Kauf und Wallet-Verbindung erfolgen auf der Marktplatzseite.", "Покупка и подключение кошелька происходит на сайте маркетплейса."},
            {"Objavuj NFT umenie", "Discover NFT art", "Entdecke NFT-Kunst", "Откройте для себя NFT-искусство"},
            {"Vyber si trhovisko a prehľadávaj kolekcie priamo v aplikácii.", "Choose a marketplace and browse collections right in the app.", "Wähle einen Marktplatz und entdecke Sammlungen direkt in der App.", "Выберите маркетплейс и просматривайте коллекции прямо в приложении."},
            {"Hľadať podľa názvu, kolekcie alebo asset ID", "Search by name, collection or asset ID", "Nach Name, Sammlung oder Asset-ID suchen", "Поиск по имени, коллекции или ID актива"},
            {"Všetky NFT", "All NFTs", "Alle NFTs", "Все NFT"},
            {"Obľúbené", "Favorites", "Favoriten", "Избранное"},
            {"Kolekcie", "Collections", "Sammlungen", "Коллекции"},
            {"Metaplex Core", "Metaplex Core", "Metaplex Core", "Metaplex Core"},
            {"cNFT", "cNFT", "cNFT", "cNFT"},
            {"Skryté", "Hidden", "Ausgeblendet", "Скрытые"},
            {"Žiadne NFT nezodpovedajú filtru.", "No NFTs match this filter.", "Keine NFTs entsprechen dem Filter.", "Нет NFT, соответствующих фильтру."},
            {"Pridať do obľúbených", "Add to favorites", "Zu Favoriten hinzufügen", "Добавить в избранное"},
            {"Odstrániť z obľúbených", "Remove from favorites", "Aus Favoriten entfernen", "Убрать из избранного"},
            {"Skryť NFT", "Hide NFT", "NFT ausblenden", "Скрыть NFT"},
            {"Zobraziť NFT", "Unhide NFT", "NFT einblenden", "Показать NFT"},
            {"Zdieľať NFT", "Share NFT", "NFT teilen", "Поделиться NFT"},
            {"Kopírovať adresu peňaženky", "Copy wallet address", "Wallet-Adresse kopieren", "Копировать адрес кошелька"},
            {"Adresa je skopírovaná.", "Address copied.", "Adresse kopiert.", "Адрес скопирован."},
            {"Podozrivé NFT. Názov, obrázok a metadáta môže vytvoriť ktokoľvek. Nikdy nepodpisujte nároky na odmeny bez overenia.", "Suspicious NFT. Anyone can create its name, image and metadata. Never sign reward claims without verification.", "Verdächtiges NFT. Name, Bild und Metadaten kann jeder erstellen. Signiere keine Belohnungsansprüche ohne Prüfung.", "Подозрительный NFT. Имя, изображение и метаданные может создать кто угодно. Никогда не подписывайте заявки на вознаграждение без проверки."},
            {"Pozor", "Caution", "Achtung", "Внимание"},
            {"Offline údaje a cache", "Offline data and cache", "Offline-Daten und Cache", "Офлайн-данные и кеш"},
            {"Veľkosť cache", "Cache size", "Cache-Größe", "Размер кеша"},
            {"Obnovovať iba cez Wi-Fi", "Refresh only over Wi-Fi", "Nur über WLAN aktualisieren", "Обновлять только по Wi-Fi"},
            {"Vymazať NFT cache a obrázky", "Clear NFT cache and images", "NFT-Cache und Bilder löschen", "Очистить кеш NFT и изображения"},
            {"Vymazať cache trhoviska", "Clear marketplace cache", "Marktplatz-Cache löschen", "Очистить кеш маркетплейса"},
            {"Cache je vymazaná.", "Cache cleared.", "Cache geleert.", "Кеш очищен."},
            {"Posledná obnova", "Last refresh", "Letzte Aktualisierung", "Последнее обновление"},
            {"Nikdy", "Never", "Nie", "Никогда"},
            {"B", "B", "B", "B"},
            {"Pri mobilných dátach sa použije iba uložená offline kópia. Manuálne obnovenie je vždy dostupné.", "Only the saved offline copy is used on mobile data. Manual refresh is always available.", "Bei mobilen Daten wird nur die gespeicherte Offline-Kopie verwendet. Manuelle Aktualisierung ist immer verfügbar.", "По мобильным данным используется только сохранённая офлайн-копия. Ручное обновление всегда доступно."},
            {"Nepodozrivé NFT", "Non-suspicious NFTs", "Unverdächtige NFTs", "Неподозрительные NFT"},
            {"Dôveryhodné kolekcie", "Trusted collections", "Vertrauenswürdige Sammlungen", "Доверенные коллекции"},
            {"Skryť podozrivé NFT", "Hide suspicious NFTs", "Verdächtige NFTs ausblenden", "Скрыть подозрительные NFT"},
            {"Zobraziť všetko", "Show all", "Alle anzeigen", "Показать все"},
            {"História NFT", "NFT history", "NFT-Verlauf", "История NFT"},
            {"Históriu sa nepodarilo načítať.", "Could not load history.", "Verlauf konnte nicht geladen werden.", "Не удалось загрузить историю."},
            {"Žiadna zaznamenaná aktivita.", "No recorded activity.", "Keine aufgezeichnete Aktivität.", "Нет записанной активности."},
            {"Sledovať kolekciu", "Watch collection", "Sammlung beobachten", "Следить за коллекцией"},
            {"Prestať sledovať", "Stop watching", "Nicht mehr beobachten", "Перестать следить"},
            {"Iba sledované kolekcie", "Watched collections only", "Nur beobachtete Sammlungen", "Только отслеживаемые коллекции"},
            {"Zmena minimálnej ceny", "Floor price change", "Änderung des Mindestpreises", "Изменение минимальной цены"},
            {"Dôveryhodná kolekcia", "Trusted collection", "Vertrauenswürdige Sammlung", "Доверенная коллекция"},
            {"Nie je dôveryhodná kolekcia", "Not a trusted collection", "Keine vertrauenswürdige Sammlung", "Недоверенная коллекция"},
            {"Premenovať peňaženku", "Rename wallet", "Wallet umbenennen", "Переименовать кошелёк"},
            {"Uložiť názov", "Save name", "Namen speichern", "Сохранить название"},
            {"Názov peňaženky", "Wallet name", "Name der Wallet", "Название кошелька"},
            {"Zadajte názov peňaženky.", "Enter a wallet name.", "Gib einen Wallet-Namen ein.", "Введите название кошелька."},
            {"História peňaženky", "Wallet history", "Wallet-Verlauf", "История кошелька"},
            {"Odoslať platbu", "Send payment", "Zahlung senden", "Отправить платёж"},
            {"Skontrolovať a odoslať", "Review and send", "Prüfen und senden", "Проверить и отправить"},
            {"Príjemca", "Recipient", "Empfänger", "Получатель"},
            {"Zdrojová peňaženka", "Source wallet", "Quell-Wallet", "Исходный кошелёк"},
            {"Pokračovať v Phantome", "Continue in Phantom", "In Phantom fortfahren", "Продолжить в Phantom"},
            {"Žiadne transakcie", "No transactions", "Keine Transaktionen", "Нет транзакций"},
            {"Históriu sa nepodarilo načítať", "Could not load history", "Verlauf konnte nicht geladen werden", "Не удалось загрузить историю"},
            {"Nie všetky NFT udalosti musia byť dostupné", "Some NFT events may be unavailable", "Einige NFT-Ereignisse sind möglicherweise nicht verfügbar", "Некоторые события NFT могут быть недоступны"},
            {"Odoslané", "Sent", "Gesendet", "Отправлено"},
            {"Prijaté", "Received", "Empfangen", "Получено"},
            {"Finalizovaná", "Finalized", "Finalisiert", "Финализировано"},
            {"Otvoriť na Solscan", "View on Solscan", "Auf Solscan ansehen", "Открыть в Solscan"},
            {"Načítať ďalšie", "Load more", "Mehr laden", "Загрузить ещё"},
            {"Záloha nastavení", "Settings backup", "Einstellungssicherung", "Резервная копия настроек"},
            {"Vybrať NFT", "Select NFTs", "NFTs auswählen", "Выбрать NFT"},
            {"Vybrať všetko", "Select all", "Alle auswählen", "Выбрать все"},
            {"Zrušiť výber", "Clear selection", "Auswahl aufheben", "Снять выбор"},
            {"Skryť vybrané", "Hide selected", "Ausgewählte ausblenden", "Скрыть выбранные"},
            {"Odkryť vybrané", "Unhide selected", "Ausgewählte einblenden", "Показать выбранные"},
            {"Zdieľať vybrané", "Share selected", "Ausgewählte teilen", "Поделиться выбранными"},
            {"Vybrané: %d", "Selected: %d", "Ausgewählt: %d", "Выбрано: %d"},
            {"Názov", "Name", "Name", "Название"},
            {"Kolekcia", "Collection", "Sammlung", "Коллекция"},
            {"Dátum prvého záznamu", "First recorded date", "Datum der ersten Erfassung", "Дата первой записи"},
            {"Lokálna história od %s", "Local history since %s", "Lokaler Verlauf seit %s", "Локальная история с %s"},
            {"Načítať staršiu aktivitu", "Load older activity", "Ältere Aktivität laden", "Загрузить предыдущую активность"},
            {"Mena", "Currency", "Währung", "Валюта"},
            {"Starší kurz z %s", "Older rate from %s", "Älterer Kurs vom %s", "Старый курс от %s"},
            {"Obnoviť kurz", "Refresh rate", "Kurs aktualisieren", "Обновить курс"},
            {"Kurz nie je dostupný", "Rate unavailable", "Kurs nicht verfügbar", "Курс недоступен"},
            {"Načítavam kurz…", "Loading rate…", "Kurs wird geladen…", "Загрузка курса…"},
            {"Odoslané do Phantomu", "Handed off to Phantom", "An Phantom übergeben", "Передано в Phantom"},
            {"Kontrolujem transakciu…", "Checking transaction…", "Transaktion wird geprüft…", "Проверка транзакции…"},
            {"Transakcia zatiaľ nebola nájdená", "Transaction not found yet", "Transaktion noch nicht gefunden", "Транзакция пока не найдена"},
            {"Stav sa nepodarilo overiť", "Could not verify status", "Status konnte nicht geprüft werden", "Не удалось проверить статус"},
            {"Transakcia je finalizovaná", "Transaction finalized", "Transaktion finalisiert", "Транзакция финализирована"},
            {"Sledovanie je dostupné iba s referenciou a sumou", "Tracking requires a reference and amount", "Verfolgung erfordert Referenz und Betrag", "Для отслеживания нужны референс и сумма"},
            {"Posledná záloha: %s", "Last backup: %s", "Letzte Sicherung: %s", "Последняя резервная копия: %s"},
            {"NFT", "NFT", "NFT", "NFT"},
            {"Zatiaľ neexistuje záloha", "No backup yet", "Noch keine Sicherung", "Резервной копии пока нет"},
            {"Skryť zostatky", "Hide balances", "Guthaben ausblenden", "Скрыть балансы"},
            {"Zobraziť zostatky", "Show balances", "Guthaben einblenden", "Показать балансы"},
            {"Pokračovať v čítaní", "Continue reading", "Weiterlesen", "Продолжить чтение"},
            {"Stiahnuť na offline čítanie", "Download for offline reading", "Für Offline-Lektüre herunterladen", "Скачать для чтения офлайн"},
            {"Sťahujem…", "Downloading…", "Wird heruntergeladen…", "Загрузка…"},
            {"Stiahnuté pre offline", "Downloaded for offline use", "Für Offline-Nutzung heruntergeladen", "Загружено для чтения офлайн"},
            {"Sťahovanie zlyhalo. Skúste znova.", "Download failed. Try again.", "Download fehlgeschlagen. Erneut versuchen.", "Ошибка загрузки. Повторите попытку."},
            {"Vymazať komiksy z offline cache", "Clear comics from offline cache", "Comics aus dem Offline-Cache löschen", "Очистить кэш комиксов офлайн"},
            {"Panely: %1$d/%2$d", "Panels: %1$d/%2$d", "Panels: %1$d/%2$d", "Панели: %1$d/%2$d"},
            {"Dôkazy a zdroje", "Evidence and sources", "Belege und Quellen", "Доказательства и источники"},
            {"Dokumenty a poznámky k tomuto dielu", "Documents and notes for this episode", "Dokumente und Hinweise zu dieser Episode", "Документы и примечания к этому эпизоду"},
            {"Poznámky k fikcii", "Fiction notes", "Hinweise zur Fiktion", "Примечания к вымыслу"},
            {"Vymyslený príbeh a upozornenia", "An invented story and notices", "Eine erfundene Geschichte und Hinweise", "Вымышленная история и примечания"},
            {"Dokumenty k historickému pozadiu tohto dielu.", "Documents behind this episode’s historical events.", "Dokumente zum historischen Hintergrund dieser Episode.", "Документы об исторических событиях этого эпизода."},
            {"Tento diel je fikcia. Nie je historickou rekonštrukciou ani finančným poradenstvom.", "This episode is fiction. It is not a historical reconstruction or financial advice.", "Diese Episode ist Fiktion. Sie ist keine historische Rekonstruktion und keine Finanzberatung.", "Этот эпизод является вымыслом. Он не является исторической реконструкцией или финансовой рекомендацией."},
            {"Otvoriť dokument ↗", "Open document ↗", "Dokument öffnen ↗", "Открыть документ ↗"},
            {"Otvoriť článok ↗", "Open article ↗", "Artikel öffnen ↗", "Открыть статью ↗"},
            {"Súvisiace panely: ", "Related panels: ", "Zugehörige Panels: ", "Связанные панели: "},
            {"Dôležité obmedzenia dôkazov", "Important limits of the evidence", "Wichtige Grenzen der Belege", "Важные ограничения доказательств"},
            {"Poznámky k fikcii", "Fiction notes", "Hinweise zur Fiktion", "Примечания к вымыслу"},
            {"Načítavam zdroje…", "Loading sources…", "Quellen werden geladen…", "Загрузка источников…"},
            {"Zdroje sa nepodarilo načítať.", "The sources could not be loaded.", "Die Quellen konnten nicht geladen werden.", "Не удалось загрузить источники."},
            {"Zobrazuje sa offline kópia zdrojov.", "Showing the offline sources copy.", "Offline-Kopie der Quellen.", "Показана офлайн-копия источников."},
            {"Kopírovať platobný odkaz", "Copy payment link", "Zahlungslink kopieren", "Скопировать платёжную ссылку"},
            {"Platobný odkaz je skopírovaný.", "Payment link copied.", "Zahlungslink kopiert.", "Платёжная ссылка скопирована."},
            {"Vymazať novinky z offline cache", "Clear news from offline cache", "Neuigkeiten aus dem Offline-Cache löschen", "Удалить новости из офлайн-кэша"},
            {"Zdieľať", "Share", "Teilen", "Поделиться"},
            {"Čítať celý článok", "Read the full article", "Den vollständigen Artikel lesen", "Читать статью полностью"},
            {"Zavrieť článok", "Close article", "Artikel schließen", "Закрыть статью"},
            {"Otvoriť externú aplikáciu", "Open external app", "Externe App öffnen", "Открыть внешнее приложение"},
            {"Odkaz s typom %s sa otvorí v externej aplikácii. Pokračovať?", "The %s link will open in an external app. Continue?", "Der Link vom Typ %s wird in einer externen App geöffnet. Fortfahren?", "Ссылка типа %s откроется во внешнем приложении. Продолжить?"},
            {"Otvoriť", "Open", "Öffnen", "Открыть"},
            {"Nezabezpečený HTTP odkaz je zablokovaný. Povolené sú iba HTTPS odkazy.", "The insecure HTTP link is blocked. Only HTTPS links are allowed.", "Die unsichere HTTP-Verknüpfung ist blockiert. Nur HTTPS-Links sind erlaubt.", "Небезопасная HTTP-ссылка заблокирована. Разрешены только HTTPS-ссылки."}
    };

    private LanguageStore() {}

    static String get(Context context) {
        String saved = preferences(context).getString(KEY, "");
        if (index(saved) >= 0) return saved;
        String country = context.getResources().getConfiguration().getLocales().get(0).getCountry();
        String initial = "en";
        if ("SK".equals(country)) initial = "sk";
        else if ("DE".equals(country)) initial = "de";
        else if ("RU".equals(country)) initial = "ru";
        preferences(context).edit().putString(KEY, initial).apply();
        return initial;
    }

    static void set(Context context, String language) {
        if (index(language) < 0) throw new IllegalArgumentException("Unknown language");
        preferences(context).edit().putString(KEY, language).apply();
    }

    static String text(Context context, int label) {
        return TEXT[label][index(get(context))];
    }

    static String[] languages() {
        return LANGUAGES.clone();
    }

    static int index(String language) {
        for (int i = 0; i < LANGUAGES.length; i++) {
            if (LANGUAGES[i].equals(language)) return i;
        }
        return -1;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
