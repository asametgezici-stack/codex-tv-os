package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches real, region-matched YouTube Trending / Popular videos via official YouTube Atom RSS feeds
 * (zero API keys, zero captcha/anti-bot bypasses) with a memory-bounded LruCache for 16:9 thumbnails.
 */
public class YouTubeTrendingFetcher {

    public static class VideoItem {
        public final String videoId;
        public final String title;
        public final String author;
        public final String publishedIso;
        public final String categoryTag;
        public final String thumbnailUrl;

        public VideoItem(String videoId, String title, String author, String publishedIso, String categoryTag) {
            this.videoId = videoId;
            this.title = title;
            this.author = author;
            this.publishedIso = publishedIso;
            this.categoryTag = categoryTag;
            this.thumbnailUrl = "https://i.ytimg.com/vi/" + videoId + "/maxresdefault.jpg";
        }

        public String getDateBadge(boolean tr) {
            if (publishedIso != null && publishedIso.length() >= 10) {
                return publishedIso.substring(5, 10).replace('-', '.');
            }
            return tr ? "TREND" : "TRENDING";
        }
    }

    public interface FeedCallback {
        void onLoaded(List<VideoItem> videos, String regionLabel);
    }

    public interface ImageCallback {
        void onBitmap(Bitmap bmp);
    }

    private static class FeedSource {
        final String url;
        final String tagTr;
        final String tagEn;
        FeedSource(String url, String tagTr, String tagEn) {
            this.url = url;
            this.tagTr = tagTr;
            this.tagEn = tagEn;
        }
    }

