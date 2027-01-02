package eu.neincoin.app.billing.expense;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ExpenseParser {
    private static final int TEXT_FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern SUPPLIER_LABEL = Pattern.compile(
            "(?:^|\\s)(?:dodávateľ|dodavatel|predávajúci|predavajuci|supplier|seller|verkäufer|verkaufer)"
                    + "\\b\\s*[:\\-]?\\s*(.*)$", TEXT_FLAGS);
    private static final Pattern BUSINESS_SUFFIX = Pattern.compile(
            "\\b(?:s\\s*\\.\\s*r\\s*\\.\\s*o\\s*\\.?|a\\s*\\.\\s*s\\s*\\.?|gmbh|ltd\\.?|limited|inc\\.?)(?!\\p{L})",
            TEXT_FLAGS);
    private static final Pattern BUYER_LABEL = Pattern.compile(
            "\\b(?:odberatel|kupujuci|buyer|customer|kunde|rechnungsempfanger|bill to|invoice to)\\b");
    private static final Pattern BANK_NAME = Pattern.compile(
            "\\b(?:bank|banka|sparkasse|volksbank|raiffeisen|unicredit|revolut|slsp|vub|csob)\\b"
                    + "|slovenska sporitelna|tatra banka");
    private static final Pattern IBAN = Pattern.compile(
            "\\biban\\b|\\b[a-z]{2}\\d{2}(?:[ ]?[a-z0-9]{4}){3,}");
    private static final Pattern SECTION_HEADING = Pattern.compile(
            "^(?:company\\s+information|order\\s+information|doklad|receipt|invoice|faktura|objednavka|order|order summary|summary|payment|platba|"
                    + "tax document|danovy doklad|kassabon|beleg|rechnung|quittung|datum|date|polozky|"
                    + "items?|description|amount|total|celkovo|dph|vat|iban|zakaznik|customer|seller|"
                    + "supplier|dodavatel|predavajuci|verkaufer|obchod|store|shop|pokladna|dakujeme|thank you)\\b");
    private static final Pattern SUPPLIER_METADATA = Pattern.compile(
            "\\s*(?:,|\\|)\\s*(?:ičo|ico|dič|dic|ič\\s*dph|ic\\s*dph|vat|iban|tel\\.?|phone|order)\\b.*$"
                    + "|\\s+(?:ičo|ico|dič|dic|ič\\s*dph|ic\\s*dph|vat id|iban)\\s*:.*$",
            TEXT_FLAGS);
    private static final Pattern SUPPLIER_PREFIX = Pattern.compile(
            "^(?:obchod|predajna|store|shop|merchant|company|firma)\\s*[:\\-]\\s*", TEXT_FLAGS);

    private static final Pattern ISO_DATE = Pattern.compile(
            "\\b(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\b");
    private static final Pattern DOT_DATE = Pattern.compile(
            "(?<!\\d)(\\d{1,2})\\s*\\.\\s*(\\d{1,2})\\s*\\.\\s*(\\d{4})(?!\\d)");
    private static final Pattern SLASH_DATE = Pattern.compile(
            "\\b(\\d{1,2})/(\\d{1,2})/(\\d{4})\\b");
    private static final String MONTH =
            "(?:january|januara|januar|janner|jan|february|februara|februar|feb|march|marca|marec|marz|mrz|mar|"
                    + "april|aprila|apr|may|maja|maj|mai|june|juni|juna|jun|july|juli|jula|jul|"
                    + "augusta|august|aug|septembera|september|sept|sep|oktobera|oktober|okt|october|oct|"
                    + "novembera|november|nov|decembera|december|dezember|dez|dec)";
    private static final Pattern DAY_MONTH_NAME = Pattern.compile(
            "\\b(\\d{1,2})(?:\\s*\\.\\s*|\\s+)" + MONTH + "\\s*\\.?\\s*,?\\s*(\\d{4})\\b");
    private static final Pattern MONTH_NAME_DAY = Pattern.compile(
            MONTH + "\\s*\\.?\\s*(\\d{1,2})(?:st|nd|rd|th)?\\s*,?\\s*(\\d{4})\\b");
    private static final Pattern DATE_LABEL = Pattern.compile(
            "\\b(?:datum(?:\\s+(?:nakupu|predaja|vystavenia|vydania))?|"
                    + "date(?:\\s+of\\s+(?:purchase|issue|sale))?|purchase date|belegdatum|kaufdatum|verkaufsdatum)\\b");

    private static final Pattern PAID_DATE_LABEL = Pattern.compile(
            "\\b(?:zaplatene|paid|bezahlt)\\b", TEXT_FLAGS);
    private static final Pattern TEMU_ORDER_LABEL = Pattern.compile(
            "\\b(?:objednavka\\s+c(?:elkom|olkom)|order\\s+total)\\b", TEXT_FLAGS);
    private static final Pattern TEMU_WORD = Pattern.compile("(?<![\\p{L}])temu(?![\\p{L}])", TEXT_FLAGS);

    private static final String CURRENCY = currencyPattern();
    private static final Pattern NUMBER = Pattern.compile(
            "(?<![\\p{L}\\d.,])(?:" + CURRENCY + "\\s*)?"
                    + "((?:\\d{1,3}(?:[ \\u00a0\\u202f']\\d{3})+|\\d{1,3}(?:,\\d{3})+|"
                    + "\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:[.,]\\d{1,2})?)(?![\\d.,])"
                    + "(?:\\s*" + CURRENCY + ")?", TEXT_FLAGS);
    private static final Pattern[] TOTAL_LABELS = {
            Pattern.compile("\\bcelkova\\s+(?:suma|ciastka)\\s+na\\s+uhradu\\b"),
            Pattern.compile("\\bcelkova\\s+fakturovana\\s+suma\\b"),
            Pattern.compile("\\bcelkova\\s+(?:suma|ciastka)(?:\\s+faktury)?\\b"),
            Pattern.compile("\\bsuma\\s+faktury\\b"),
            Pattern.compile("\\bsuma\\s+na\\s+uhradu\\b"),
            Pattern.compile("\\bcelkom\\s+s\\s+dph\\b"),
            Pattern.compile("\\bk\\s+uhrade\\b"),
            Pattern.compile("\\bna\\s+uhradu\\b"),
            Pattern.compile("\\bcelkova\\s+(?:suma|cena)\\s+s\\s+dph\\b"),
            Pattern.compile("(?:\\b|(?<=eur))celkovo\\s+k\\s+uhrade\\b"),
            Pattern.compile("\\bcelkom\\s+k\\s+uhrade\\b"),
            Pattern.compile("\\bna\\s+zaplatenie\\b"),
            Pattern.compile("\\bamount\\s+due\\b"),
            Pattern.compile("\\border\\s+total\\b"),
            Pattern.compile("\\bobjednavka\\s+celkom\\b"),
            Pattern.compile("\\bgesamt\\s*brutto\\b"),
            Pattern.compile("\\bgesamtbetrag\\b"),
            Pattern.compile("\\bzu\\s+zahlen\\b"),
            Pattern.compile("(?:\\b|(?<=eur))celkovo\\b"),
            Pattern.compile("(?<![a-z])total(?![a-z])"),
            Pattern.compile("(?:\\b|(?<=eur))celkem\\b"),
            Pattern.compile("\\bcelkom\\b")
    };
    private static final Pattern IGNORED_TOTAL = Pattern.compile(
            "\\b(?:items?|products?|merchandise|shipping|doprava)\\s+total\\b|"
                    + "\\btotal\\s+(?:items?|products?|shipping|doprava)\\b|"
                    + "\\b(?:vat|dph|tax)\\s+total\\b|\\btotal\\s+(?:vat|dph|tax)\\b|"
                    + "\\bsub[-\\s]?total\\b|\\bzwischensumme\\b|\\brecycling\\b.*\\btotal\\b|"
                    + "\\btotal\\b.*\\brecycling\\b");
    private static final Pattern WEAK_FINANCIAL_LINE = Pattern.compile(
            "\\b(?:dph|vat|mwst|zaklad|base|recycling|tax)\\b");
    private static final Pattern QUANTITY_AFTER = Pattern.compile(
            "^\\s*[)\\],:;-]?\\s*(?:items?|ks|kusy|kus|pcs?|products?|produkte|stück|stuck)\\b",
            TEXT_FLAGS);

    private static String currencyPattern() {
        StringBuilder result = new StringBuilder("(?:");
        for (String code : eu.neincoin.app.FiatCurrencies.values()) {
            if (result.length() > 3) result.append('|');
            result.append(Pattern.quote(code));
        }
        for (String code : eu.neincoin.app.FiatCurrencies.values()) {
            String symbol = eu.neincoin.app.FiatCurrencies.symbol(code);
            if (!code.equals(symbol)) result.append('|').append(Pattern.quote(symbol));
        }
        return result.append(')').toString();
    }

    private ExpenseParser() {}

    public static ExpenseSuggestion parse(String text) {
        ExpenseSuggestion suggestion = new ExpenseSuggestion();
        if (text == null || text.trim().isEmpty()) return suggestion;

        String[] lines = text.split("\\r?\\n");
        String[] normalized = new String[lines.length];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = lines[i].trim();
            normalized[i] = normalize(lines[i]);
        }
        suggestion.supplier = findSupplier(lines, normalized);
        suggestion.date = findDate(normalized);
        AmountValue amount = findAmount(lines, normalized);
        if (amount != null) {
            suggestion.amount = amount.value;
            suggestion.currency = amount.currency;
        }
        suggestion.category = findCategory(normalize(text));
        return suggestion;
    }

    private static String findSupplier(String[] lines, String[] normalized) {
        if (TEMU_WORD.matcher(String.join("\n", normalized)).find()) return "Temu";
        for (int i = 0; i < lines.length; i++) {
            Matcher label = SUPPLIER_LABEL.matcher(lines[i]);
            if (!label.find()) continue;
            String candidate = cleanSupplier(label.group(1));
            if (!validSupplier(candidate)) {
                for (int j = i + 1; j < lines.length && j <= i + 2; j++) {
                    if (!lines[j].isEmpty()) {
                        candidate = cleanSupplier(lines[j]);
                        if (validSupplier(candidate)) return candidate;
                        break;
                    }
                }
            }
            if (validSupplier(candidate)) return candidate;
        }

        String fallback = "";
        String formal = "";
        int buyerLines = 0;
        int bankLines = 0;
        for (int i = 0; i < lines.length; i++) {
            if (BUYER_LABEL.matcher(normalized[i]).find()) {
                buyerLines = 4;
                continue;
            }
            if (normalized[i].matches(".*\\b(?:banka|bank|iban|unicredit)\\b.*")) {
                bankLines = 4;
                continue;
            }
            if (buyerLines > 0) {
                buyerLines--;
                continue;
            }
            if (bankLines > 0) {
                bankLines--;
                continue;
            }
            String candidate = cleanSupplier(lines[i]);
            if (!validSupplier(candidate)) continue;
            Matcher suffix = BUSINESS_SUFFIX.matcher(candidate);
            if (suffix.find()) {
                candidate = candidate.substring(0, suffix.end()).trim();
                if (validSupplier(candidate) && candidate.length() > formal.length()) formal = candidate;
            }
            if (fallback.isEmpty() && i < 15 && !candidate.matches(".*\\d.*")
                    && plausibleMerchant(candidate)) fallback = candidate;
        }
        return formal.isEmpty() ? fallback : formal;
    }

    private static String cleanSupplier(String value) {
        String candidate = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        candidate = SUPPLIER_PREFIX.matcher(candidate).replaceFirst("");
        candidate = SUPPLIER_METADATA.matcher(candidate).replaceFirst("");
        candidate = candidate.replaceFirst("^[\\s:\\-–—|]+", "")
                .replaceFirst("[\\s,;|]+$", "");
        Matcher suffix = BUSINESS_SUFFIX.matcher(candidate);
        if (suffix.find()) candidate = candidate.substring(0, suffix.end()).trim();
        return candidate.replaceFirst("^[0oO]2(?=\\s|$)", "O2");
    }

    private static boolean validSupplier(String candidate) {
        if (candidate.length() < 3 || candidate.length() > 100
                || !candidate.matches(".*\\p{L}.*")) return false;
        String value = normalize(candidate);
        if (value.matches("(?:s\\.?r\\.?o\\.?|a\\.?s\\.?|gmbh|ltd\\.?|inc\\.?)")) return false;
        return !BUYER_LABEL.matcher(value).find()
                && !BANK_NAME.matcher(value).find()
                && !IBAN.matcher(value).find()
                && !SECTION_HEADING.matcher(value).find()
                && !value.matches(".*\\b(?:ucet|platba|payment|fakturovanou|sporitelna)\\b.*");
    }

    private static boolean plausibleMerchant(String candidate) {
        String value = normalize(candidate);
        if (value.startsWith("order #") || value.startsWith("receipt #")
                || value.matches(".*\\d+[.,]\\d{2}.*") || value.contains("@")
                || value.matches(".*\\b(?:doprava|shipping|delivery|celkovo|celkom|total|amount\\s+due|gesamt|zahlen)\\b.*")) {
            return false;
        }
        long digits = value.chars().filter(Character::isDigit).count();
        return digits <= 3 && candidate.split("\\s+").length <= 6;
    }

    private static String findDate(String[] lines) {
        for (String line : lines) {
            if (!PAID_DATE_LABEL.matcher(line).find()) continue;
            String date = dateIn(line);
            if (!date.isEmpty()) return date;
        }
        for (String line : lines) {
            if (!DATE_LABEL.matcher(line).find()) continue;
            String date = dateIn(line);
            if (!date.isEmpty()) return date;
        }
        for (String line : lines) {
            String date = dateIn(line);
            if (!date.isEmpty()) return date;
        }
        return "";
    }

    private static String dateIn(String line) {
        Matcher matcher = ISO_DATE.matcher(line);
        while (matcher.find()) {
            String result = date(matcher.group(1), matcher.group(2), matcher.group(3));
            if (!result.isEmpty()) return result;
        }
        matcher = DOT_DATE.matcher(line);
        while (matcher.find()) {
            String result = date(matcher.group(3), matcher.group(2), matcher.group(1));
            if (!result.isEmpty()) return result;
        }
        matcher = SLASH_DATE.matcher(line);
        while (matcher.find()) {
            String result = date(matcher.group(3), matcher.group(2), matcher.group(1));
            if (!result.isEmpty()) return result;
        }
        matcher = DAY_MONTH_NAME.matcher(line);
        while (matcher.find()) {
            String month = matcher.group(0).replaceFirst("^\\d{1,2}(?:\\s*\\.\\s*|\\s+)", "")
                    .replaceFirst("\\s*\\.?\\s*,?\\s*\\d{4}$", "");
            String result = date(matcher.group(2), String.valueOf(monthNumber(month)), matcher.group(1));
            if (!result.isEmpty()) return result;
        }
        matcher = MONTH_NAME_DAY.matcher(line);
        while (matcher.find()) {
            String month = matcher.group(0).replaceFirst("\\s*\\.?\\s*\\d{1,2}(?:st|nd|rd|th)?\\s*,?\\s*\\d{4}$", "");
            String result = date(matcher.group(2), String.valueOf(monthNumber(month)), matcher.group(1));
            if (!result.isEmpty()) return result;
        }
        return "";
    }

    private static int monthNumber(String value) {
        String month = value.toLowerCase(Locale.ROOT);
        if (month.startsWith("jan")) return 1;
        if (month.startsWith("feb")) return 2;
        if (month.startsWith("mar") || month.startsWith("mrz")) return 3;
        if (month.startsWith("apr")) return 4;
        if (month.equals("may") || month.equals("mai") || month.startsWith("maj")) return 5;
        if (month.startsWith("jun")) return 6;
        if (month.startsWith("jul")) return 7;
        if (month.startsWith("aug")) return 8;
        if (month.startsWith("sep")) return 9;
        if (month.startsWith("okt") || month.startsWith("oct")) return 10;
        if (month.startsWith("nov")) return 11;
        if (month.startsWith("dec") || month.startsWith("dez")) return 12;
        return 0;
    }

    private static String date(String year, String month, String day) {
        try {
            return LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day)).toString();
        } catch (DateTimeException | NumberFormatException error) {
            return "";
        }
    }

    private static AmountValue findAmount(String[] lines, String[] normalized) {
        AmountValue temuTotal = temuOrderTotal(lines, normalized);
        if (temuTotal != null) return temuTotal;
        for (Pattern label : TOTAL_LABELS) {
            for (int i = 0; i < lines.length; i++) {
                if (IBAN.matcher(normalized[i]).find() || IGNORED_TOTAL.matcher(normalized[i]).find()
                        || (WEAK_FINANCIAL_LINE.matcher(normalized[i]).find()
                        && !normalized[i].matches(".*\\bs\\s+dph\\b.*")
                        && !normalized[i].matches(".*\\bvratane\\b.*"))
                        || !label.matcher(normalized[i]).find()) continue;
                Matcher totalLabel = label.matcher(normalized[i]);
                if (!totalLabel.find()) continue;
                AmountValue sameLine = rightmostAmount(lines[i].substring(totalLabel.start()), false);
                if (sameLine != null) return sameLine;
                for (int distance = 1; distance <= 2 && i + distance < lines.length; distance++) {
                    String followingLine = normalized[i + distance];
                    boolean taxInclusive = followingLine.matches(".*\\b(?:incl|inkl|including|vratane)\\b.*")
                            || ((normalized[i].endsWith("s") || normalized[i].endsWith("s dph"))
                            && followingLine.matches("^\\s*(?:dph|vat|ust|mwst)\\b.*"));
                    if (IBAN.matcher(followingLine).find()
                            || (!taxInclusive && WEAK_FINANCIAL_LINE.matcher(followingLine).find())) continue;
                    AmountValue following = rightmostAmount(lines[i + distance], true);
                    if (following != null) return following;
                }
            }
        }
        return null;
    }

    private static AmountValue temuOrderTotal(String[] lines, String[] normalized) {
        if (!TEMU_WORD.matcher(String.join("\n", normalized)).find()) return null;
        for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
            if (!TEMU_ORDER_LABEL.matcher(normalized[lineIndex]).find()) continue;
            java.util.Map<Double, Integer> frequencies = new java.util.LinkedHashMap<>();
            java.util.Map<Double, String> currencies = new java.util.LinkedHashMap<>();
            int to = Math.min(lines.length, lineIndex + 36);
            for (int index = lineIndex + 1; index < to; index++) {
                String line = lines[index];
                if (line.trim().matches("\\d+/\\d+")) break;
                if (!line.matches(".*(?:EUR|USD|GBP|PLN|CZK|Kč|Kc|zł|€|\\$|£).*")) continue;
                if (normalized[index].matches(".*\\b(?:vat|dph|zadarmo|free)\\b.*")) continue;
                Matcher matcher = NUMBER.matcher(line);
                while (matcher.find()) {
                    Double value = number(matcher.group(1));
                    if (value != null && value > 0) {
                        frequencies.put(value, frequencies.getOrDefault(value, 0) + 1);
                        currencies.putIfAbsent(value, currency(matcher.group()));
                    }
                }
            }
            Double best = null;
            int count = 0;
            boolean tied = false;
            for (java.util.Map.Entry<Double, Integer> entry : frequencies.entrySet()) {
                if (entry.getValue() > count) {
                    best = entry.getKey();
                    count = entry.getValue();
                    tied = false;
                } else if (entry.getValue() == count) tied = true;
            }
            if (best != null && count >= 2 && !tied) return new AmountValue(best, currencies.get(best));
        }
        return null;
    }

    private static AmountValue rightmostAmount(String line, boolean followingLine) {
        Matcher matcher = NUMBER.matcher(line);
        AmountValue result = null;
        while (matcher.find()) {
            String number = matcher.group(1);
            boolean hasCurrency = matcher.group().matches(".*[\\p{L}€$£].*");
            if (!hasCurrency && QUANTITY_AFTER.matcher(line.substring(matcher.end(1))).find()) continue;
            if (followingLine && !hasCurrency && number.matches("\\d+")) continue;
            Double value = number(number);
            if (value != null) result = new AmountValue(value, currency(matcher.group()));
        }
        return result;
    }

    private static String currency(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        for (String code : eu.neincoin.app.FiatCurrencies.values()) {
            if (upper.contains(code)) return code;
        }
        for (String code : eu.neincoin.app.FiatCurrencies.values()) {
            String symbol = eu.neincoin.app.FiatCurrencies.symbol(code);
            if (!code.equals(symbol) && upper.contains(symbol.toUpperCase(Locale.ROOT))) return code;
        }
        return "EUR";
    }

    private static final class AmountValue {
        final double value;
        final String currency;

        AmountValue(double value, String currency) {
            this.value = value;
            this.currency = currency;
        }
    }

    private static Double number(String value) {
        String number = value.replaceAll("[ \\u00a0\\u202f']", "");
        int comma = number.lastIndexOf(',');
        int dot = number.lastIndexOf('.');
        if (comma >= 0 && dot >= 0) {
            if (comma > dot) number = number.replace(".", "").replace(',', '.');
            else number = number.replace(",", "");
        } else if (comma >= 0) {
            if (number.matches("\\d{1,3}(?:,\\d{3})+")) number = number.replace(",", "");
            else number = number.replace(',', '.');
        } else if (dot >= 0 && number.matches("\\d{1,3}(?:\\.\\d{3})+")) {
            number = number.replace(".", "");
        }
        try {
            double result = Double.parseDouble(number);
            return Double.isFinite(result) && result >= 0 ? result : null;
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static String findCategory(String text) {
        if (text.contains("telekomunikac") || text.contains("phone bill") || text.contains("internet bill")
                || text.contains("mobile operator") || text.contains("mobilny operator")
                || text.contains("mobile phone internet")) return "telefon";
        if (text.contains("pohonne hmoty") || text.contains("nafta") || text.contains("benzin")
                || Pattern.compile("\\b(?:phm|fuel|diesel|petrol)\\b").matcher(text).find()) return "phm";
        if (text.contains("vypis z uctu") || text.contains("bank statement")) return "vypis";
        return "";
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('\u00a0', ' ')
                .replace('\u202f', ' ');
    }
}
