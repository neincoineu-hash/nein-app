package eu.neincoin.app;

import android.net.Uri;

import java.util.List;

final class ComicLinkResolver {
    private ComicLinkResolver() {}

    static Target resolve(String path, List<ComicCatalog.Group> groups) {
        String requested = normalizedPath(path);
        if (requested == null) return null;
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            List<ComicCatalog.Episode> episodes = groups.get(groupIndex).episodes;
            for (int episodeIndex = 0; episodeIndex < episodes.size(); episodeIndex++) {
                ComicCatalog.Episode episode = episodes.get(episodeIndex);
                if (requested.equals(normalizedPath("/comics/" + episode.path))
                        || matchesPublishedBase(requested, episode.publishedBase)) {
                    return new Target(groupIndex, episodeIndex);
                }
            }
        }
        return null;
    }

    private static boolean matchesPublishedBase(String requested, String publishedBase) {
        if (publishedBase == null) return false;
        return requested.equals(normalizedPath(Uri.parse(publishedBase).getPath()));
    }

    private static String normalizedPath(String path) {
        if (path == null || path.isEmpty()) return null;
        String normalized = path.startsWith("/") ? path : "/" + path;
        return normalized.endsWith("/") ? normalized : normalized + "/";
    }

    static final class Target {
        final int group;
        final int episode;

        Target(int group, int episode) {
            this.group = group;
            this.episode = episode;
        }
    }
}
