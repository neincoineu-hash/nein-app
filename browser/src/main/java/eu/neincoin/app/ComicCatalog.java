package eu.neincoin.app;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class ComicCatalog {
    private static final String ROOT = "https://neincoin.eu/comics/";

    static final List<Group> GROUPS = Collections.unmodifiableList(Arrays.asList(
            new Group(new String[]{"1. séria · Minulosť", "Series 1 · History", "Serie 1 · Geschichte", "Серия 1 · История"}, Arrays.asList(
                    new Episode(new String[]{"1. diel · Amerika, 1933", "Episode 1 · America, 1933", "1. Teil · Amerika, 1933", "1-я серия · Америка, 1933"}, "episode-01/", "", 24, "webp", "https://neincoin.eu/comic/"),
                    new Episode(new String[]{"2. diel · Nemecko, 1936", "Episode 2 · Germany, 1936", "2. Teil · Deutschland, 1936", "2-я серия · Германия, 1936"}, "episode-02/", "v1", 18),
                    new Episode(new String[]{"3. diel · Československo, 1953", "Episode 3 · Czechoslovakia, 1953", "3. Teil · Tschechoslowakei, 1953", "3-я серия · Чехословакия, 1953"}, "episode-03/", "v1", 18),
                    new Episode(new String[]{"4. diel · Kanada, 2022", "Episode 4 · Canada, 2022", "4. Teil · Kanada, 2022", "4-я серия · Канада, 2022"}, "episode-04/", "v1", 18),
                    new Episode(new String[]{"5. diel · Rusko, 2022", "Episode 5 · Russia, 2022", "5. Teil · Russland, 2022", "5-я серия · Россия, 2022"}, "episode-05/", "v1", 18)
            )),
            new Group(new String[]{"2. séria · Prítomnosť a dystopická budúcnosť", "Series 2 · Present and a Dystopian Future", "Serie 2 · Gegenwart und dystopische Zukunft", "Серия 2 · Настоящее и антиутопическое будущее"}, Arrays.asList(
                    new Episode(new String[]{"1. diel · Najprv dobrovoľne", "Episode 1 · Voluntary at First", "1. Teil · Zuerst freiwillig", "1-я серия · Сначала добровольно"}, "possible-future/episode-01/", "v2", 18),
                    new Episode(new String[]{"2. diel · Cena poslušnosti", "Episode 2 · The Price of Obedience", "2. Teil · Der Preis des Gehorsams", "2-я серия · Цена послушания"}, "possible-future/episode-02/", "v1", 18),
                    new Episode(new String[]{"3. diel · Posledná bankovka", "Episode 3 · The Last Banknote", "3. Teil · Der letzte Geldschein", "3-я серия · Последняя банкнота"}, "possible-future/episode-03/", "v2", 18),
                    new Episode(new String[]{"4. diel · Právo povedať nie", "Episode 4 · The Right to Say No", "4. Teil · Das Recht, Nein zu sagen", "4-я серия · Право сказать нет"}, "possible-future/episode-04/", "v3", 18),
                    new Episode(new String[]{"5. diel · Bez povolenia", "Episode 5 · Without Permission", "5. Teil · Ohne Erlaubnis", "5-я серия · Без разрешения"}, "possible-future/episode-05/", "v1", 18)
            )),
            new Group(new String[]{"3. séria · Dokumentovaná súčasnosť", "Series 3 · Documented Present", "Serie 3 · Dokumentierte Gegenwart", "Серия 3 · Задокументированное настоящее"}, Collections.singletonList(
                    new Episode(new String[]{"1. diel · Hotovosť je legálna", "Episode 1 · Cash Is Legal", "1. Teil · Bargeld ist legal", "1-я серия · Наличные разрешены законом"}, "present/episode-01/", "v1", 24, "png", null)
            )),
            new Group(new String[]{"Bonusové diely", "Bonus Episodes", "Bonusfolgen", "Бонусные серии"}, Collections.singletonList(
                    new Episode(new String[]{"Digitálne peniaze áno. Centrálna kontrola nie.", "Digital Money, Yes. Central Control, No.", "Digitales Geld ja. Zentrale Kontrolle nein.", "Цифровые деньги — да. Центральный контроль — нет."}, "bonus/episode-01/", "v1", 8)
            ))
    ));

    private static List<Group> currentGroups = GROUPS;

    static synchronized List<Group> currentGroups() {
        return currentGroups;
    }

    static synchronized void useGroups(List<Group> groups) {
        currentGroups = groups;
    }

    private ComicCatalog() {}

    static final class Group {
        final String[] titles;
        final List<Episode> episodes;

        Group(String[] titles, List<Episode> episodes) {
            this.titles = titles;
            this.episodes = Collections.unmodifiableList(episodes);
        }

        String title(String language) {
            return titles[LanguageStore.index(language)];
        }
    }

    static final class Episode {
        final String[] titles;
        final String path;
        final String version;
        final int panelCount;
        final String extension;
        final String publishedBase;

        Episode(String[] titles, String path, String version, int panelCount) {
            this(titles, path, version, panelCount, "webp", null);
        }

        Episode(String[] titles, String path, String version, int panelCount,
                String extension, String publishedBase) {
            this.titles = titles;
            this.path = path;
            this.version = version;
            this.panelCount = panelCount;
            this.extension = extension;
            this.publishedBase = publishedBase;
        }

        String title(String language) {
            return titles[LanguageStore.index(language)];
        }

        String coverUrl() {
            return (publishedBase == null ? ROOT + path : publishedBase) + "share-cover.jpg";
        }

        String panelUrl(String language, int panel) {
            if (panel < 1 || panel > panelCount) throw new IllegalArgumentException("Unknown panel");
            String number = String.format(Locale.ROOT, "%02d", panel);
            if (publishedBase != null) {
                return publishedBase + "panels/" + language + "/panel-" + number + "." + extension;
            }
            String languagePath = "sk".equals(language) ? "" : language + "/";
            return ROOT + path + version + "/" + languagePath + "panels/panel-" + number + "." + extension;
        }

        boolean hasSources() {
            return !path.startsWith("possible-future/");
        }

        boolean hasFictionSources() {
            return path.startsWith("bonus/");
        }

        String sourcesUrl() {
            return (publishedBase == null ? ROOT + path : publishedBase) + "sources-view.json";
        }

        String sourcesAssetPath() {
            return "sources-view/" + path + "sources-view.json";
        }
    }
}
