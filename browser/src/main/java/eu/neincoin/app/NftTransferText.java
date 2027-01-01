package eu.neincoin.app;

import android.content.Context;

final class NftTransferText {
    static final int TITLE = 0;
    static final int RECIPIENT_HINT = 1;
    static final int REVIEW = 2;
    static final int CONFIRM_WALLET = 3;
    static final int CHECK_STATUS = 4;
    static final int VIEW_SOLSCAN = 5;
    static final int EDIT = 6;
    static final int NFT_NAME = 7;
    static final int ASSET_ID = 8;
    static final int SOURCE = 9;
    static final int RECIPIENT = 10;
    static final int SOURCE_TOKEN = 11;
    static final int DESTINATION_TOKEN = 12;
    static final int ATA_CREATE = 13;
    static final int ATA_USE = 14;
    static final int IRREVERSIBLE = 15;
    static final int SUSPICIOUS_WARNING = 16;
    static final int SUSPICIOUS_ACK = 17;
    static final int LOADING = 18;
    static final int SUBMITTED = 19;
    static final int UNKNOWN = 20;
    static final int CANCELLED = 21;
    static final int REJECTED = 22;
    static final int PENDING = 23;
    static final int CONFIRMED = 24;
    static final int FINALIZED = 25;
    static final int FAILED = 26;
    static final int EXPIRED = 27;
    static final int MISMATCH = 28;
    static final int NO_WALLET = 29;
    static final int WALLET_NOT_FOUND = 30;
    static final int WRONG_ACCOUNT = 31;
    static final int SIGNATURE = 32;
    static final int UNNAMED = 33;
    static final int SEND = 34;
    static final int INVALID_RECIPIENT = 35;
    static final int REASON_GENESIS = 36;
    static final int REASON_CORE = 37;
    static final int REASON_COMPRESSED = 38;
    static final int REASON_PROGRAMMABLE = 39;
    static final int REASON_TOKEN_2022 = 40;
    static final int REASON_WATCH_ONLY = 41;
    static final int REASON_BURNT = 42;
    static final int REASON_FROZEN = 43;
    static final int REASON_OWNER = 44;
    static final int REASON_SUPPLY = 45;
    static final int REASON_DECIMALS = 46;
    static final int REASON_NO_SOURCE = 47;
    static final int REASON_AMBIGUOUS = 48;
    static final int REASON_ATA = 49;
    static final int REASON_SELF = 50;
    static final int REASON_UNSUPPORTED = 51;
    static final int REASON_RPC = 52;