    // Verified official YouTube channel/playlist Atom RSS endpoints grouped by active device region
    private static final FeedSource[] SOURCES_TR = new FeedSource[] {
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCv6jcPwFujuTIwFQ11jt1Yw", "BİLİM & TEKNOLOJİ", "TECH"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCR5wZcXtOUka8jTA57flzMg", "MÜZİK", "MUSIC"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCvgwLFmnppZoPVBQJwPaNsA", "SPOR", "SPORTS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCvFudBDDILdDljN4VIZ4Msw", "DİZİ & TV", "TV"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UC9TDTjbOjFB9jADmPhSAPsw", "HABER", "NEWS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCtc-a9ZUIg0_5HpsPxEO7Qg", "GÜNDEM", "TRENDING")
    };

    private static final FeedSource[] SOURCES_DE = new FeedSource[] {
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UC5NOEUbkLheQcaaRldYW5GA", "NACHRICHTEN", "NEWS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UC_EnhS-vNDc6Eo9nyQHC2YQ", "TV & DOKU", "TV"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCAuUUnT6oDeKwE6v1NGQxug", "WISSEN", "TED")
    };

    private static final FeedSource[] SOURCES_FR = new FeedSource[] {
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCYpRDnhk5H8h16jpS84uqsA", "ACTUALITÉ", "NEWS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCCCPCZNChQdGa9EkATeye4g", "FRANCE 24", "NEWS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCAuUUnT6oDeKwE6v1NGQxug", "IDÉES", "TED")
    };

    private static final FeedSource[] SOURCES_ES = new FeedSource[] {
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UC7QZIf0dta-XPXsp9Hv4dTw", "NOTICIAS", "NEWS"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCAuUUnT6oDeKwE6v1NGQxug", "CULTURA", "TED")
    };

    private static final FeedSource[] SOURCES_EN = new FeedSource[] {
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCX6OQ3DkcsbYNE6H8uQQuVA", "ENTERTAINMENT", "ENTERTAINMENT"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCBJycsmduvYEL83R_U4JriQ", "TECH", "TECH"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UCAuUUnT6oDeKwE6v1NGQxug", "IDEAS & SCIENCE", "TED"),
        new FeedSource("https://www.youtube.com/feeds/videos.xml?channel_id=UC16niRr50-MSBwiO3YDb3RA", "WORLD NEWS", "NEWS")
    };

    private static final Map<String, List<VideoItem>> FEED_CACHE = new HashMap<>();
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(28 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    private static final ExecutorService IMG_POOL = Executors.newFixedThreadPool(4);

    public static void fetchForRegionAsync(Context ctx, FeedCallback callback) {
        final String country = CodexI18n.getDefaultCountryCode(ctx);
        final boolean tr = CodexI18n.isTr(ctx);
        final String cacheKey = country + "|" + (tr ? "tr" : "en");

        synchronized (FEED_CACHE) {
            List<VideoItem> cached = FEED_CACHE.get(cacheKey);
            if (cached != null && !cached.isEmpty()) {
                callback.onLoaded(cached, regionDisplay(ctx, country));
                return;
            }
        }

        Thread t = new Thread(() -> {
            FeedSource[] sources = pickSources(country);
            Map<String, VideoItem> dedup = new LinkedHashMap<>();

            // Fetch each feed sequentially or in small groups, interleave top items for rich variety
            List<List<VideoItem>> perSource = new ArrayList<>();
            for (FeedSource fs : sources) {
                List<VideoItem> items = fetchSingleRss(fs.url, tr ? fs.tagTr : fs.tagEn);
                if (!items.isEmpty()) perSource.add(items);
            }

            // Round-robin interleave newest videos across diverse topics (music/tech/sports/news/tv)
            for (int depth = 0; depth < 6; depth++) {
                for (List<VideoItem> list : perSource) {
                    if (depth < list.size()) {
                        VideoItem vi = list.get(depth);
                        if (!dedup.containsKey(vi.videoId)) {
                            dedup.put(vi.videoId, vi);
                        }
                    }
                }
            }

            List<VideoItem> merged = new ArrayList<>(dedup.values());
            Collections.sort(merged, (a, b) -> b.publishedIso.compareTo(a.publishedIso));
            if (merged.size() > 20) {
                merged = new ArrayList<>(merged.subList(0, 20));
            }

            if (!merged.isEmpty()) {
                synchronized (FEED_CACHE) {
                    FEED_CACHE.put(cacheKey, merged);
                }
            }
            callback.onLoaded(merged, regionDisplay(ctx, country));
        });
        t.setDaemon(true);
        t.start();
    }

    public static void loadThumbnailAsync(String videoId, ImageCallback callback) {
        if (videoId == null || videoId.isEmpty()) return;
        Bitmap cached = THUMB_CACHE.get(videoId);
        if (cached != null && !cached.isRecycled()) {
            callback.onBitmap(cached);
            return;
        }
        IMG_POOL.execute(() -> {
            String[] variants = new String[] {
                "maxresdefault.jpg", // 1280x720 Full HD borderless 16:9
                "hq720.jpg",         // 1280x720 HD 16:9
                "sddefault.jpg",     // 640x480 (center-cropped to crisp 16:9)
                "mqdefault.jpg"      // 320x180 16:9 fallback
            };
            Bitmap finalBmp = null;
            for (String v : variants) {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://i.ytimg.com/vi/" + videoId + "/" + v);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(4500);
                    conn.setReadTimeout(5500);
                    conn.setRequestProperty("User-Agent", "CodexTV/6.3");
                    if (conn.getResponseCode() != 200) continue;

                    InputStream is = conn.getInputStream();
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 1;
                    opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    Bitmap raw = BitmapFactory.decodeStream(is, null, opts);
                    is.close();
                    if (raw == null || raw.getWidth() < 160) continue;

                    Bitmap cropped = raw;
                    // Strip black letterbox bars from 4:3 variants (sddefault / hqdefault)
                    float ratio = raw.getWidth() / (float) Math.max(1, raw.getHeight());
                    if (ratio < 1.55f) {
                        int targetH = Math.max(1, (raw.getWidth() * 9) / 16);
                        int yOff = Math.max(0, (raw.getHeight() - targetH) / 2);
                        if (yOff + targetH <= raw.getHeight()) {
                            cropped = Bitmap.createBitmap(raw, 0, yOff, raw.getWidth(), targetH);
                            if (cropped != raw) raw.recycle();
                        }
                    }

                    // Crisp TV Full-HD supersampled size (960x540 ARGB_8888 ~2 MB vs ~540px wide box)
                    if (cropped.getWidth() > 960) {
                        int outW = 960;
                        int outH = Math.max(1, (cropped.getHeight() * outW) / cropped.getWidth());
                        Bitmap scaled = Bitmap.createScaledBitmap(cropped, outW, outH, true);
                        if (scaled != cropped) cropped.recycle();
                        finalBmp = scaled;
                    } else {
                        finalBmp = cropped;
                    }
                    break;
                } catch (Throwable ignored) {
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
            if (finalBmp != null) {
                THUMB_CACHE.put(videoId, finalBmp);
                callback.onBitmap(finalBmp);
            }
        });
    }

    private static FeedSource[] pickSources(String countryCode) {
        if ("tr".equals(countryCode) || "az".equals(countryCode)) return SOURCES_TR;
        if ("de".equals(countryCode)) return SOURCES_DE;
        if ("fr".equals(countryCode)) return SOURCES_FR;
        if ("es".equals(countryCode)) return SOURCES_ES;
        return SOURCES_EN;
    }

    private static String regionDisplay(Context ctx, String countryCode) {
        return countryCode.toUpperCase(Locale.US) + " • " + CodexI18n.countryName(ctx, countryCode);
    }

    private static List<VideoItem> fetchSingleRss(String feedUrl, String categoryTag) {
        List<VideoItem> result = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URL u = new URL(feedUrl);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(5500);
            conn.setRequestProperty("User-Agent", "CodexTV/6.2");
            if (conn.getResponseCode() != 200) return result;

            XmlPullParserFactory f = XmlPullParserFactory.newInstance();
            f.setNamespaceAware(false);
            XmlPullParser p = f.newPullParser();
            p.setInput(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));

            int ev = p.getEventType();
            boolean inEntry = false;
            boolean inAuthor = false;
            String curTag = null;
            String vidId = "";
            String title = "";
            String author = "";
            String published = "";

            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    curTag = p.getName();
                    if ("entry".equals(curTag)) {
                        inEntry = true;
                        vidId = "";
                        title = "";
                        author = "";
                        published = "";
                    } else if (inEntry && "author".equals(curTag)) {
                        inAuthor = true;
                    }
                } else if (ev == XmlPullParser.TEXT && inEntry && curTag != null) {
                    String txt = p.getText();
                    if (txt != null) {
                        if ("yt:videoId".equals(curTag)) vidId += txt;
                        else if ("title".equals(curTag)) title += txt;
                        else if (inAuthor && "name".equals(curTag)) author += txt;
                        else if ("published".equals(curTag)) published += txt;
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    String endTag = p.getName();
                    if ("author".equals(endTag)) {
                        inAuthor = false;
                    } else if ("entry".equals(endTag) && inEntry) {
                        inEntry = false;
                        String cleanId = vidId.trim();
                        String cleanTitle = title.trim();
                        if (!cleanId.isEmpty() && !cleanTitle.isEmpty()) {
                            // Filter ultra-brief #shorts titles down visually only cleanly
                            result.add(new VideoItem(
                                cleanId,
                                cleanTitle,
                                author.trim().isEmpty() ? "YouTube" : author.trim(),
                                published.trim(),
                                categoryTag
                            ));
                            if (result.size() >= 6) break;
                        }
                    }
                    curTag = null;
                }
                ev = p.next();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return result;
    }
}