    private static final String[][] TEXTS = {
            {"Send classic NFT", "Odoslať klasický NFT", "Klassisches NFT senden", "Отправить классический NFT"},
            {"Recipient Solana address", "Solana adresa príjemcu", "Solana-Adresse des Empfängers", "Solana-адрес получателя"},
            {"Review transfer", "Skontrolovať prevod", "Transfer prüfen", "Проверить перевод"},
            {"Confirm and open wallet", "Potvrdiť a otvoriť peňaženku", "Bestätigen und Wallet öffnen", "Подтвердить и открыть кошелёк"},
            {"Check status", "Skontrolovať stav", "Status prüfen", "Проверить статус"},
            {"View on Solscan", "Zobraziť na Solscan", "Auf Solscan ansehen", "Открыть в Solscan"},
            {"Edit recipient", "Upraviť príjemcu", "Empfänger bearbeiten", "Изменить получателя"},
            {"NFT name (untrusted)", "Názov NFT (nedôveryhodný)", "NFT-Name (nicht vertrauenswürdig)", "Название NFT (не доверяйте)"},
            {"Asset / mint", "Aktívum / mint", "Asset / Mint", "Актив / минт"},
            {"Authorized source", "Autorizovaný zdroj", "Autorisierte Quelle", "Авторизованный источник"},
            {"Recipient", "Príjemca", "Empfänger", "Получатель"},
            {"Source token account", "Zdrojový tokenový účet", "Quell-Token-Konto", "Исходный токен-счёт"},
            {"Destination token account", "Cieľový tokenový účet", "Ziel-Token-Konto", "Целевой токен-счёт"},
            {"The recipient associated token account is missing. It will be created idempotently; the source pays the rent-exempt deposit and network fee.", "Pridružený tokenový účet príjemcu chýba. Vytvorí sa idempotentne; zdroj zaplatí depozit oslobodený od rentu a sieťový poplatok.", "Das zugehörige Token-Konto des Empfängers fehlt. Es wird idempotent erstellt; die Quelle zahlt die rentenfreie Kaution und die Netzwerkgebühr.", "Ассоциированный токен-счёт получателя отсутствует. Он будет создан идемпотентно; источник оплатит депозит, освобождённый от ренты, и комиссию сети."},
            {"The existing compatible recipient associated token account will be used; no ATA creation rent is needed.", "Použije sa existujúci kompatibilný pridružený tokenový účet príjemcu; renta za vytvorenie ATA nie je potrebná.", "Das vorhandene kompatible zugehörige Token-Konto wird verwendet; keine ATA-Erstellungskaution nötig.", "Будет использован существующий совместимый ATA получателя; депозит за создание ATA не требуется."},
            {"Warning: this NFT transfer is irreversible. Verify every full address and the wallet transaction. No automatic resubmission is safe.", "Upozornenie: prevod NFT je nezvratný. Overte každú úplnú adresu aj transakciu v peňaženke. Automatické opätovné odoslanie nie je bezpečné.", "Warnung: Dieser NFT-Transfer ist unumkehrbar. Prüfen Sie alle vollständigen Adressen und die Wallet-Transaktion. Automatisches erneutes Senden ist nicht sicher.", "Внимание: перевод NFT необратим. Проверьте все полные адреса и транзакцию в кошельке. Автоматическая повторная отправка небезопасна."},
            {"This NFT looks suspicious. Never open claim, reward, airdrop or gift links. Only the plain NFT name is shown; links are not opened by this flow.", "Tento NFT vyzerá podozrivo. Nikdy neotvárajte odkazy na claim, odmeny, airdrop alebo darčeky. Zobrazuje sa len obyčajný názov NFT; tento tok neotvára odkazy.", "Dieses NFT wirkt verdächtig. Öffnen Sie niemals Claim-, Reward-, Airdrop- oder Geschenk-Links. Nur der reine NFT-Name wird angezeigt; dieser Ablauf öffnet keine Links.", "Этот NFT выглядит подозрительно. Никогда не открывайте ссылки на получение наград, airdrop или подарков. Показано только текстовое имя NFT; этот процесс не открывает ссылки."},
            {"I understand the suspicious-NFT warning and will not open claim links.", "Rozumiem upozorneniu na podozrivý NFT a neotvorím claim odkazy.", "Ich verstehe die Warnung vor verdächtigen NFTs und öffne keine Claim-Links.", "Я понимаю предупреждение о подозрительном NFT и не буду открывать claim-ссылки."},
            {"Checking fresh on-chain state…", "Kontroluje sa aktuálny stav blockchainu…", "Aktueller On-Chain-Status wird geprüft…", "Проверка актуального состояния блокчейна…"},
            {"Submitted — awaiting finalization. This is not finalized yet.", "Odoslané — čaká sa na finalizáciu. Ešte to nie je finalizované.", "Gesendet — Finalisierung ausstehend. Noch nicht finalisiert.", "Отправлено — ожидание финализации. Ещё не финализировано."},
            {"Unknown outcome. Do not retry automatically; check the signature or chain state before any new attempt.", "Neznámy výsledok. Neopakujte automaticky; pred novým pokusom skontrolujte podpis alebo stav blockchainu.", "Unbekanntes Ergebnis. Nicht automatisch erneut senden; vor einem neuen Versuch Signatur oder Chain-Status prüfen.", "Результат неизвестен. Не повторяйте автоматически; перед новой попыткой проверьте подпись или состояние сети."},
            {"Cancelled before a transaction was submitted.", "Zrušené pred odoslaním transakcie.", "Vor dem Senden der Transaktion abgebrochen.", "Отменено до отправки транзакции."},
            {"Transfer rejected by fresh safety checks; nothing was signed or submitted.", "Prevod zamietnutý aktuálnymi bezpečnostnými kontrolami; nič nebolo podpísané ani odoslané.", "Transfer durch aktuelle Sicherheitsprüfungen abgelehnt; nichts signiert oder gesendet.", "Перевод отклонён актуальными проверками безопасности; ничего не подписано и не отправлено."},
            {"Pending on-chain confirmation.", "Čaká sa na on-chain potvrdenie.", "On-Chain-Bestätigung ausstehend.", "Ожидание подтверждения в сети."},
            {"Confirmed, but not finalized.", "Potvrdené, ale ešte nie finalizované.", "Bestätigt, aber nicht finalisiert.", "Подтверждено, но не финализировано."},
            {"Finalized and exact NFT movement verified.", "Finalizované a presný pohyb NFT overený.", "Finalisiert und exakte NFT-Bewegung verifiziert.", "Финализировано, точное перемещение NFT подтверждено."},
            {"The transaction failed on-chain.", "Transakcia zlyhala on-chain.", "Die Transaktion ist on-chain fehlgeschlagen.", "Транзакция завершилась ошибкой в сети."},
            {"The blockhash expired without a confirmed signature. Do not assume retry is safe.", "Platnosť blockhashu vypršala bez potvrdeného podpisu. Nepredpokladajte, že opakovanie je bezpečné.", "Der Blockhash ist ohne bestätigte Signatur abgelaufen. Ein erneuter Versuch ist nicht automatisch sicher.", "Срок blockhash истёк без подтверждённой подписи. Не считайте повторную отправку безопасной."},
            {"Finalized transaction does not match the exact expected NFT movement.", "Finalizovaná transakcia nezodpovedá presnému očakávanému pohybu NFT.", "Finalisierte Transaktion entspricht nicht der exakt erwarteten NFT-Bewegung.", "Финализированная транзакция не соответствует точному ожидаемому перемещению NFT."},
            {"No authorized source wallet is configured.", "Nie je nastavená žiadna autorizovaná zdrojová peňaženka.", "Keine autorisierte Quell-Wallet konfiguriert.", "Авторизованный исходный кошелёк не настроен."},
            {"No Mobile Wallet Adapter compatible wallet was found.", "Nenašla sa peňaženka kompatibilná s Mobile Wallet Adapter.", "Keine Mobile-Wallet-Adapter-kompatible Wallet gefunden.", "Кошелёк с поддержкой Mobile Wallet Adapter не найден."},
            {"The wallet did not authorize exactly the expected source account. Nothing was submitted.", "Peňaženka neautorizovala presne očakávaný zdrojový účet. Nič nebolo odoslané.", "Die Wallet hat nicht genau das erwartete Quellkonto autorisiert. Nichts wurde gesendet.", "Кошелёк не авторизовал именно ожидаемый исходный аккаунт. Ничего не отправлено."},
            {"Transaction signature", "Podpis transakcie", "Transaktionssignatur", "Подпись транзакции"},
            {"Unnamed NFT", "NFT bez názvu", "Unbenanntes NFT", "NFT без названия"},
            {"Send NFT", "Odoslať NFT", "NFT senden", "Отправить NFT"},
            {"Enter a valid recipient Solana address.", "Zadajte platnú Solana adresu príjemcu.", "Geben Sie eine gültige Solana-Empfängeradresse ein.", "Введите действительный Solana-адрес получателя."},
            {"Genesis/MPL Core assets are not classic SPL NFTs and cannot use this flow.", "Genesis/MPL Core aktíva nie sú klasické SPL NFT a tento tok ich nepodporuje.", "Genesis/MPL-Core-Assets sind keine klassischen SPL-NFTs und werden nicht unterstützt.", "Genesis/MPL Core не являются классическими SPL NFT и не поддерживаются."},
            {"MPL Core assets are unsupported; only classic SPL V1_NFT is allowed.", "MPL Core aktíva nie sú podporované; povolené sú len klasické SPL V1_NFT.", "MPL-Core-Assets werden nicht unterstützt; nur klassische SPL-V1_NFT ist erlaubt.", "MPL Core не поддерживается; разрешён только классический SPL V1_NFT."},
            {"Compressed NFTs (cNFT) are unsupported by this classic SPL transfer flow.", "Kompresované NFT (cNFT) nie sú podporované týmto klasickým SPL prevodom.", "Komprimierte NFTs (cNFT) werden von diesem klassischen SPL-Transfer nicht unterstützt.", "Сжатые NFT (cNFT) не поддерживаются классическим SPL-переводом."},
            {"Programmable NFTs (pNFT) are unsupported; no metadata-rule instructions are created.", "Programovateľné NFT (pNFT) nie sú podporované; nevytvárajú sa žiadne inštrukcie pravidiel metadát.", "Programmierbare NFTs (pNFT) werden nicht unterstützt; es werden keine Metadaten-Regelanweisungen erstellt.", "Программируемые NFT (pNFT) не поддерживаются; инструкции правил метаданных не создаются."},
            {"Token-2022 NFTs are unsupported; only the classic Token Program is allowed.", "Token-2022 NFT nie sú podporované; povolený je len klasický Token Program.", "Token-2022-NFTs werden nicht unterstützt; nur das klassische Token-Programm ist erlaubt.", "Token-2022 NFT не поддерживаются; разрешена только классическая Token Program."},
            {"This is a watch-only or unconfigured source. Authorize the exact owner wallet before sending.", "Toto je sledovaný alebo nenastavený zdroj. Pred odoslaním autorizujte presnú peňaženku vlastníka.", "Dies ist eine Watch-only- oder nicht konfigurierte Quelle. Autorisieren Sie vor dem Senden die exakte Besitzer-Wallet.", "Это источник только для просмотра или не настроен. Авторизуйте точный кошелёк владельца перед отправкой."},
            {"The NFT is burnt or its mint is unavailable.", "NFT je spálený alebo jeho mint nie je dostupný.", "Das NFT ist verbrannt oder sein Mint ist nicht verfügbar.", "NFT сожжен или его минт недоступен."},
            {"The NFT or its source token account is frozen.", "NFT alebo jeho zdrojový tokenový účet je zmrazený.", "Das NFT oder sein Quell-Token-Konto ist eingefroren.", "NFT или его исходный токен-счёт заморожен."},
            {"The exact expected source no longer owns this NFT, or the wallet authorized another account.", "Presný očakávaný zdroj už nevlastní tento NFT alebo peňaženka autorizovala iný účet.", "Die erwartete Quelle besitzt dieses NFT nicht mehr oder die Wallet hat ein anderes Konto autorisiert.", "Ожидаемый источник больше не владеет NFT или кошелёк авторизовал другой аккаунт."},
            {"The mint supply is not exactly 1 raw token.", "Supply mintu nie je presne 1 surový token.", "Der Mint-Supply ist nicht exakt 1 Roh-Token.", "Эмиссия минта не равна ровно 1 базовому токену."},
            {"The mint or token account does not have exactly 0 decimals.", "Mint alebo tokenový účet nemá presne 0 desatinných miest.", "Mint oder Token-Konto hat nicht exakt 0 Dezimalstellen.", "Минт или токен-счёт имеет не 0 знаков после запятой."},
            {"No unique authorized source token account with raw amount 1 was found.", "Nenašiel sa jedinečný autorizovaný zdrojový tokenový účet so surovým množstvom 1.", "Kein eindeutiges autorisiertes Quell-Token-Konto mit Rohmenge 1 gefunden.", "Не найден единственный авторизованный исходный токен-счёт с базовым количеством 1."},
            {"The on-chain NFT state is malformed or ambiguous. Nothing will be signed.", "Stav NFT on-chain je chybný alebo nejednoznačný. Nič nebude podpísané.", "Der On-Chain-NFT-Status ist fehlerhaft oder mehrdeutig. Nichts wird signiert.", "Состояние NFT в сети повреждено или неоднозначно. Ничего не будет подписано."},
            {"The recipient associated token account is missing, frozen, incompatible or belongs to another owner/mint.", "Pridružený tokenový účet príjemcu chýba, je zmrazený, nekompatibilný alebo patrí inému vlastníkovi/mintu.", "Das zugehörige Empfänger-Token-Konto fehlt, ist eingefroren, inkompatibel oder gehört einem anderen Besitzer/Mint.", "ATA получателя отсутствует, заморожен, несовместим или принадлежит другому владельцу/минту."},
            {"Source and recipient must be different for a verifiable NFT movement.", "Zdroj a príjemca sa musia líšiť, aby bolo možné overiť pohyb NFT.", "Quelle und Empfänger müssen für eine überprüfbare NFT-Bewegung verschieden sein.", "Источник и получатель должны различаться для проверки перемещения NFT."},
            {"Only an uncompressed classic SPL V1_NFT with exact authorized ownership can be sent.", "Odoslať možno len nekomprimovaný klasický SPL V1_NFT s presným autorizovaným vlastníctvom.", "Nur ein unkomprimiertes klassisches SPL-V1_NFT mit exakt autorisierter Inhaberschaft kann gesendet werden.", "Можно отправить только несжатый классический SPL V1_NFT с точным авторизованным владением."},
            {"Fresh RPC state could not be validated. Nothing was signed or submitted.", "Aktuálny RPC stav sa nepodarilo overiť. Nič nebolo podpísané ani odoslané.", "Der aktuelle RPC-Status konnte nicht validiert werden. Nichts wurde signiert oder gesendet.", "Не удалось проверить актуальное состояние RPC. Ничего не подписано и не отправлено."}
    };

    private NftTransferText() {}

    static String text(Context context, int label) {
        if (label < 0 || label >= TEXTS.length) throw new IllegalArgumentException("Unknown NFT transfer text");
        int language;
        switch (LanguageStore.get(context)) {
            case "sk": language = 1; break;
            case "de": language = 2; break;
            case "ru": language = 3; break;
            default: language = 0;
        }
        return TEXTS[label][language];
    }

    static String rejection(Context context, NftTransfer.Rejection reason) {
        if (reason == null) return "";
        switch (reason) {
            case GENESIS: return text(context, REASON_GENESIS);
            case CORE: return text(context, REASON_CORE);
            case COMPRESSED: return text(context, REASON_COMPRESSED);
            case PROGRAMMABLE: return text(context, REASON_PROGRAMMABLE);
            case TOKEN_2022: return text(context, REASON_TOKEN_2022);
            case WATCH_ONLY: return text(context, REASON_WATCH_ONLY);
            case BURNT: return text(context, REASON_BURNT);
            case FROZEN: return text(context, REASON_FROZEN);
            case OWNER_CHANGED: return text(context, REASON_OWNER);
            case SUPPLY: return text(context, REASON_SUPPLY);
            case DECIMALS: return text(context, REASON_DECIMALS);
            case NO_SOURCE: return text(context, REASON_NO_SOURCE);
            case AMBIGUOUS: return text(context, REASON_AMBIGUOUS);
            case INCOMPATIBLE_ATA: return text(context, REASON_ATA);
            case SELF_TRANSFER: return text(context, REASON_SELF);
            case RPC: return text(context, REASON_RPC);
            default: return text(context, REASON_UNSUPPORTED);
        }
    }
}
